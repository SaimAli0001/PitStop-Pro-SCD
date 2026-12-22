package com.example.pitstoppro.control;

import com.example.pitstoppro.BuildConfig;
import com.example.pitstoppro.data.remote.AiApiClient;
import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.data.remote.AiDiagnoseResponseDto;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.entity.DiagnosticSession;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.example.pitstoppro.utils.PitStopLogger;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

/**
 * Coordinates AI Care Assistant vehicle context assembly, Retrofit calls to FastAPI,
 * structured diagnostic persistence in Room, and honest offline/unconfigured handling.
 */
public class AIAdvisorController {
    private static final ExecutorService NETWORK_EXECUTOR = Executors.newCachedThreadPool();

    /** Backend availability snapshot returned from the AI service {@code /health} probe. */
    public static final class HealthStatus {
        public final boolean reachable;
        public final boolean configured;
        public final String provider;

        /**
         * Creates a health probe snapshot for the AI backend.
         *
         * @param reachable  whether the backend responded successfully
         * @param configured whether the backend reports a configured LLM provider
         * @param provider   provider identifier reported by the backend, or empty string if unavailable
         */
        public HealthStatus(boolean reachable, boolean configured, String provider) {
            this.reachable = reachable;
            this.configured = configured;
            this.provider = provider;
        }
    }

    /** Result of one AI diagnostic question turn including persistence status and fallback error details. */
    public static final class DiagnoseTurnResult {
        public final DiagnosticSession session;
        public final String status;
        public final String errorDetail;

        /**
         * Creates the result of a single diagnostic question turn.
         *
         * @param session     persisted diagnostic session, or {@code null} when rejected before persistence
         * @param status      outcome code such as {@code COMPLETED}, {@code INVALID}, {@code NO_VEHICLE}, {@code OFFLINE}, or {@code PROVIDER_UNAVAILABLE}
         * @param errorDetail optional user-facing error message, or {@code null} on success
         */
        public DiagnoseTurnResult(DiagnosticSession session, String status, String errorDetail) {
            this.session = session;
            this.status = status;
            this.errorDetail = errorDetail;
        }
    }

    /**
     * Reports whether the AI advisor service integration is enabled for requests.
     *
     * @return always {@code true}
     */
    public boolean isServiceConnected() {
        return true;
    }

    /**
     * Returns the default prompt hint shown in the AI Care Assistant view.
     *
     * @return user-facing guidance text describing supported diagnostic topics
     */
    public String getNotConnectedMessage() {
        return "Ask about warning lights, unusual noises, vibration, maintenance timing, or fuel economy.";
    }

    /**
     * Probes the AI backend {@code /health} endpoint on a background thread and posts the result to the main thread.
     *
     * @param callback receives the resulting {@link HealthStatus}, or may be {@code null}
     */
    public void checkHealthAsync(ResultCallback<HealthStatus> callback) {
        NETWORK_EXECUTOR.execute(() -> {
            HealthStatus status;
            try {
                Response<AiDiagnoseResponseDto.HealthResponseDto> resp =
                        AiApiClient.getService().getHealth().execute();
                if (resp.isSuccessful() && resp.body() != null) {
                    AiDiagnoseResponseDto.HealthResponseDto body = resp.body();
                    status = new HealthStatus(true, body.configured,
                            body.provider != null ? body.provider : "cohere");
                } else {
                    status = new HealthStatus(false, false, "");
                }
            } catch (IOException ex) {
                status = new HealthStatus(false, false, "");
            }
            HealthStatus finalStatus = status;
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(finalStatus));
        });
    }

    /**
     * Loads the active vehicle and its persisted diagnostic sessions asynchronously.
     *
     * @param callback receives the loaded {@link AssistantBundle}, or an empty bundle if local storage is uninitialized
     */
    public void getAssistantContextAsync(ResultCallback<AssistantBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(new AssistantBundle(null, Collections.emptyList()));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle active = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            List<DiagnosticSession> sessions = active == null ? Collections.emptyList()
                    : RepositoryProvider.get().getDiagnostics().getSessionsForVehicleSync(active.getVehicleId());
            AssistantBundle bundle = new AssistantBundle(active, sessions);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    /**
     * Sends a diagnostic question (trimmed and truncated to 1000 characters) with the active vehicle's context
     * to the AI backend, persists the response or offline fallback session, and posts the turn result on the main thread.
     * Skips execution and persistence if the app lifecycle generation becomes inactive.
     *
     * @param rawQuestion user-entered question text
     * @param callback    receives the {@link DiagnoseTurnResult}, or may be {@code null}
     */
    public void sendDiagnosticQuestionAsync(String rawQuestion, ResultCallback<DiagnoseTurnResult> callback) {
        String question = rawQuestion == null ? "" : rawQuestion.trim();
        if (question.isEmpty()) {
            if (callback != null) {
                MainThreadHelper.post(() -> callback.onResult(
                        new DiagnoseTurnResult(null, "INVALID", "Please enter a question first.")));
            }
            return;
        }
        if (question.length() > 1000) {
            question = question.substring(0, 1000);
        }
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) {
                MainThreadHelper.post(() -> callback.onResult(
                        new DiagnoseTurnResult(null, "OFFLINE", "Local storage not initialized.")));
            }
            return;
        }

        final String finalQuestion = question;
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        NETWORK_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            RepositoryProvider rp = RepositoryProvider.get();
            Vehicle active = rp.getVehicles().getActiveVehicleSync();
            if (active == null) {
                if (callback != null) {
                    MainThreadHelper.post(() -> callback.onResult(
                            new DiagnoseTurnResult(null, "NO_VEHICLE", "Please register or select a vehicle first.")));
                }
                return;
            }

            List<FuelRecord> fuelRecords = rp.getFuel().getFuelHistorySync(active.getVehicleId());
            FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(fuelRecords);
            List<MaintenanceItem> maintItems = rp.getMaintenance().getItemsForVehicleSync(active.getVehicleId());

            AiDiagnoseRequestDto.VehicleContextDto ctxDto =
                    VehicleContextBuilder.build(active, summary, maintItems, fuelRecords);
            String snapshot = VehicleContextBuilder.toCompactSnapshotString(ctxDto);

            AiDiagnoseResponseDto body = null;
            String callStatus = "OFFLINE";
            String errorDetail = null;

            try {
                Response<AiDiagnoseResponseDto> resp = AiApiClient.getService()
                        .diagnose(new AiDiagnoseRequestDto(finalQuestion, ctxDto))
                        .execute();
                if (resp.isSuccessful() && resp.body() != null) {
                    body = resp.body();
                    callStatus = body.status != null ? body.status : "COMPLETED";
                } else {
                    callStatus = "PROVIDER_UNAVAILABLE";
                    errorDetail = "AI backend returned HTTP " + resp.code() + ".";
                    PitStopLogger.warn("PitStopAI", "AI backend returned HTTP " + resp.code());
                }
            } catch (IOException ex) {
                callStatus = "OFFLINE";
                errorDetail = "AI backend unreachable at " + BuildConfig.AI_BACKEND_BASE_URL
                        + ". Ensure FastAPI is running and reachable.";
                PitStopLogger.warn("PitStopAI", "AI backend unreachable during diagnose request", ex);
            }

            String respText;
            String urgency;
            List<String> causes;
            String inspection;
            String warning;
            String providerName;

            if (body != null) {
                respText = body.response != null ? body.response : "";
                urgency = body.urgencyLabel != null ? body.urgencyLabel : "Low";
                causes = body.possibleCauses != null ? body.possibleCauses : Collections.emptyList();
                inspection = body.basicInspection != null ? body.basicInspection : "";
                warning = body.safetyWarning != null ? body.safetyWarning : "";
                providerName = body.providerName != null ? body.providerName : "cohere";
            } else {
                respText = errorDetail != null ? errorDetail
                        : "Unable to reach the AI Care Assistant service right now.";
                urgency = "Offline";
                causes = Collections.emptyList();
                inspection = "Local vehicle records, fuel logs, and maintenance schedules remain available offline.";
                warning = "";
                providerName = "offline";
            }

            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            DiagnosticSession saved = rp.getDiagnostics().saveSessionSync(
                    active.getVehicleId(), finalQuestion, snapshot, respText,
                    urgency, causes, inspection, warning, providerName, callStatus
            );
            DiagnoseTurnResult turnResult = new DiagnoseTurnResult(saved, callStatus, errorDetail);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(turnResult));
        });
    }

    /** Initial screen bundle carrying the active vehicle and persisted AI chat sessions. */
    public static class AssistantBundle {
        public final Vehicle activeVehicle;
        public final List<DiagnosticSession> sessions;

        /**
         * Creates an assistant screen context bundle.
         *
         * @param activeVehicle currently selected vehicle, or {@code null} if none exists
         * @param sessions      persisted diagnostic sessions for the active vehicle
         */
        public AssistantBundle(Vehicle activeVehicle, List<DiagnosticSession> sessions) {
            this.activeVehicle = activeVehicle;
            this.sessions = sessions;
        }
    }
}
