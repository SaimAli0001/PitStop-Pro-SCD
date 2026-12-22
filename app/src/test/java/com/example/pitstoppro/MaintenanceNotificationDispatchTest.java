package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.boundary.NotificationPreviewActivity;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.repository.MaintenanceRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.NotificationHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowPendingIntent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Regression tests verifying each maintenance alert evaluation cycle dispatches
 * at most one notification per newly triggered reminder without duplicate sends.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class MaintenanceNotificationDispatchTest {
    private static final int MAINTENANCE_NOTIFICATION_BASE_ID = 4300;

    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private MaintenanceRepository maintenanceRepo;
    private SettingsRepository settingsRepo;
    private ShadowNotificationManager shadowNotificationManager;
    private AtomicInteger dispatchCount;
    private List<String> dispatchedTitles;
    private List<Integer> dispatchedIds;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();
        ShadowApplication shadowApp = Shadow.extract(appContext);
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS);

        NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancelAll();
        shadowNotificationManager = Shadow.extract(nm);

        dispatchCount = new AtomicInteger(0);
        dispatchedTitles = Collections.synchronizedList(new ArrayList<>());
        dispatchedIds = Collections.synchronizedList(new ArrayList<>());
        NotificationHelper.setMaintenanceDispatchObserverForTesting((id, channelId, title, message, actions) -> {
            dispatchCount.incrementAndGet();
            dispatchedIds.add(id);
            dispatchedTitles.add(title);
        });

        RepositoryProvider.init(appContext);
        RepositoryProvider provider = RepositoryProvider.get();
        db = provider.getDatabase();
        vehicleRepo = provider.getVehicles();
        maintenanceRepo = provider.getMaintenance();
        settingsRepo = provider.getSettings();

        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();
            return null;
        });
    }

    @After
    public void tearDown() {
        NotificationHelper.setMaintenanceDispatchObserverForTesting(null);
        RepositoryProvider.resetForTesting();
    }

    @Test
    public void evaluateAndNotifyMaintenance_dispatchesExactlyOncePerDueReminder() throws Exception {
        runOnDbThread(() -> {
            Vehicle vehicle = vehicleRepo.registerVehicleSync(
                    "Honda", "Civic", 2024, "Petrol", "LEA-101", "1500cc", "Sedan", 14600.0, null);
            vehicleRepo.selectActiveVehicleSync(vehicle.getVehicleId());
            maintenanceRepo.createItemSync(
                    vehicle.getVehicleId(), "Engine Oil", 5000.0, 500.0, 10000.0, null, null);
            return null;
        });

        runOnDbThread(() -> {
            NotificationHelper.evaluateAndNotifyMaintenance(appContext);
            return null;
        });

        List<Reminder> reminders = runOnDbThread(() -> maintenanceRepo.getRemindersSync());
        assertEquals(1, reminders.size());
        Reminder reminder = reminders.get(0);
        assertEquals("SENT", reminder.getStatus());

        assertEquals("Expected exactly one notification dispatch", 1, dispatchCount.get());
        List<Notification> posted = shadowNotificationManager.getAllNotifications();
        assertEquals(1, posted.size());

        int expectedId = MAINTENANCE_NOTIFICATION_BASE_ID + (int) (reminder.getReminderId() % 1000);
        assertEquals(Integer.valueOf(expectedId), dispatchedIds.get(0));
        assertEquals(NotificationHelper.CHANNEL_MAINTENANCE_ALERTS, posted.get(0).getChannelId());
        assertNotNull(posted.get(0).contentIntent);

        ShadowPendingIntent shadowPi = Shadow.extract(posted.get(0).contentIntent);
        Intent savedIntent = shadowPi.getSavedIntent();
        assertEquals(NotificationPreviewActivity.class.getName(), savedIntent.getComponent().getClassName());
    }

    @Test
    public void evaluateAndNotifyMaintenance_secondCycleDoesNotRedispatchSentReminder() throws Exception {
        runOnDbThread(() -> {
            Vehicle vehicle = vehicleRepo.registerVehicleSync(
                    "Honda", "Civic", 2024, "Petrol", "LEA-101", "1500cc", "Sedan", 14600.0, null);
            maintenanceRepo.createItemSync(
                    vehicle.getVehicleId(), "Engine Oil", 5000.0, 500.0, 10000.0, null, null);
            return null;
        });

        runOnDbThread(() -> {
            NotificationHelper.evaluateAndNotifyMaintenance(appContext);
            NotificationHelper.evaluateAndNotifyMaintenance(appContext);
            return null;
        });

        assertEquals(1, dispatchCount.get());
        assertEquals(1, shadowNotificationManager.getAllNotifications().size());
        List<Reminder> reminders = runOnDbThread(() -> maintenanceRepo.getRemindersSync());
        assertEquals(1, reminders.size());
        assertEquals("SENT", reminders.get(0).getStatus());
    }

    @Test
    public void directRepositoryEvaluateDueAlertsSync_preservesSingleNotificationForOtherCallers() throws Exception {
        runOnDbThread(() -> {
            Vehicle vehicle = vehicleRepo.registerVehicleSync(
                    "Suzuki", "Swift", 2023, "Petrol", "LHR-202", "1200cc", "Hatchback", 15200.0, null);
            maintenanceRepo.createItemSync(
                    vehicle.getVehicleId(), "Air Filter", 5000.0, 500.0, 10000.0, null, null);
            return null;
        });

        List<ReminderEntity> triggered = runOnDbThread(() -> maintenanceRepo.evaluateDueAlertsSync());
        assertEquals(1, triggered.size());
        assertEquals("SENT", triggered.get(0).status);

        assertEquals(1, dispatchCount.get());
        assertTrue(dispatchedTitles.get(0).toLowerCase().contains("overdue"));

        List<Reminder> reminders = runOnDbThread(() -> maintenanceRepo.getRemindersSync());
        assertEquals(1, reminders.size());
        assertEquals("SENT", reminders.get(0).getStatus());
    }

    @Test
    public void notifyMaintenanceReminders_skipsAlreadySentAndRespectsDisabledSetting() throws Exception {
        runOnDbThread(() -> {
            Vehicle vehicle = vehicleRepo.registerVehicleSync(
                    "Toyota", "Corolla", 2024, "Petrol", "ISB-303", "1800cc", "Sedan", 15500.0, null);
            maintenanceRepo.createItemSync(
                    vehicle.getVehicleId(), "Brake Fluid", 5000.0, 500.0, 10000.0, null, null);
            return null;
        });

        List<ReminderEntity> firstBatch = runOnDbThread(() -> maintenanceRepo.evaluateDueAlertsSync());
        assertEquals(1, dispatchCount.get());

        // Re-passing already-SENT reminder entities must not dispatch a duplicate notification.
        runOnDbThread(() -> {
            NotificationHelper.notifyMaintenanceReminders(appContext, firstBatch, maintenanceRepo);
            return null;
        });
        assertEquals(1, dispatchCount.get());

        // Disabling maintenance alerts keeps the reminder PENDING and suppresses notification dispatch.
        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.setMaintenanceAlerts(false);
            Vehicle vehicle = vehicleRepo.registerVehicleSync(
                    "Toyota", "Corolla", 2024, "Petrol", "ISB-303", "1800cc", "Sedan", 15500.0, null);
            maintenanceRepo.createItemSync(
                    vehicle.getVehicleId(), "Coolant", 5000.0, 500.0, 10000.0, null, null);
            NotificationHelper.evaluateAndNotifyMaintenance(appContext);
            return null;
        });

        assertEquals(1, dispatchCount.get());
        List<Reminder> reminders = runOnDbThread(() -> maintenanceRepo.getRemindersSync());
        assertEquals(1, reminders.size());
        assertEquals("PENDING", reminders.get(0).getStatus());
    }

    private <T> T runOnDbThread(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }
}
