package com.example.pitstoppro.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.VisibleForTesting;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.boundary.AutoTripVehicleConfirmationActivity;
import com.example.pitstoppro.boundary.FuelActivity;
import com.example.pitstoppro.boundary.NotificationPreviewActivity;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.repository.MaintenanceRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.entity.PendingStationEvent;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.PitStopLogger;

import java.util.List;

/**
 * Manages PitStop Pro's NotificationChannels and posts permission-safe local notifications
 * for maintenance reminders, trip tracking, auto-drive prompts, and station refueling prompts.
 */
public final class NotificationHelper {
    public static final String CHANNEL_TRACKING = "pitstop_tracking";
    public static final String CHANNEL_STATION_PROMPT = "pitstop_station_prompt";
    public static final String CHANNEL_AUTO_DRIVE_PROMPT = "pitstop_auto_drive_prompt";
    public static final String CHANNEL_MAINTENANCE_ALERTS = "pitstop_maintenance_alerts";

    public static final int TRACKING_NOTIFICATION_ID = 4101;
    public static final int STATION_PROMPT_NOTIFICATION_ID = 4201;
    public static final int AUTO_DRIVE_PROMPT_NOTIFICATION_BASE_ID = 4500;
    private static final int MAINTENANCE_NOTIFICATION_BASE_ID = 4300;

    public static final String AUTO_DRIVE_PROMPT_TITLE = "Have you started driving?";
    public static final String AUTO_DRIVE_MULTI_VEHICLE_TITLE = "Driving detected — choose vehicle";
    public static final String AUTO_DRIVE_PROMPT_MESSAGE =
            "PitStop Pro detected sustained movement above 10 km/h. Your trip is being recorded temporarily. Confirm to save this trip.";
    public static final String ACTION_LABEL_YES = "Yes, I'm driving";
    public static final String ACTION_LABEL_CHOOSE_VEHICLE = "Choose Vehicle";
    public static final String ACTION_LABEL_NO = "No, not driving";
    public static final String ACTION_LABEL_LATER = "Later";

    public static final String STATION_PROMPT_TITLE = "Petrol station detected";
    public static final String STATION_ACTION_YES = "Yes, refuelled";
    public static final String STATION_ACTION_YES_LOG = "Yes, Log Fuel";
    public static final String STATION_ACTION_NO = "No, didn't refuel";
    public static final String STATION_ACTION_LATER = "Later";

    private static volatile int sLastAutoDrivePromptNotifId = AUTO_DRIVE_PROMPT_NOTIFICATION_BASE_ID;
    private static volatile NotificationDispatchSink sMaintenanceDispatchObserver;

    /**
     * Installs an optional test observer notified after each maintenance reminder notification is posted.
     *
     * @param observer dispatch sink to invoke, or {@code null} to clear
     */
    @VisibleForTesting
    public static void setMaintenanceDispatchObserverForTesting(NotificationDispatchSink observer) {
        sMaintenanceDispatchObserver = observer;
    }

    /** Diagnostic snapshot reporting whether an Android notification channel is created and enabled. */
    public static final class ChannelHealth {
        public final boolean permissionGranted;
        public final boolean appNotificationsEnabled;
        public final boolean channelExists;
        public final int channelImportance;
        public final boolean channelEnabled;
        public final String statusSummary;

        /**
         * Creates a notification channel health snapshot.
         *
         * @param permissionGranted whether {@code POST_NOTIFICATIONS} is granted (always {@code true} pre-API 33)
         * @param appNotificationsEnabled whether app-level notifications are enabled by the user
         * @param channelExists whether the queried channel exists
         * @param channelImportance Android importance level of the channel
         * @param channelEnabled whether the channel importance is not {@code IMPORTANCE_NONE}
         * @param statusSummary human-readable status summary
         */
        public ChannelHealth(boolean permissionGranted, boolean appNotificationsEnabled,
                             boolean channelExists, int channelImportance,
                             boolean channelEnabled, String statusSummary) {
            this.permissionGranted = permissionGranted;
            this.appNotificationsEnabled = appNotificationsEnabled;
            this.channelExists = channelExists;
            this.channelImportance = channelImportance;
            this.channelEnabled = channelEnabled;
            this.statusSummary = statusSummary;
        }
    }

    /** Outcome returned when attempting to post a system notification. */
    public static final class NotificationPostResult {
        public final boolean posted;
        public final int notificationId;
        public final String channelId;
        public final boolean permissionGranted;
        public final String channelState;
        public final String failureReason;

        /**
         * Creates a notification posting outcome record.
         *
         * @param posted whether the notification was dispatched successfully
         * @param notificationId notification ID targeted or posted
         * @param channelId notification channel ID used
         * @param permissionGranted whether notification permission was granted
         * @param channelState human-readable channel state label
         * @param failureReason failure reason when {@code posted} is {@code false} ({@code null} normalized to empty)
         */
        public NotificationPostResult(boolean posted, int notificationId, String channelId,
                                      boolean permissionGranted, String channelState,
                                      String failureReason) {
            this.posted = posted;
            this.notificationId = notificationId;
            this.channelId = channelId;
            this.permissionGranted = permissionGranted;
            this.channelState = channelState;
            this.failureReason = failureReason != null ? failureReason : "";
        }
    }

    /** Abstraction allowing unit tests to intercept notification dispatches without posting to Android. */
    public interface NotificationDispatchSink {
        /**
         * Receives a notification dispatch request.
         *
         * @param notificationId target notification ID
         * @param channelId notification channel ID
         * @param title notification title text
         * @param message notification body text
         * @param actions action button labels associated with the notification
         */
        void notify(int notificationId, String channelId, String title, String message, String[] actions);
    }

    private NotificationHelper() {}

    /**
     * Computes a deterministic notification ID for an auto-drive candidate prompt within the
     * {@link #AUTO_DRIVE_PROMPT_NOTIFICATION_BASE_ID} range.
     *
     * @param tripId candidate trip ID
     * @return notification ID mapped modulo 500
     */
    public static int getAutoDrivePromptNotificationId(long tripId) {
        long safe = Math.abs(tripId);
        return AUTO_DRIVE_PROMPT_NOTIFICATION_BASE_ID + (int) (safe % 500L);
    }

    /**
     * Creates all PitStop Pro notification channels on Android 8.0+ (API 26+) if not already present.
     *
     * @param context Android context used to access {@link NotificationManager}
     */
    public static void ensureChannels(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;

        NotificationChannel tracking = new NotificationChannel(
                CHANNEL_TRACKING,
                "Trip Tracking",
                NotificationManager.IMPORTANCE_LOW
        );
        tracking.setDescription("Ongoing automatic and manual GPS trip tracking status.");

        NotificationChannel stationPrompt = new NotificationChannel(
                CHANNEL_STATION_PROMPT,
                "Petrol Station Prompts",
                NotificationManager.IMPORTANCE_HIGH
        );
        stationPrompt.setDescription("Prompts when you stop at a petrol station during a trip.");

        NotificationChannel autoDrivePrompt = new NotificationChannel(
                CHANNEL_AUTO_DRIVE_PROMPT,
                "Driving Detection Prompts",
                NotificationManager.IMPORTANCE_HIGH
        );
        autoDrivePrompt.setDescription("High-priority confirmation prompts when sustained movement above 10 km/h is detected.");
        autoDrivePrompt.enableVibration(true);

        NotificationChannel maintAlerts = new NotificationChannel(
                CHANNEL_MAINTENANCE_ALERTS,
                "Maintenance Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
        );
        maintAlerts.setDescription("Due soon and overdue service schedule reminders.");

        nm.createNotificationChannel(tracking);
        nm.createNotificationChannel(stationPrompt);
        nm.createNotificationChannel(autoDrivePrompt);
        nm.createNotificationChannel(maintAlerts);
    }

    /**
     * Inspects permission and channel readiness for {@link #CHANNEL_AUTO_DRIVE_PROMPT}.
     *
     * @param context Android context
     * @return diagnostic {@link ChannelHealth} snapshot
     */
    public static ChannelHealth inspectAutoDriveChannel(Context context) {
        return inspectChannelHealth(context, CHANNEL_AUTO_DRIVE_PROMPT);
    }

    /**
     * Inspects permission and channel readiness for {@link #CHANNEL_STATION_PROMPT}.
     *
     * @param context Android context
     * @return diagnostic {@link ChannelHealth} snapshot
     */
    public static ChannelHealth inspectStationPromptChannel(Context context) {
        return inspectChannelHealth(context, CHANNEL_STATION_PROMPT);
    }

    /**
     * Ensures channels exist and inspects permission, app-level toggle, and channel importance
     * for the given channel ID.
     *
     * @param context Android context
     * @param channelId target notification channel ID
     * @return diagnostic {@link ChannelHealth} snapshot describing readiness
     */
    public static ChannelHealth inspectChannelHealth(Context context, String channelId) {
        if (context == null) {
            return new ChannelHealth(false, false, false, 0, false, "No Context");
        }
        ensureChannels(context);
        boolean permGranted = hasNotificationPermission(context);
        boolean appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled();

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            String summary = !permGranted ? "Permission Denied"
                    : (appEnabled ? "Ready" : "App Notifications Disabled");
            return new ChannelHealth(permGranted, appEnabled, true, 4, appEnabled, summary);
        }

        NotificationManager nm = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = nm != null ? nm.getNotificationChannel(channelId) : null;
        if (channel == null) {
            return new ChannelHealth(permGranted, appEnabled, false,
                    NotificationManager.IMPORTANCE_NONE, false, "Channel Missing");
        }
        int importance = channel.getImportance();
        boolean chEnabled = importance != NotificationManager.IMPORTANCE_NONE;
        String summary;
        if (!permGranted) {
            summary = "POST_NOTIFICATIONS Denied";
        } else if (!appEnabled) {
            summary = "App Notifications Blocked";
        } else if (!chEnabled) {
            summary = "Channel Disabled";
        } else if (importance < NotificationManager.IMPORTANCE_DEFAULT) {
            summary = "Low Importance (" + importance + ")";
        } else if (importance >= NotificationManager.IMPORTANCE_HIGH) {
            summary = "High Importance Ready";
        } else {
            summary = "Default Importance (" + importance + ")";
        }
        return new ChannelHealth(permGranted, appEnabled, true, importance, chEnabled, summary);
    }

    /**
     * Formats the auto-drive confirmation prompt body according to whether multiple non-archived
     * vehicles require explicit user selection.
     *
     * @param suggestedVehicleName optional suggested vehicle display name
     * @param nonArchivedVehicleCount count of active (non-archived) vehicles in the garage
     * @return prompt message string
     */
    public static String buildAutoDrivePromptMessage(String suggestedVehicleName, int nonArchivedVehicleCount) {
        if (VehicleAssociationPolicy.requiresExplicitVehicleSelection(nonArchivedVehicleCount)) {
            if (suggestedVehicleName != null && !suggestedVehicleName.trim().isEmpty()) {
                return "Movement detected above 10 km/h (suggested: " + suggestedVehicleName.trim()
                        + "). Choose which vehicle you are driving to save this trip.";
            }
            return "Movement detected above 10 km/h. Choose which vehicle you are driving to save this trip.";
        }
        return AUTO_DRIVE_PROMPT_MESSAGE;
    }

    /**
     * Validates notification preconditions and dispatches a single-vehicle auto-drive prompt to {@code sink}.
     *
     * @param tripId positive candidate trip ID
     * @param permissionGranted whether {@code POST_NOTIFICATIONS} is granted
     * @param appNotificationsEnabled whether app notifications are enabled
     * @param channelEnabled whether the prompt channel is enabled
     * @param channelImportance Android importance level of the channel
     * @param sink dispatch target receiving the notification payload
     * @return outcome describing whether the prompt was posted or why it was blocked
     */
    public static NotificationPostResult dispatchAutoDrivePrompt(
            long tripId,
            boolean permissionGranted,
            boolean appNotificationsEnabled,
            boolean channelEnabled,
            int channelImportance,
            NotificationDispatchSink sink) {
        return dispatchAutoDrivePrompt(
                tripId, "", 1, permissionGranted, appNotificationsEnabled,
                channelEnabled, channelImportance, sink);
    }

    /**
     * Validates notification preconditions, records diagnostics, and dispatches an auto-drive
     * candidate confirmation prompt (single- or multi-vehicle) to {@code sink}.
     *
     * @param tripId positive candidate trip ID
     * @param suggestedVehicleName optional suggested vehicle name for multi-vehicle prompts
     * @param nonArchivedVehicleCount count of active (non-archived) vehicles in the garage
     * @param permissionGranted whether {@code POST_NOTIFICATIONS} is granted
     * @param appNotificationsEnabled whether app notifications are enabled
     * @param channelEnabled whether the prompt channel is enabled
     * @param channelImportance Android importance level of the channel
     * @param sink dispatch target receiving the notification payload
     * @return outcome describing whether the prompt was posted or why it was blocked
     */
    public static NotificationPostResult dispatchAutoDrivePrompt(
            long tripId,
            String suggestedVehicleName,
            int nonArchivedVehicleCount,
            boolean permissionGranted,
            boolean appNotificationsEnabled,
            boolean channelEnabled,
            int channelImportance,
            NotificationDispatchSink sink) {
        long now = System.currentTimeMillis();
        if (tripId <= 0) {
            AutoDriveDiagnostics.recordNotificationResult(
                    tripId, CHANNEL_AUTO_DRIVE_PROMPT, permissionGranted,
                    "Unknown", "rejected_invalid_trip_id", "Invalid candidate tripId", now);
            return new NotificationPostResult(false, -1, CHANNEL_AUTO_DRIVE_PROMPT,
                    permissionGranted, "Unknown", "Invalid candidate tripId");
        }

        int notifId = getAutoDrivePromptNotificationId(tripId);
        String channelState = !channelEnabled || channelImportance == 0
                ? "Disabled"
                : (channelImportance < 3 ? "Low Importance" : "High/Active");

        if (!permissionGranted) {
            AutoDriveDiagnostics.recordNotificationResult(
                    tripId, CHANNEL_AUTO_DRIVE_PROMPT, false,
                    channelState, "blocked_permission", "POST_NOTIFICATIONS denied", now);
            return new NotificationPostResult(false, notifId, CHANNEL_AUTO_DRIVE_PROMPT,
                    false, channelState, "POST_NOTIFICATIONS denied");
        }
        if (!appNotificationsEnabled) {
            AutoDriveDiagnostics.recordNotificationResult(
                    tripId, CHANNEL_AUTO_DRIVE_PROMPT, true,
                    "App Blocked", "blocked_app_setting", "App notifications disabled by user", now);
            return new NotificationPostResult(false, notifId, CHANNEL_AUTO_DRIVE_PROMPT,
                    true, "App Blocked", "App notifications disabled by user");
        }
        if (!channelEnabled || channelImportance == 0) {
            AutoDriveDiagnostics.recordNotificationResult(
                    tripId, CHANNEL_AUTO_DRIVE_PROMPT, true,
                    "Disabled", "blocked_channel_disabled", "Notification channel disabled by user", now);
            return new NotificationPostResult(false, notifId, CHANNEL_AUTO_DRIVE_PROMPT,
                    true, "Disabled", "Notification channel disabled by user");
        }
        if (sink == null) {
            AutoDriveDiagnostics.recordNotificationResult(
                    tripId, CHANNEL_AUTO_DRIVE_PROMPT, true,
                    channelState, "blocked_no_sink", "Notification sink missing", now);
            return new NotificationPostResult(false, notifId, CHANNEL_AUTO_DRIVE_PROMPT,
                    true, channelState, "Notification sink missing");
        }

        boolean multiVehicle = VehicleAssociationPolicy.requiresExplicitVehicleSelection(nonArchivedVehicleCount);
        String title = multiVehicle ? AUTO_DRIVE_MULTI_VEHICLE_TITLE : AUTO_DRIVE_PROMPT_TITLE;
        String body = buildAutoDrivePromptMessage(suggestedVehicleName, nonArchivedVehicleCount);
        String primaryAction = multiVehicle ? ACTION_LABEL_CHOOSE_VEHICLE : ACTION_LABEL_YES;
        String[] actions = {primaryAction, ACTION_LABEL_NO, ACTION_LABEL_LATER};
        sink.notify(notifId, CHANNEL_AUTO_DRIVE_PROMPT, title, body, actions);
        sLastAutoDrivePromptNotifId = notifId;
        AutoDriveDiagnostics.recordNotificationResult(
                tripId, CHANNEL_AUTO_DRIVE_PROMPT, true,
                channelState, "posted_id_" + notifId, "", now);
        return new NotificationPostResult(true, notifId, CHANNEL_AUTO_DRIVE_PROMPT,
                true, channelState, "");
    }

    /**
     * Posts a high-priority auto-drive confirmation notification for a single-vehicle context.
     *
     * @param context Android context
     * @param tripId candidate trip ID
     * @param provisionalDistanceKm current provisional trip distance in kilometers
     * @return outcome describing whether the notification was posted or blocked
     */
    public static NotificationPostResult postAutoDrivePromptNotification(Context context, long tripId,
                                                                         double provisionalDistanceKm) {
        return postAutoDrivePromptNotification(context, tripId, provisionalDistanceKm, "", 1);
    }

    /**
     * Builds the intent launching {@link AutoTripVehicleConfirmationActivity} for an auto-detected trip.
     *
     * @param context Android context
     * @param tripId candidate trip ID
     * @param notificationId notification ID to dismiss upon resolution
     * @return configured activity launch intent with a unique {@code pitstop://auto-trip-confirm/} data URI
     */
    public static Intent buildAutoTripChooseVehicleIntent(Context context, long tripId, int notificationId) {
        Intent chooseIntent = new Intent(context, AutoTripVehicleConfirmationActivity.class);
        chooseIntent.setData(Uri.parse("pitstop://auto-trip-confirm/" + tripId));
        chooseIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        chooseIntent.putExtra(Constants.EXTRA_TRIP_ID, tripId);
        chooseIntent.putExtra(AutoTripPromptReceiver.EXTRA_NOTIFICATION_ID, notificationId);
        return chooseIntent;
    }

    /**
     * Posts a high-priority auto-drive confirmation notification with Yes/Choose Vehicle, No, and
     * Later actions unless the lifecycle is quiescing or permissions/channel settings block delivery.
     *
     * @param context Android context
     * @param tripId candidate trip ID
     * @param provisionalDistanceKm current provisional trip distance in kilometers
     * @param suggestedVehicleName optional suggested vehicle name for multi-vehicle prompts
     * @param nonArchivedVehicleCount count of active (non-archived) vehicles in the garage
     * @return outcome describing whether the notification was posted or blocked
     */
    public static NotificationPostResult postAutoDrivePromptNotification(
            Context context, long tripId, double provisionalDistanceKm,
            String suggestedVehicleName, int nonArchivedVehicleCount) {
        if (AppLifecycleQuiesceCoordinator.isQuiescing()) {
            int notifId = getAutoDrivePromptNotificationId(tripId);
            return new NotificationPostResult(false, notifId, CHANNEL_AUTO_DRIVE_PROMPT,
                    false, "quiescing", "lifecycle_quiescing");
        }
        if (context == null) {
            return dispatchAutoDrivePrompt(
                    tripId, suggestedVehicleName, nonArchivedVehicleCount, false, false, false, 0, null);
        }
        ChannelHealth health = inspectAutoDriveChannel(context);
        boolean multiVehicle = VehicleAssociationPolicy.requiresExplicitVehicleSelection(nonArchivedVehicleCount);
        return dispatchAutoDrivePrompt(
                tripId,
                suggestedVehicleName,
                nonArchivedVehicleCount,
                health.permissionGranted,
                health.appNotificationsEnabled,
                health.channelEnabled,
                health.channelImportance,
                (notifId, channelId, title, message, actions) -> {
                    int baseReq = 10_000 + (int) (Math.abs(tripId) % 50_000L) * 10;

                    PendingIntent contentPi;
                    PendingIntent piPrimary;
                    if (multiVehicle) {
                        Intent chooseIntent = buildAutoTripChooseVehicleIntent(context, tripId, notifId);
                        PendingIntent choosePi = PendingIntent.getActivity(
                                context, baseReq, chooseIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                        contentPi = choosePi;
                        piPrimary = choosePi;
                    } else {
                        Intent openTripsIntent = new Intent(context, MainActivity.class);
                        openTripsIntent.setData(Uri.parse("pitstop://auto-trip-open/" + tripId));
                        openTripsIntent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_TRIPS);
                        openTripsIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        contentPi = PendingIntent.getActivity(
                                context, baseReq, openTripsIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                        piPrimary = buildPromptActionPendingIntent(
                                context, AutoTripPromptReceiver.ACTION_AUTO_YES, tripId, notifId, baseReq + 1);
                    }

                    PendingIntent piNo = buildPromptActionPendingIntent(
                            context, AutoTripPromptReceiver.ACTION_AUTO_NO, tripId, notifId, baseReq + 2);
                    PendingIntent piLater = buildPromptActionPendingIntent(
                            context, AutoTripPromptReceiver.ACTION_AUTO_LATER, tripId, notifId, baseReq + 3);

                    NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                            .setSmallIcon(R.drawable.ic_nav_trips)
                            .setContentTitle(title)
                            .setContentText(message)
                            .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setCategory(NotificationCompat.CATEGORY_STATUS)
                            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                            .setDefaults(NotificationCompat.DEFAULT_ALL)
                            .setAutoCancel(false)
                            .setOnlyAlertOnce(true)
                            .setContentIntent(contentPi)
                            .addAction(0, actions[0], piPrimary)
                            .addAction(0, actions[1], piNo)
                            .addAction(0, actions[2], piLater);

                    Notification notification = builder.build();
                    try {
                        NotificationManagerCompat.from(context).notify(notifId, notification);
                    } catch (SecurityException ex) {
                        AutoDriveDiagnostics.recordNotificationResult(
                                tripId, channelId, false, health.statusSummary,
                                "security_exception",
                                ex.getMessage() != null ? ex.getMessage() : "SecurityException on notify",
                                System.currentTimeMillis());
                    }
                }
        );
    }

    /**
     * Cancels the most recently posted auto-drive prompt notification.
     *
     * @param context Android context
     */
    public static void cancelAutoDrivePromptNotification(Context context) {
        cancelAutoDrivePromptNotification(context, -1L);
    }

    /**
     * Cancels the auto-drive prompt notification for {@code tripId}, or the most recently posted
     * prompt if {@code tripId} is non-positive.
     *
     * @param context Android context
     * @param tripId candidate trip ID, or {@code <= 0} to cancel the last posted prompt
     */
    public static void cancelAutoDrivePromptNotification(Context context, long tripId) {
        if (context == null) return;
        int notifId = tripId > 0 ? getAutoDrivePromptNotificationId(tripId) : sLastAutoDrivePromptNotifId;
        NotificationManagerCompat.from(context).cancel(notifId);
    }

    /**
     * Cancels a notification with the specified positive ID.
     *
     * @param context Android context
     * @param notificationId positive notification ID to cancel
     */
    public static void cancelNotificationById(Context context, int notificationId) {
        if (context == null || notificationId <= 0) return;
        NotificationManagerCompat.from(context).cancel(notificationId);
    }

    /** Cancels all active tracking, prompt, station, and maintenance notifications safely. */
    public static void cancelAllAppNotifications(Context context) {
        if (context == null) return;
        sLastAutoDrivePromptNotifId = AUTO_DRIVE_PROMPT_NOTIFICATION_BASE_ID;
        try {
            NotificationManagerCompat nm = NotificationManagerCompat.from(context);
            nm.cancelAll();
            nm.cancel(TRACKING_NOTIFICATION_ID);
            nm.cancel(STATION_PROMPT_NOTIFICATION_ID);
        } catch (RuntimeException ex) {
            PitStopLogger.warn("PitStopNotification", "Unable to cancel app notifications", ex);
        }
    }

    /**
     * Formats the petrol station dwell prompt body without vehicle context.
     *
     * @param stationName detected station name, or blank to fall back to generic phrasing
     * @return prompt message string
     */
    public static String buildStationPromptMessage(String stationName) {
        String safeName = (stationName == null || stationName.trim().isEmpty())
                ? "a petrol station" : stationName.trim();
        return "You have stopped near " + safeName + ". Did you refuel?";
    }

    /**
     * Formats the petrol station dwell prompt body including the associated vehicle name or a
     * reminder to select a vehicle when logging fuel.
     *
     * @param stationName detected station name, or blank to fall back to generic phrasing
     * @param vehicleName optional associated vehicle display name
     * @return prompt message string
     */
    public static String buildStationPromptMessage(String stationName, String vehicleName) {
        String safeName = (stationName == null || stationName.trim().isEmpty())
                ? "a petrol station" : stationName.trim();
        if (vehicleName != null && !vehicleName.trim().isEmpty()) {
            return "You stopped near " + safeName + ". Did you refuel?\nVehicle: " + vehicleName.trim();
        }
        return "You stopped near " + safeName + ". Did you refuel?\nSelect your vehicle when logging fuel.";
    }

    /**
     * Validates preconditions and dispatches a petrol station dwell prompt without vehicle context.
     *
     * @param station detected petrol station metadata
     * @param permissionGranted whether {@code POST_NOTIFICATIONS} is granted
     * @param appNotificationsEnabled whether app notifications are enabled
     * @param channelEnabled whether the station prompt channel is enabled
     * @param channelImportance Android importance level of the channel
     * @param sink dispatch target receiving the notification payload
     * @return outcome describing whether the prompt was posted or why it was blocked
     */
    public static NotificationPostResult dispatchStationPrompt(
            StationLookupProvider.StationInfo station,
            boolean permissionGranted,
            boolean appNotificationsEnabled,
            boolean channelEnabled,
            int channelImportance,
            NotificationDispatchSink sink) {
        return dispatchStationPromptInternal(
                station, null, false, permissionGranted, appNotificationsEnabled,
                channelEnabled, channelImportance, sink);
    }

    /**
     * Validates preconditions and dispatches a petrol station dwell prompt including vehicle context.
     *
     * @param station detected petrol station metadata
     * @param vehicleName optional associated vehicle display name
     * @param permissionGranted whether {@code POST_NOTIFICATIONS} is granted
     * @param appNotificationsEnabled whether app notifications are enabled
     * @param channelEnabled whether the station prompt channel is enabled
     * @param channelImportance Android importance level of the channel
     * @param sink dispatch target receiving the notification payload
     * @return outcome describing whether the prompt was posted or why it was blocked
     */
    public static NotificationPostResult dispatchStationPrompt(
            StationLookupProvider.StationInfo station,
            String vehicleName,
            boolean permissionGranted,
            boolean appNotificationsEnabled,
            boolean channelEnabled,
            int channelImportance,
            NotificationDispatchSink sink) {
        return dispatchStationPromptInternal(
                station, vehicleName, true, permissionGranted, appNotificationsEnabled,
                channelEnabled, channelImportance, sink);
    }

    private static NotificationPostResult dispatchStationPromptInternal(
            StationLookupProvider.StationInfo station,
            String vehicleName,
            boolean includeVehicleContext,
            boolean permissionGranted,
            boolean appNotificationsEnabled,
            boolean channelEnabled,
            int channelImportance,
            NotificationDispatchSink sink) {
        long now = System.currentTimeMillis();
        if (station == null || station.placeId == null || station.placeId.trim().isEmpty()) {
            return new NotificationPostResult(false, -1, CHANNEL_STATION_PROMPT,
                    permissionGranted, "Unknown", "Invalid station");
        }
        String channelState = !channelEnabled || channelImportance == 0
                ? "Disabled" : (channelImportance < 3 ? "Low Importance" : "High/Active");
        if (!permissionGranted) {
            AutoDriveDiagnostics.recordNotificationResult(
                    -1L, CHANNEL_STATION_PROMPT, false, channelState,
                    "station_blocked_permission", "POST_NOTIFICATIONS denied", now);
            return new NotificationPostResult(false, STATION_PROMPT_NOTIFICATION_ID,
                    CHANNEL_STATION_PROMPT, false, channelState, "POST_NOTIFICATIONS denied");
        }
        if (!appNotificationsEnabled || !channelEnabled || channelImportance == 0) {
            AutoDriveDiagnostics.recordNotificationResult(
                    -1L, CHANNEL_STATION_PROMPT, true, channelState,
                    "station_blocked_channel", "Station notifications disabled by user", now);
            return new NotificationPostResult(false, STATION_PROMPT_NOTIFICATION_ID,
                    CHANNEL_STATION_PROMPT, true, channelState, "Station notifications disabled by user");
        }
        if (sink == null) {
            return new NotificationPostResult(false, STATION_PROMPT_NOTIFICATION_ID,
                    CHANNEL_STATION_PROMPT, true, channelState, "Notification sink missing");
        }
        String msg = includeVehicleContext
                ? buildStationPromptMessage(station.name, vehicleName)
                : buildStationPromptMessage(station.name);
        String yesLabel = includeVehicleContext ? STATION_ACTION_YES_LOG : STATION_ACTION_YES;
        String[] actions = {yesLabel, STATION_ACTION_NO, STATION_ACTION_LATER};
        sink.notify(STATION_PROMPT_NOTIFICATION_ID, CHANNEL_STATION_PROMPT, STATION_PROMPT_TITLE, msg, actions);
        AutoDriveDiagnostics.recordNotificationResult(
                -1L, CHANNEL_STATION_PROMPT, true, channelState,
                "station_posted_" + station.placeId, "", now);
        return new NotificationPostResult(true, STATION_PROMPT_NOTIFICATION_ID,
                CHANNEL_STATION_PROMPT, true, channelState, "");
    }

    /**
     * Posts a petrol station dwell notification by constructing a transient {@link PendingStationEvent}
     * for the given station and vehicle ID.
     *
     * @param context Android context
     * @param station detected petrol station metadata
     * @param vehicleId associated vehicle ID, or {@code -1} if unspecified
     * @return outcome describing whether the notification was posted or blocked
     */
    public static NotificationPostResult postStationPromptNotification(
            Context context, StationLookupProvider.StationInfo station, long vehicleId) {
        String eventId = station != null && station.placeId != null
                ? station.placeId + "_" + System.currentTimeMillis() : "station_event";
        PendingStationEvent event = new PendingStationEvent(
                eventId, null,
                station != null ? station.placeId : "",
                station != null ? station.name : "",
                station != null ? station.latitude : 0.0,
                station != null ? station.longitude : 0.0,
                vehicleId, "", -1L, System.currentTimeMillis(), false);
        return postStationPromptNotification(context, station, event);
    }

    /**
     * Builds the intent launching {@link FuelActivity} pre-filled with station and pending-event extras.
     *
     * @param context Android context
     * @param station optional detected petrol station metadata
     * @param event optional persisted pending station event
     * @return configured activity launch intent with a unique {@code pitstop://station-event/} data URI
     */
    public static Intent buildStationFuelIntent(Context context, StationLookupProvider.StationInfo station,
                                                PendingStationEvent event) {
        Intent yesIntent = new Intent(context, FuelActivity.class);
        String stableId = (event != null && !event.eventId.isEmpty())
                ? event.eventId : (station != null ? station.placeId : "unknown");
        yesIntent.setData(Uri.parse("pitstop://station-event/" + Uri.encode(stableId)));
        yesIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        yesIntent.putExtra(Constants.EXTRA_FROM_STATION_PROMPT, true);
        if (station != null) {
            yesIntent.putExtra(Constants.EXTRA_PREFILL_STATION, station.name);
            yesIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, station.placeId);
            yesIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_NAME, station.name);
        }
        if (event != null) {
            yesIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_EVENT_ID, event.eventId);
            yesIntent.putExtra(StationPromptActionReceiver.EXTRA_VEHICLE_ID, event.vehicleId);
            yesIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_TRIP_ID, event.tripId);
            yesIntent.putExtra(StationPromptActionReceiver.EXTRA_EVENT_TIMESTAMP, event.detectedAtMs);
            if (event.stationId != null && event.stationId > 0) {
                yesIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_DB_ID, event.stationId.longValue());
            }
        }
        return yesIntent;
    }

    /**
     * Posts a high-priority petrol station dwell notification with Yes, No, and Later actions
     * unless the lifecycle is quiescing or permissions/channel settings block delivery.
     *
     * @param context Android context
     * @param station detected petrol station metadata
     * @param event optional pending station event providing vehicle, trip, and database IDs
     * @return outcome describing whether the notification was posted or blocked
     */
    public static NotificationPostResult postStationPromptNotification(
            Context context, StationLookupProvider.StationInfo station, PendingStationEvent event) {
        if (AppLifecycleQuiesceCoordinator.isQuiescing()) {
            return new NotificationPostResult(false, STATION_PROMPT_NOTIFICATION_ID, CHANNEL_STATION_PROMPT,
                    false, "quiescing", "lifecycle_quiescing");
        }
        String vehicleName = event != null ? event.vehicleName : "";
        if (context == null || station == null) {
            return dispatchStationPrompt(station, vehicleName, false, false, false, 0, null);
        }
        ChannelHealth health = inspectStationPromptChannel(context);
        return dispatchStationPrompt(
                station,
                vehicleName,
                health.permissionGranted,
                health.appNotificationsEnabled,
                health.channelEnabled,
                health.channelImportance,
                (notifId, channelId, title, message, actions) -> {
                    Intent yesIntent = buildStationFuelIntent(context, station, event);
                    PendingIntent piYes = PendingIntent.getActivity(
                            context, 6101, yesIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                    Intent noIntent = new Intent(context, StationPromptActionReceiver.class);
                    noIntent.setData(Uri.parse("pitstop://station-no/" + Uri.encode(station.placeId)));
                    noIntent.setAction(StationPromptActionReceiver.ACTION_NO_DECLINED);
                    noIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, station.placeId);
                    noIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_NAME, station.name);
                    if (event != null) {
                        noIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_EVENT_ID, event.eventId);
                    }
                    PendingIntent piNo = PendingIntent.getBroadcast(
                            context, 6102, noIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                    Intent laterIntent = new Intent(context, StationPromptActionReceiver.class);
                    laterIntent.setData(Uri.parse("pitstop://station-later/" + Uri.encode(station.placeId)));
                    laterIntent.setAction(StationPromptActionReceiver.ACTION_LATER_SNOOZE);
                    laterIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, station.placeId);
                    laterIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_NAME, station.name);
                    if (event != null) {
                        laterIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_EVENT_ID, event.eventId);
                    }
                    PendingIntent piLater = PendingIntent.getBroadcast(
                            context, 6103, laterIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                    Notification notif = new NotificationCompat.Builder(context, channelId)
                            .setSmallIcon(R.drawable.ic_bell)
                            .setContentTitle(title)
                            .setContentText(message)
                            .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setDefaults(NotificationCompat.DEFAULT_ALL)
                            .setAutoCancel(true)
                            .setOnlyAlertOnce(true)
                            .setContentIntent(piYes)
                            .addAction(0, actions[0], piYes)
                            .addAction(0, actions[1], piNo)
                            .addAction(0, actions[2], piLater)
                            .build();

                    try {
                        NotificationManagerCompat.from(context).notify(notifId, notif);
                    } catch (SecurityException ex) {
                        AutoDriveDiagnostics.recordNotificationResult(
                                -1L, channelId, false, health.statusSummary,
                                "station_security_exception", ex.getMessage(), System.currentTimeMillis());
                    }
                }
        );
    }

    /**
     * Builds an immutable broadcast {@link PendingIntent} targeting {@link AutoTripPromptReceiver}
     * for an auto-drive notification action button.
     *
     * @param context Android context
     * @param action receiver intent action string
     * @param tripId candidate trip ID
     * @param notificationId notification ID to dismiss when tapped
     * @param requestCode unique request code for the {@link PendingIntent}
     * @return configured broadcast {@link PendingIntent}
     */
    public static PendingIntent buildPromptActionPendingIntent(Context context, String action,
                                                              long tripId, int notificationId, int requestCode) {
        Intent i = new Intent(context, AutoTripPromptReceiver.class);
        i.setData(Uri.parse("pitstop://auto-trip-action/" + Uri.encode(action) + "/" + tripId));
        i.setAction(action);
        i.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, tripId);
        i.putExtra(AutoTripPromptReceiver.EXTRA_NOTIFICATION_ID, notificationId);
        return PendingIntent.getBroadcast(
                context, requestCode, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Checks whether the app holds {@code POST_NOTIFICATIONS} permission (always {@code true}
     * prior to Android 13 / API 33).
     *
     * @param context Android context
     * @return {@code true} if posting notifications is permitted; {@code false} if {@code context} is {@code null} or denied
     */
    public static boolean hasNotificationPermission(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Posts notifications for unsent maintenance reminders when alerts are enabled, permission is
     * granted, and the lifecycle is not quiescing, marking each posted reminder as {@code SENT}
     * in memory and via {@code repo}.
     *
     * @param context Android context
     * @param reminders candidate reminder entities to notify
     * @param repo optional repository used to persist each reminder's {@code SENT} status
     */
    public static void notifyMaintenanceReminders(Context context,
                                                  List<ReminderEntity> reminders,
                                                  MaintenanceRepository repo) {
        if (context == null || reminders == null || reminders.isEmpty()) return;
        if (AppLifecycleQuiesceCoordinator.isQuiescing()) return;
        ensureChannels(context);
        if (!hasNotificationPermission(context)) return;
        if (RepositoryProvider.isInitialized() && !RepositoryProvider.get().getSettings().isMaintenanceAlerts()) {
            return;
        }

        NotificationManagerCompat nm = NotificationManagerCompat.from(context);
        for (ReminderEntity r : reminders) {
            if (r == null) continue;
            if ("SENT".equals(r.status) || "DISMISSED".equals(r.status) || "RESOLVED".equals(r.status)) {
                continue;
            }
            int notifId = (int) (MAINTENANCE_NOTIFICATION_BASE_ID + (r.reminderId % 1000));
            String title = r.title != null ? r.title : "Maintenance Reminder";
            String message = r.message != null ? r.message : "Service interval threshold reached.";
            Intent intent = new Intent(context, NotificationPreviewActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context,
                    notifId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_MAINTENANCE_ALERTS)
                    .setSmallIcon(R.drawable.ic_bell)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(r.message))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setContentIntent(pi);

            try {
                nm.notify(notifId, builder.build());
                r.status = "SENT";
                NotificationDispatchSink observer = sMaintenanceDispatchObserver;
                if (observer != null) {
                    observer.notify(notifId, CHANNEL_MAINTENANCE_ALERTS, title, message, new String[0]);
                }
                if (repo != null) {
                    repo.markReminderSentSync(r.reminderId);
                }
            } catch (SecurityException ex) {
                PitStopLogger.warn("PitStopNotification",
                        "Maintenance notification permission revoked for reminderId=" + r.reminderId, ex);
            }
        }
    }

    /**
     * Background entry point for periodic maintenance checks.
     * {@link MaintenanceRepository#evaluateDueAlertsSync()} owns single dispatch via
     * {@link #notifyMaintenanceReminders(Context, List, MaintenanceRepository)}.
     */
    public static void evaluateAndNotifyMaintenance(Context context) {
        if (context == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        RepositoryProvider.init(context);
        RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
    }
}
