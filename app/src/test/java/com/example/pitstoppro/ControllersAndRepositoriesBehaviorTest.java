package com.example.pitstoppro;

import android.app.Application;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.control.AIAdvisorController;
import com.example.pitstoppro.control.DashboardController;
import com.example.pitstoppro.control.MaintenanceController;
import com.example.pitstoppro.control.SettingsController;
import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.remote.AiApiClient;
import com.example.pitstoppro.data.remote.AiApiService;
import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.data.remote.AiDiagnoseResponseDto;
import com.example.pitstoppro.data.repository.DiagnosticRepository;
import com.example.pitstoppro.data.repository.ReceiptRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.DiagnosticSession;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.ReceiptData;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.utils.ImageLoadUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Isolated behavioral tests for Priority 2 controllers and repositories:
 * {@link AIAdvisorController}, {@link DashboardController}, {@link MaintenanceController},
 * {@link SettingsController}, {@link DiagnosticRepository}, and {@link ReceiptRepository}.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class ControllersAndRepositoriesBehaviorTest {

    private Application appContext;
    private PitStopDatabase db;

    @Before
    public void setUp() throws Exception {
        AiApiClient.setServiceForTesting(null);
        AppLifecycleQuiesceCoordinator.resetForTesting();
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        db = RepositoryProvider.get().getDatabase();
        onDb(() -> {
            db.wipeAllUserData();
            RepositoryProvider.get().getSettings().clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            return null;
        });
    }

    @After
    public void tearDown() throws Exception {
        AiApiClient.setServiceForTesting(null);
        AppLifecycleQuiesceCoordinator.resetForTesting();
        if (RepositoryProvider.isInitialized()) {
            onDb(() -> {
                ImageLoadUtils.clearAllPermanentMedia(appContext);
                RepositoryProvider.resetForTesting();
                return null;
            });
        } else {
            RepositoryProvider.resetForTesting();
        }
    }

    private <T> T onDb(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }

    private void flushDbAndMain() throws Exception {
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
    }

    private <T> T awaitMainLooperResult(AtomicReference<T> ref) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000L;
        while (ref.get() == null && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper();
            if (ref.get() != null) {
                break;
            }
            Thread.sleep(10L);
        }
        ShadowLooper.idleMainLooper();
        return ref.get();
    }

    private static final class FakeCall<T> implements Call<T> {
        private final Callable<Response<T>> action;
        private boolean executed = false;
        private boolean canceled = false;

        FakeCall(Callable<Response<T>> action) {
            this.action = action;
        }

        @Override
        public Response<T> execute() throws IOException {
            executed = true;
            try {
                return action.call();
            } catch (IOException io) {
                throw io;
            } catch (Exception ex) {
                throw new IOException(ex.getMessage(), ex);
            }
        }

        @Override
        public void enqueue(Callback<T> callback) {
            executed = true;
            try {
                callback.onResponse(this, execute());
            } catch (IOException ex) {
                callback.onFailure(this, ex);
            }
        }

        @Override public boolean isExecuted() { return executed; }
        @Override public void cancel() { canceled = true; }
        @Override public boolean isCanceled() { return canceled; }
        @Override public Call<T> clone() { return new FakeCall<>(action); }
        @Override public Request request() { return new Request.Builder().url("https://fake.local/").build(); }
        @Override public Timeout timeout() { return Timeout.NONE; }
    }

    private static String repeatChar(char c, int count) {
        char[] arr = new char[count];
        Arrays.fill(arr, c);
        return new String(arr);
    }

    private static AiDiagnoseResponseDto successDiagnose(String text, String status, String provider) {
        AiDiagnoseResponseDto dto = new AiDiagnoseResponseDto();
        dto.response = text;
        dto.status = status;
        dto.providerName = provider;
        dto.urgencyLabel = "Medium";
        dto.possibleCauses = Arrays.asList("Worn pads", "Low fluid");
        dto.basicInspection = "Check brake reservoir";
        dto.safetyWarning = "Drive cautiously";
        return dto;
    }

    // -------------------------------------------------------------------------
    // AIAdvisorController
    // -------------------------------------------------------------------------

    @Test
    public void aiAdvisor_blankPromptAndUninitializedRepo_returnInvalidAndOffline() throws Exception {
        AIAdvisorController ai = new AIAdvisorController();
        assertTrue(ai.isServiceConnected());
        assertNotNull(ai.getNotConnectedMessage());

        AtomicReference<AIAdvisorController.DiagnoseTurnResult> blankRef = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync("   ", blankRef::set);
        AIAdvisorController.DiagnoseTurnResult blankRes = awaitMainLooperResult(blankRef);
        assertNotNull(blankRes);
        assertEquals("INVALID", blankRes.status);
        assertNull(blankRes.session);

        AtomicReference<AIAdvisorController.DiagnoseTurnResult> nullRef = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync(null, nullRef::set);
        assertEquals("INVALID", awaitMainLooperResult(nullRef).status);

        onDb(() -> {
            RepositoryProvider.resetForTesting();
            return null;
        });

        AtomicReference<AIAdvisorController.DiagnoseTurnResult> offlineRef = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync("Engine vibration?", offlineRef::set);
        assertEquals("OFFLINE", awaitMainLooperResult(offlineRef).status);

        AtomicReference<AIAdvisorController.AssistantBundle> emptyBundle = new AtomicReference<>();
        ai.getAssistantContextAsync(emptyBundle::set);
        assertNotNull(emptyBundle.get());
        assertNull(emptyBundle.get().activeVehicle);
        assertTrue(emptyBundle.get().sessions.isEmpty());
    }

    @Test
    public void aiAdvisor_missingActiveVehicle_returnsNoVehicle() throws Exception {
        AIAdvisorController ai = new AIAdvisorController();
        AtomicReference<AIAdvisorController.DiagnoseTurnResult> ref = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync("Check engine light?", ref::set);
        AIAdvisorController.DiagnoseTurnResult res = awaitMainLooperResult(ref);
        assertNotNull(res);
        assertEquals("NO_VEHICLE", res.status);
        assertNull(res.session);
    }

    @Test
    public void aiAdvisor_promptAt1000And1001Chars_truncatesExactlyTo1000AndPersistsSession() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "LEA-9", "1500cc", "Sedan", 12000.0, null));
        AtomicReference<String> seenPrompt = new AtomicReference<>();
        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                return new FakeCall<>(() -> Response.success(new AiDiagnoseResponseDto.HealthResponseDto()));
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                seenPrompt.set(request.question);
                return new FakeCall<>(() -> Response.success(
                        successDiagnose("Inspect spark plugs", "COMPLETED", "cohere")));
            }
        });

        AIAdvisorController ai = new AIAdvisorController();

        String prompt1000 = repeatChar('a', 1000);
        AtomicReference<AIAdvisorController.DiagnoseTurnResult> r1000 = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync(prompt1000, r1000::set);
        AIAdvisorController.DiagnoseTurnResult res1000 = awaitMainLooperResult(r1000);
        assertEquals("COMPLETED", res1000.status);
        assertEquals(1000, seenPrompt.get().length());

        String prompt1001 = repeatChar('b', 1001);
        AtomicReference<AIAdvisorController.DiagnoseTurnResult> r1001 = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync(prompt1001, r1001::set);
        AIAdvisorController.DiagnoseTurnResult res1001 = awaitMainLooperResult(r1001);
        assertEquals("COMPLETED", res1001.status);
        assertEquals(1000, seenPrompt.get().length());
        assertEquals(1000, res1001.session.getQuestion().length());
        assertEquals(2, onDb(() -> RepositoryProvider.get().getDiagnostics()
                .getSessionsForVehicleSync(v.getVehicleId())).size());
    }

    @Test
    public void aiAdvisor_http503AndIoException_persistProviderUnavailableAndOfflineFallback() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Toyota", "Corolla", 2023, "Petrol", "ISB-3", "1800cc", "Sedan", 20000.0, null));
        AIAdvisorController ai = new AIAdvisorController();

        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                return new FakeCall<>(() -> Response.error(500,
                        ResponseBody.create("err", MediaType.get("text/plain"))));
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                return new FakeCall<>(() -> Response.error(503,
                        ResponseBody.create("unavailable", MediaType.get("text/plain"))));
            }
        });

        AtomicReference<AIAdvisorController.DiagnoseTurnResult> httpRef = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync("Squeaking brakes?", httpRef::set);
        AIAdvisorController.DiagnoseTurnResult httpRes = awaitMainLooperResult(httpRef);
        assertEquals("PROVIDER_UNAVAILABLE", httpRes.status);
        assertTrue(httpRes.errorDetail.contains("503"));
        assertNotNull(httpRes.session);
        assertEquals("Offline", httpRes.session.getUrgencyLabel());

        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                return new FakeCall<>(() -> { throw new IOException("network down"); });
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                return new FakeCall<>(() -> { throw new IOException("timeout"); });
            }
        });

        AtomicReference<AIAdvisorController.DiagnoseTurnResult> ioRef = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync("Overheating?", ioRef::set);
        AIAdvisorController.DiagnoseTurnResult ioRes = awaitMainLooperResult(ioRef);
        assertEquals("OFFLINE", ioRes.status);
        assertNotNull(ioRes.session);
        assertEquals(2, onDb(() -> RepositoryProvider.get().getDiagnostics()
                .getSessionsForVehicleSync(v.getVehicleId())).size());
    }

    @Test
    public void aiAdvisor_checkHealthAsync_handlesOkHttpErrorAndIoFailure() throws Exception {
        AIAdvisorController ai = new AIAdvisorController();

        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                AiDiagnoseResponseDto.HealthResponseDto h = new AiDiagnoseResponseDto.HealthResponseDto();
                h.status = "ok";
                h.configured = true;
                h.provider = "cohere";
                return new FakeCall<>(() -> Response.success(h));
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                return new FakeCall<>(() -> Response.success(successDiagnose("ok", "COMPLETED", "cohere")));
            }
        });

        AtomicReference<AIAdvisorController.HealthStatus> okRef = new AtomicReference<>();
        ai.checkHealthAsync(okRef::set);
        AIAdvisorController.HealthStatus ok = awaitMainLooperResult(okRef);
        assertTrue(ok.reachable);
        assertTrue(ok.configured);
        assertEquals("cohere", ok.provider);

        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                return new FakeCall<>(() -> Response.error(500,
                        ResponseBody.create("boom", MediaType.get("text/plain"))));
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                return null;
            }
        });
        AtomicReference<AIAdvisorController.HealthStatus> errRef = new AtomicReference<>();
        ai.checkHealthAsync(errRef::set);
        assertFalse(awaitMainLooperResult(errRef).reachable);

        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                return new FakeCall<>(() -> { throw new IOException("offline"); });
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                return null;
            }
        });
        AtomicReference<AIAdvisorController.HealthStatus> ioRef = new AtomicReference<>();
        ai.checkHealthAsync(ioRef::set);
        assertFalse(awaitMainLooperResult(ioRef).reachable);
    }

    @Test
    public void aiAdvisor_staleLifecycleGeneration_dropsPersistenceAndCallback() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "City", 2023, "Petrol", "LHR-7", "1500cc", "Sedan", 8000.0, null));
        CountDownLatch enteredNetworkCall = new CountDownLatch(1);
        AtomicReference<Thread> workerThread = new AtomicReference<>();
        AiApiClient.setServiceForTesting(new AiApiService() {
            @Override
            public Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth() {
                return null;
            }

            @Override
            public Call<AiDiagnoseResponseDto> diagnose(AiDiagnoseRequestDto request) {
                return new FakeCall<>(() -> {
                    workerThread.set(Thread.currentThread());
                    // Simulate Clear Data / Restore quiesce cycle while network call is in flight
                    AppLifecycleQuiesceCoordinator.QuiesceToken token =
                            AppLifecycleQuiesceCoordinator.beginQuiesce(null, "test-stale-ai");
                    token.close();
                    enteredNetworkCall.countDown();
                    return Response.success(successDiagnose("Stale answer", "COMPLETED", "cohere"));
                });
            }
        });

        AIAdvisorController ai = new AIAdvisorController();
        AtomicReference<AIAdvisorController.DiagnoseTurnResult> cbRef = new AtomicReference<>();
        ai.sendDiagnosticQuestionAsync("Why rattling?", cbRef::set);

        assertTrue(enteredNetworkCall.await(5, TimeUnit.SECONDS));
        Thread worker = workerThread.get();
        assertNotNull(worker);
        long deadline = System.currentTimeMillis() + 5_000L;
        while (System.currentTimeMillis() < deadline) {
            Thread.State state = worker.getState();
            if (state == Thread.State.TIMED_WAITING
                    || state == Thread.State.WAITING
                    || state == Thread.State.TERMINATED) {
                break;
            }
            Thread.yield();
        }
        ShadowLooper.idleMainLooper();

        assertNull(cbRef.get());
        assertEquals(0, onDb(() -> RepositoryProvider.get().getDiagnostics()
                .getSessionsForVehicleSync(v.getVehicleId())).size());
    }

    @Test
    public void aiAdvisor_getAssistantContextAsync_loadsActiveVehicleAndSavedSessions() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Suzuki", "Alto", 2024, "Petrol", "KHI-8", "660cc", "Hatchback", 3000.0, null));
        onDb(() -> RepositoryProvider.get().getDiagnostics().saveSessionSync(
                v.getVehicleId(), "Oil?", "ctx", "Check dipstick", "Low",
                Collections.singletonList("Normal wear"), "Visual check", "", "cohere", "COMPLETED"));

        AIAdvisorController ai = new AIAdvisorController();
        AtomicReference<AIAdvisorController.AssistantBundle> ref = new AtomicReference<>();
        ai.getAssistantContextAsync(ref::set);
        flushDbAndMain();
        assertNotNull(ref.get().activeVehicle);
        assertEquals(1, ref.get().sessions.size());
    }

    // -------------------------------------------------------------------------
    // DashboardController
    // -------------------------------------------------------------------------

    @Test
    public void dashboardController_roomAndFallbackPaths_loadBundleSelectVehicleAndSummaries() throws Exception {
        Vehicle v1 = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "LEA-1", "1500cc", "Sedan", 10000.0, null));
        Vehicle v2 = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Toyota", "Yaris", 2023, "Petrol", "LEA-2", "1300cc", "Sedan", 5000.0, null));
        onDb(() -> RepositoryProvider.get().getMaintenance().createItemSync(
                v2.getVehicleId(), "Engine Oil", 5000.0, 500.0, 1000.0, null, null));

        DashboardController dc = new DashboardController();
        AtomicBoolean done = new AtomicBoolean(false);
        dc.selectVehicleAsync(v2.getVehicleId(), () -> done.set(true));
        flushDbAndMain();
        assertTrue(done.get());

        AtomicReference<VehicleRepository.DashboardBundle> bundleRef = new AtomicReference<>();
        dc.loadDashboardAsync(bundleRef::set);
        flushDbAndMain();
        assertNotNull(bundleRef.get());
        assertEquals(2, bundleRef.get().allVehicles.size());
        assertEquals(v2.getVehicleId(), bundleRef.get().activeVehicle.getVehicleId());
        assertNotNull(bundleRef.get().nextMaintenance);

        assertEquals(v2.getVehicleId(), onDb(dc::getActiveVehicle).getVehicleId());
        assertEquals(2, onDb(dc::getAllVehicles).size());
        onDb(() -> { dc.selectVehicle(v1.getVehicleId()); return null; });
        assertEquals(v1.getVehicleId(), onDb(dc::getActiveVehicle).getVehicleId());
        assertNotNull(onDb(() -> dc.getNextMaintenanceHighlight(v2.getVehicleId())));
        assertNotNull(onDb(() -> dc.getRecentActivity(v2.getVehicleId())));

        // Fallback mode without Room
        onDb(() -> { RepositoryProvider.resetForTesting(); return null; });
        MockDataProvider.getInstance().resetAllData();
        Vehicle mv = MockDataProvider.getInstance().addVehicle(
                "Kia", "Stonic", 2023, "Petrol", "ISB-9", "1400cc", "SUV", 4000.0, null);
        AtomicReference<VehicleRepository.DashboardBundle> fbBundle = new AtomicReference<>();
        dc.loadDashboardAsync(fbBundle::set);
        assertNotNull(fbBundle.get());
        AtomicBoolean fbSel = new AtomicBoolean(false);
        dc.selectVehicleAsync(mv.getVehicleId(), () -> fbSel.set(true));
        assertTrue(fbSel.get());
        dc.selectVehicle(mv.getVehicleId());
        assertNotNull(dc.getActiveVehicle());
        assertFalse(dc.getAllVehicles().isEmpty());
        assertNotNull(dc.getRecentActivity(mv.getVehicleId()));
        assertNull(dc.getNextMaintenanceHighlight(mv.getVehicleId()));
    }

    // -------------------------------------------------------------------------
    // MaintenanceController
    // -------------------------------------------------------------------------

    @Test
    public void maintenanceController_createUpdateServiceSnoozeDismissAndDelete_fullRoomWorkflow() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "BR-V", 2023, "Petrol", "LEA-55", "1500cc", "SUV", 14800.0, null));
        MaintenanceController mc = new MaintenanceController();

        AtomicReference<MaintenanceItem> createdRef = new AtomicReference<>();
        mc.createItemAsync(v.getVehicleId(), "Engine Oil", 5000.0, 500.0, 10000.0, null, null, createdRef::set);
        flushDbAndMain();
        MaintenanceItem created = createdRef.get();
        assertNotNull(created);
        assertEquals(MaintenanceStatus.DUE_SOON, created.getStatus());

        AtomicReference<MaintenanceController.MaintenanceTabBundle> tabRef = new AtomicReference<>();
        mc.getMaintenanceTabBundleAsync(tabRef::set);
        flushDbAndMain();
        assertEquals(1, tabRef.get().items.size());

        AtomicReference<MaintenanceController.MaintenanceDetailBundle> detailRef = new AtomicReference<>();
        mc.getItemDetailBundleAsync(created.getItemId(), detailRef::set);
        flushDbAndMain();
        assertNotNull(detailRef.get().item);
        assertEquals(v.getVehicleId(), detailRef.get().vehicle.getVehicleId());

        assertEquals(1, onDb(() -> mc.getMaintenanceItems(v.getVehicleId())).size());
        assertNotNull(onDb(() -> mc.getItemById(created.getItemId())));

        AtomicBoolean updated = new AtomicBoolean(false);
        mc.updateIntervalAsync(created.getItemId(), 6000.0, 600.0, 180, 14, () -> updated.set(true));
        flushDbAndMain();
        assertTrue(updated.get());
        assertEquals(6000.0, onDb(() -> mc.getItemById(created.getItemId())).getIntervalKm(), 0.001);

        // Reminders flow: force due-soon, fetch reminder, snooze, dismiss
        AtomicBoolean forceDue = new AtomicBoolean(false);
        mc.updateIntervalAsync(created.getItemId(), 5000.0, 500.0, null, null, () -> forceDue.set(true));
        flushDbAndMain();
        assertTrue(forceDue.get());

        AtomicReference<List<Reminder>> remRef = new AtomicReference<>();
        mc.getRemindersAsync(remRef::set);
        flushDbAndMain();
        assertFalse(remRef.get().isEmpty());
        long remId = remRef.get().get(0).getReminderId();

        AtomicBoolean snoozed = new AtomicBoolean(false);
        mc.snoozeReminderAsync(remId, 3, () -> snoozed.set(true));
        flushDbAndMain();
        assertTrue(snoozed.get());

        AtomicBoolean dismissed = new AtomicBoolean(false);
        mc.dismissReminderAsync(remId, () -> dismissed.set(true));
        flushDbAndMain();
        assertTrue(dismissed.get());

        // Complete service & verify due reset
        AtomicBoolean serviced = new AtomicBoolean(false);
        mc.logCompletedServiceAsync(created.getItemId(), 15000.0, "Honda Workshop", 8000.0, "Synthetic", "20 Dec",
                () -> serviced.set(true));
        flushDbAndMain();
        assertTrue(serviced.get());
        MaintenanceItem afterService = onDb(() -> mc.getItemById(created.getItemId()));
        assertEquals(20000.0, afterService.getDueAtOdometerKm(), 0.001);
        assertEquals(MaintenanceStatus.ON_TRACK, afterService.getStatus());

        // Delete item
        AtomicBoolean deleted = new AtomicBoolean(false);
        mc.deleteItemAsync(created.getItemId(), () -> deleted.set(true));
        flushDbAndMain();
        assertTrue(deleted.get());
        assertNull(onDb(() -> mc.getItemById(created.getItemId())));
    }

    @Test
    public void maintenanceController_fallbackAndInvalidIntervals_guardZeroAndNegativeIntervals() throws Exception {
        onDb(() -> { RepositoryProvider.resetForTesting(); return null; });
        MockDataProvider.getInstance().resetAllData();
        Vehicle mv = MockDataProvider.getInstance().addVehicle(
                "Toyota", "Alto", 2022, "Petrol", "M-1", "1000cc", "Hatchback", 1000.0, null);
        MaintenanceController mc = new MaintenanceController();

        MaintenanceItem item = new MaintenanceItem(
                10L, mv.getVehicleId(), "Oil", "Oil", 5000.0, 500.0, 1000.0, "Init", 6000.0, MaintenanceStatus.ON_TRACK);
        // Invalid / null intervals ignored safely
        mc.updateInterval(null, 5000.0, 500.0);
        mc.updateInterval(item, 0.0, 500.0);
        mc.updateInterval(item, -100.0, 500.0);
        assertEquals(5000.0, item.getIntervalKm(), 0.001);

        // Valid interval with negative earlyAlert clamped to 0
        mc.updateInterval(item, 8000.0, -50.0);
        assertEquals(8000.0, item.getIntervalKm(), 0.001);
        assertEquals(0.0, item.getEarlyAlertKm(), 0.001);

        AtomicReference<MaintenanceItem> created = new AtomicReference<>();
        mc.createItemAsync(mv.getVehicleId(), "Filter", 5000.0, 500.0, 1000.0, null, null, created::set);
        assertNull(created.get());

        AtomicReference<MaintenanceController.MaintenanceTabBundle> tab = new AtomicReference<>();
        mc.getMaintenanceTabBundleAsync(tab::set);
        assertNotNull(tab.get());

        AtomicReference<MaintenanceController.MaintenanceDetailBundle> detail = new AtomicReference<>();
        mc.getItemDetailBundleAsync(999L, detail::set);
        assertNotNull(detail.get());

        AtomicReference<List<Reminder>> rems = new AtomicReference<>();
        mc.getRemindersAsync(rems::set);
        assertTrue(rems.get().isEmpty());

        AtomicBoolean delDone = new AtomicBoolean(false);
        mc.deleteItemAsync(999L, () -> delDone.set(true));
        assertTrue(delDone.get());
        mc.snoozeReminderAsync(1L, 1, () -> {});
        mc.dismissReminderAsync(1L, () -> {});
    }

    // -------------------------------------------------------------------------
    // SettingsController
    // -------------------------------------------------------------------------

    @Test
    public void settingsController_togglesBackupExportImportAndCsvDelegation_worksEndToEnd() throws Exception {
        SettingsController sc = new SettingsController();
        sc.ensureInitialized(appContext);

        // Preference toggles
        sc.setAutoTripTrackingEnabled(false);
        assertFalse(sc.isAutoTripTrackingEnabled());
        sc.setAutoTripTrackingEnabled(true);
        assertTrue(sc.isAutoTripTrackingEnabled());

        sc.setPetrolStationPromptsEnabled(false);
        assertFalse(sc.isPetrolStationPromptsEnabled());
        sc.setMaintenanceAlertsEnabled(false);
        assertFalse(sc.isMaintenanceAlertsEnabled());
        assertFalse(sc.isBackupRestoreInProgress());

        // Seed data for export/CSV/backup round-trip
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "SET-1", "1500cc", "Sedan", 10000.0, null));
        onDb(() -> RepositoryProvider.get().getFuel().saveFuelEntrySync(
                v.getVehicleId(), 5000.0, 250.0, 20.0, 10200.0, true, "Petrol", "PSO", "20 Dec", null, null, null));

        ShadowContentResolver resolver = Shadow.extract(appContext.getContentResolver());

        Uri allZipUri = Uri.parse("content://test.pitstop/all_backup.zip");
        ByteArrayOutputStream allZipOut = new ByteArrayOutputStream();
        resolver.registerOutputStream(allZipUri, allZipOut);
        AtomicReference<SettingsController.BackupExportSummary> exportAllRef = new AtomicReference<>();
        sc.exportAllDataBackupAsync(appContext, allZipUri, exportAllRef::set);
        flushDbAndMain();
        assertTrue(exportAllRef.get().success);

        Uri vehZipUri = Uri.parse("content://test.pitstop/veh_backup.zip");
        ByteArrayOutputStream vehZipOut = new ByteArrayOutputStream();
        resolver.registerOutputStream(vehZipUri, vehZipOut);
        AtomicReference<SettingsController.BackupExportSummary> exportVehRef = new AtomicReference<>();
        sc.exportVehicleBackupAsync(appContext, v.getVehicleId(), vehZipUri, exportVehRef::set);
        flushDbAndMain();
        assertTrue(exportVehRef.get().success);

        // CSV streaming & string exports
        Uri fuelCsvUri = Uri.parse("content://test.pitstop/fuel.csv");
        ByteArrayOutputStream fuelCsvOut = new ByteArrayOutputStream();
        resolver.registerOutputStream(fuelCsvUri, fuelCsvOut);
        AtomicReference<SettingsController.CsvExportSummary> fuelCsvRef = new AtomicReference<>();
        sc.exportActiveVehicleFuelCsvAsync(appContext, fuelCsvUri, fuelCsvRef::set);
        flushDbAndMain();
        assertTrue(fuelCsvRef.get().success);
        assertEquals(1, fuelCsvRef.get().rowCount);

        Uri expCsvUri = Uri.parse("content://test.pitstop/exp.csv");
        ByteArrayOutputStream expCsvOut = new ByteArrayOutputStream();
        resolver.registerOutputStream(expCsvUri, expCsvOut);
        AtomicReference<SettingsController.CsvExportSummary> expCsvRef = new AtomicReference<>();
        sc.exportActiveVehicleExpensesCsvAsync(appContext, expCsvUri, expCsvRef::set);
        flushDbAndMain();
        assertTrue(expCsvRef.get().success);

        AtomicReference<String> fuelCsvStr = new AtomicReference<>();
        sc.exportVehicleFuelCsvAsync(appContext, v.getVehicleId(), fuelCsvStr::set);
        flushDbAndMain();
        assertTrue(fuelCsvStr.get().contains("PSO"));

        AtomicReference<String> expCsvStr = new AtomicReference<>();
        sc.exportVehicleExpensesCsvAsync(appContext, v.getVehicleId(), expCsvStr::set);
        flushDbAndMain();
        assertFalse(expCsvStr.get().isEmpty());

        // Inspect, cancel, re-inspect, restore backup
        byte[] zipBytes = allZipOut.toByteArray();
        Uri importUri1 = Uri.parse("content://test.pitstop/import1.zip");
        resolver.registerInputStream(importUri1, new ByteArrayInputStream(zipBytes));
        AtomicReference<SettingsController.StagedBackupPreview> preview1 = new AtomicReference<>();
        sc.inspectAndStageBackupAsync(appContext, importUri1, preview1::set);
        flushDbAndMain();
        assertTrue(preview1.get().valid);
        assertEquals(1, preview1.get().vehicleCount);
        sc.cancelStagedBackup(preview1.get());

        // Restore null preview returns honest error
        AtomicReference<SettingsController.BackupRestoreSummary> nullRestore = new AtomicReference<>();
        sc.restoreStagedBackupAsync(appContext, null, nullRestore::set);
        assertFalse(nullRestore.get().success);

        // Clear all data then restore from staged backup
        AtomicBoolean cleared = new AtomicBoolean(false);
        sc.clearAllLocalDataAsync(appContext, () -> cleared.set(true));
        flushDbAndMain();
        assertTrue(cleared.get());
        assertEquals(0, onDb(() -> RepositoryProvider.get().getVehicles().getGarageVehiclesSync()).size());

        Uri importUri2 = Uri.parse("content://test.pitstop/import2.zip");
        resolver.registerInputStream(importUri2, new ByteArrayInputStream(zipBytes));
        AtomicReference<SettingsController.StagedBackupPreview> preview2 = new AtomicReference<>();
        sc.inspectAndStageBackupAsync(appContext, importUri2, preview2::set);
        flushDbAndMain();
        assertTrue(preview2.get().valid);

        AtomicReference<SettingsController.BackupRestoreSummary> restored = new AtomicReference<>();
        sc.restoreStagedBackupAsync(appContext, preview2.get(), restored::set);
        flushDbAndMain();
        assertTrue(restored.get().success);
        assertEquals(1, onDb(() -> RepositoryProvider.get().getVehicles().getGarageVehiclesSync()).size());
    }

    // -------------------------------------------------------------------------
    // DiagnosticRepository & ReceiptRepository
    // -------------------------------------------------------------------------

    @Test
    public void diagnosticRepository_saveRetrieveAsyncAndClear_persistsAndRemovesSessions() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "DIA-1", "1500cc", "Sedan", 1000.0, null));
        DiagnosticRepository repo = RepositoryProvider.get().getDiagnostics();

        DiagnosticSession saved = onDb(() -> repo.saveSessionSync(
                v.getVehicleId(), "Clicking noise?", "Civic 2024", "Check CV joint",
                "High", Arrays.asList("CV boot tear", "Loose nut"), "Jack up wheel",
                "Stop if wheel wobbles", "cohere", "COMPLETED"));
        assertNotNull(saved);
        assertTrue(saved.getSessionId() > 0);

        AtomicReference<List<DiagnosticSession>> asyncList = new AtomicReference<>();
        repo.getSessionsAsync(v.getVehicleId(), asyncList::set);
        flushDbAndMain();
        assertEquals(1, asyncList.get().size());
        assertEquals("Clicking noise?", asyncList.get().get(0).getQuestion());

        AtomicBoolean cleared = new AtomicBoolean(false);
        repo.clearSessionsForVehicleAsync(v.getVehicleId(), () -> cleared.set(true));
        flushDbAndMain();
        assertTrue(cleared.get());
        assertTrue(onDb(() -> repo.getSessionsForVehicleSync(v.getVehicleId())).isEmpty());
    }

    @Test
    public void receiptRepository_saveDraftUpdateReviewConfirmAndMissingId_transitionsCorrectly() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Toyota", "Corolla", 2024, "Petrol", "REC-1", "1600cc", "Sedan", 2000.0, null));
        ReceiptRepository repo = RepositoryProvider.get().getReceipts();

        File staged = File.createTempFile("staged_receipt_", ".jpg", appContext.getCacheDir());
        Files.write(staged.toPath(), "fake-jpeg-bytes".getBytes(StandardCharsets.UTF_8));
        try {
            long id = onDb(() -> repo.saveDraftReceiptSync(
                    v.getVehicleId(), staged.getAbsolutePath(), "PSO 5000", "PSO", "5000",
                    "250", "20", "2026-12-20", 0.92f));
            assertTrue(id > 0);

            ReceiptData draft = onDb(() -> repo.getByIdSync(id));
            assertNotNull(draft);
            assertEquals("PSO", draft.getMerchantText());
            assertEquals("5000", draft.getAmountText());

            onDb(() -> {
                repo.updateReviewedDraftSync(id, "Shell", "5500", "275", "20", "2026-12-21");
                repo.updateReviewedDraftSync(99999L, "Missing", "0", "0", "0", "");
                repo.markConfirmedSync(id);
                return null;
            });

            ReceiptData updated = onDb(() -> repo.getByIdSync(id));
            assertEquals("Shell", updated.getMerchantText());
            assertEquals("5500", updated.getAmountText());
            assertNull(onDb(() -> repo.getByIdSync(99999L)));
        } finally {
            staged.delete();
        }
    }
}
