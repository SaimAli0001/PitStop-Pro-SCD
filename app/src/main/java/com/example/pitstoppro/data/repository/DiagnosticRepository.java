package com.example.pitstoppro.data.repository;

import android.os.Handler;
import android.os.Looper;

import com.example.pitstoppro.data.dao.DiagnosticSessionDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.DiagnosticSession;

import java.util.ArrayList;
import java.util.List;

/** Room-backed repository persisting AI Care Assistant diagnostic conversations per vehicle. */
public class DiagnosticRepository {
    private final DiagnosticSessionDao sessionDao;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * Creates a diagnostic repository backed by the given Room database.
     *
     * @param db Room database providing {@link DiagnosticSessionDao}
     */
    public DiagnosticRepository(PitStopDatabase db) {
        this.sessionDao = db.diagnosticSessionDao();
    }

    /**
     * Synchronously loads all diagnostic sessions persisted for the specified vehicle.
     *
     * @param vehicleId target vehicle ID
     * @return mapped list of {@link DiagnosticSession} domain objects
     */
    public List<DiagnosticSession> getSessionsForVehicleSync(long vehicleId) {
        List<DiagnosticSession> list = new ArrayList<>();
        for (DiagnosticSessionEntity e : sessionDao.getSessionsForVehicleSync(vehicleId)) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    /**
     * Synchronously inserts a new diagnostic session timestamped with the current wall clock.
     *
     * @param vehicleId vehicle associated with the diagnostic query
     * @param question user's symptom or diagnostic question
     * @param contextSnapshot serialized vehicle context sent with the request
     * @param response assistant narrative response text
     * @param urgencyLabel urgency classification label
     * @param possibleCauses list of suspected causes
     * @param basicInspection basic inspection steps suggested to the user
     * @param safetyWarning safety warning text, if any
     * @param providerName AI provider or fallback handler name
     * @param status persisted status label for the session
     * @return saved {@link DiagnosticSession} populated with the generated session ID
     */
    public DiagnosticSession saveSessionSync(long vehicleId, String question, String contextSnapshot,
                                             String response, String urgencyLabel,
                                             List<String> possibleCauses, String basicInspection,
                                             String safetyWarning, String providerName, String status) {
        DiagnosticSessionEntity e = new DiagnosticSessionEntity();
        e.vehicleId = vehicleId;
        e.question = question;
        e.vehicleContextSnapshot = contextSnapshot;
        e.response = response;
        e.urgencyLabel = urgencyLabel;
        e.possibleCauses = possibleCauses;
        e.basicInspection = basicInspection;
        e.safetyWarning = safetyWarning;
        e.providerName = providerName;
        e.status = status;
        e.createdAt = System.currentTimeMillis();
        e.sessionId = sessionDao.insertSession(e);
        return EntityMapper.toDomain(e);
    }

    /**
     * Loads diagnostic sessions for a vehicle on {@link PitStopDatabase#DB_EXECUTOR} and delivers
     * them to {@code callback} on the main thread.
     *
     * @param vehicleId target vehicle ID
     * @param callback main-thread callback receiving the session list, or {@code null}
     */
    public void getSessionsAsync(long vehicleId, ResultCallback<List<DiagnosticSession>> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<DiagnosticSession> list = getSessionsForVehicleSync(vehicleId);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(list));
            }
        });
    }

    /**
     * Deletes all diagnostic sessions for a vehicle on {@link PitStopDatabase#DB_EXECUTOR} and
     * posts {@code onDone} to the main thread once complete.
     *
     * @param vehicleId target vehicle ID
     * @param onDone optional main-thread completion callback
     */
    public void clearSessionsForVehicleAsync(long vehicleId, Runnable onDone) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            sessionDao.deleteForVehicle(vehicleId);
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }
}
