package com.example.pitstoppro.service;

import android.Manifest;
import android.app.ForegroundServiceStartNotAllowedException;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.boundary.AutoTripVehicleConfirmationActivity;
import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.DriveDetectionTimingTracker;
import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.control.ProvisionalTripBuffer;
import com.example.pitstoppro.control.StationCachePolicy;
import com.example.pitstoppro.control.StationDwellDetector;
import com.example.pitstoppro.control.TrackingStateMachine;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.PendingStationEvent;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.example.pitstoppro.utils.PitStopLogger;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import java.lang.ref.WeakReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Foreground location service supporting both:
 * 1) Preserved manual GPS trips (MANUAL_GPS: direct start -> sample filter -> stop/save).
 * 2) Speed-verified automatic driving detection (AUTO_GPS: >= 10 km/h across 3+ consecutive readings
 *    spanning >= 10s with Activity Recognition suppression -> provisional CANDIDATE recording ->
 *    explicit user Yes / No / Later confirmation -> COMPLETED or PENDING_CONFIRMATION).
 */
public class TripTrackingService extends Service {
    public static final String ACTION_START_TRIP = "com.example.pitstoppro.action.START_TRIP";
    public static final String ACTION_STOP_TRIP = "com.example.pitstoppro.action.STOP_TRIP";
    public static final String ACTION_START_MONITORING = "com.example.pitstoppro.action.START_MONITORING";
    public static final String ACTION_STOP_MONITORING = "com.example.pitstoppro.action.STOP_MONITORING";
    public static final String ACTION_START_AUTO_MONITOR = "com.example.pitstoppro.action.START_AUTO_MONITOR";
    public static final String ACTION_ACTIVITY_UPDATE = "com.example.pitstoppro.action.ACTIVITY_UPDATE";
    public static final String ACTION_CONFIRM_CANDIDATE = "com.example.pitstoppro.action.CONFIRM_CANDIDATE";
    public static final String ACTION_REJECT_CANDIDATE = "com.example.pitstoppro.action.REJECT_CANDIDATE";
    public static final String ACTION_DEFER_CANDIDATE = "com.example.pitstoppro.action.DEFER_CANDIDATE";
    public static final String ACTION_SYNC_SELECTED_VEHICLE = "com.example.pitstoppro.action.SYNC_SELECTED_VEHICLE";

    public static final String EXTRA_VEHICLE_ID = "extra_vehicle_id";
    public static final String EXTRA_TRACKING_SOURCE = "extra_tracking_source";
    public static final String EXTRA_ACTIVITY_STATE = "extra_activity_state";
    public static final String EXTRA_TRIP_ID = "extra_service_trip_id";
    public static final String EXTRA_SELECTED_VEHICLE_ID = "extra_service_selected_vehicle_id";

    private static final long AUTO_MONITOR_IDLE_TIMEOUT_MS = 90_000L;
    private static final long STATIONARY_TO_IDLE_COOLDOWN_MS = 180_000L;
    public static final long AUTO_MONITOR_INTERVAL_MS = 1_000L;
    public static final long AUTO_MONITOR_MIN_INTERVAL_MS = 750L;
    public static final float AUTO_MONITOR_MIN_DISTANCE_M = 0f;
    public static final long LOW_POWER_MONITOR_INTERVAL_MS = 15_000L;
    public static final long LOW_POWER_MONITOR_MIN_INTERVAL_MS = 8_000L;
    public static final float LOW_POWER_MONITOR_MIN_DISTANCE_M = 20f;
    private static final long STATIONARY_WATCH_INTERVAL_MS = 3_000L;
    private static final long STATIONARY_WATCH_MIN_INTERVAL_MS = 2_000L;
    private static final long ACTIVITY_CACHE_FRESHNESS_MS = 30_000L;

    /**
     * High-level operational phase of {@link TripTrackingService}.
     */
    public enum TrackingPhase {
        IDLE,
        MANUAL_ACTIVE,
        AUTO_MONITORING,
        AUTO_CANDIDATE,
        AUTO_CONFIRMED
    }

    /**
     * Immutable UI-facing snapshot of active trip tracking state published via {@link #getLiveState()}.
     */
    public static final class LiveTrackingState {
        public final boolean active;
        public final boolean provisional;
        public final boolean candidatePromptPending;
        public final long tripId;
        public final long vehicleId;
        public final String vehicleName;
        public final double distanceKm;
        public final long durationSeconds;
        public final double currentSpeedKmh;
        public final String trackingSource;
        public final boolean gpsLossMode;
        public final List<LocationSample> routePoints;

        /**
         * Creates an immutable live tracking state snapshot, copying {@code routePoints} into an
         * unmodifiable list.
         *
         * @param active whether tracking or provisional recording is currently active
         * @param provisional whether the active trip is an unconfirmed auto-detected candidate
         * @param candidatePromptPending whether user confirmation is pending for the candidate
         * @param tripId active trip ID, or {@code -1} when inactive
         * @param vehicleId associated vehicle ID, or {@code -1} when unspecified
         * @param vehicleName display name of the associated vehicle
         * @param distanceKm accumulated distance in kilometers
         * @param durationSeconds elapsed trip duration in seconds
         * @param currentSpeedKmh most recent filtered speed in km/h
         * @param trackingSource tracking source identifier (manual or auto GPS)
         * @param gpsLossMode whether the session is currently in GPS-loss mode
         * @param routePoints accepted route location samples collected so far
         */
        public LiveTrackingState(boolean active, boolean provisional, boolean candidatePromptPending,
                                 long tripId, long vehicleId, String vehicleName,
                                 double distanceKm, long durationSeconds, double currentSpeedKmh,
                                 String trackingSource, boolean gpsLossMode,
                                 List<LocationSample> routePoints) {
            this.active = active;
            this.provisional = provisional;
            this.candidatePromptPending = candidatePromptPending;
            this.tripId = tripId;
            this.vehicleId = vehicleId;
            this.vehicleName = vehicleName;
            this.distanceKm = distanceKm;
            this.durationSeconds = durationSeconds;
            this.currentSpeedKmh = currentSpeedKmh;
            this.trackingSource = trackingSource;
            this.gpsLossMode = gpsLossMode;
            this.routePoints = Collections.unmodifiableList(new ArrayList<>(routePoints));
        }

        /**
         * Returns a default inactive tracking state with empty route points and cleared identifiers.
         *
         * @return inactive {@link LiveTrackingState} instance
         */
        public static LiveTrackingState inactive() {
            return new LiveTrackingState(false, false, false, -1L, -1L, "", 0.0, 0L, 0.0,
                    TripRepository.SOURCE_AUTO_GPS, false, Collections.emptyList());
        }
    }

    private static final MutableLiveData<LiveTrackingState> LIVE_STATE =
            new MutableLiveData<>(LiveTrackingState.inactive());
    private static volatile TrackingPhase sCurrentPhase = TrackingPhase.IDLE;
    private static volatile long sActiveTripId = -1L;
    private static volatile long sRejectionCooldownUntilMs = 0L;
    private static volatile WeakReference<TripTrackingService> sRunningInstance = new WeakReference<>(null);

    /** Resets static tracking phase, active trip ID, cooldown, and live state without restarting. */
    public static void resetStaticRuntimeState() {
        sCurrentPhase = TrackingPhase.IDLE;
        sActiveTripId = -1L;
        sRejectionCooldownUntilMs = 0L;
        LIVE_STATE.postValue(LiveTrackingState.inactive());
    }

    /** Immediately quiesces any running service instance, clears static state, and stops the service. */
    public static void forceQuiesceNow(@Nullable Context context) {
        resetStaticRuntimeState();
        TripTrackingService running = sRunningInstance.get();
        if (running != null) {
            running.forceQuiesceInstance();
        }
        if (context != null) {
            try {
                Context appCtx = context.getApplicationContext();
                appCtx.stopService(new Intent(appCtx, TripTrackingService.class));
            } catch (RuntimeException ex) {
                PitStopLogger.warn("PitStopTracking", "stopService skipped during quiesce (already stopped or restricted)", ex);
            }
        }
    }

    /**
     * Testable write guard ensuring late GPS sample callbacks captured before a reset or restore
     * cannot persist stale rows into Room after the lifecycle generation has advanced.
     */
    @VisibleForTesting
    public static boolean persistSampleIfActive(long capturedGeneration,
                                                long tripId,
                                                double latitude,
                                                double longitude,
                                                double speedKmh,
                                                float accuracyMeters,
                                                long sampleTimeMs,
                                                boolean accepted) {
        if (tripId <= 0 || !AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGeneration)) {
            return false;
        }
        if (!RepositoryProvider.isInitialized()) {
            return false;
        }
        RepositoryProvider.get().getTrips().appendSampleSync(
                tripId, latitude, longitude, speedKmh, accuracyMeters, sampleTimeMs, accepted);
        return true;
    }

    /**
     * Returns observable live tracking state updates for UI components.
     *
     * @return {@link LiveData} emitting {@link LiveTrackingState} snapshots
     */
    public static LiveData<LiveTrackingState> getLiveState() {
        return LIVE_STATE;
    }

    /**
     * Checks whether the latest published {@link LiveTrackingState} marks tracking as active.
     *
     * @return {@code true} if a trip is actively tracking or provisionally recording
     */
    public static boolean isCurrentlyTracking() {
        LiveTrackingState st = LIVE_STATE.getValue();
        return st != null && st.active;
    }

    /**
     * Returns whether the service is in any non-idle phase (monitoring, candidate, confirmed, or manual).
     *
     * @return {@code true} if {@code sCurrentPhase} is not {@link TrackingPhase#IDLE}
     */
    public static boolean isMonitoringOrTracking() {
        return sCurrentPhase != TrackingPhase.IDLE;
    }

    /**
     * Checks whether {@code tripId} matches the currently active unconfirmed auto-detected candidate trip.
     *
     * @param tripId trip ID to check
     * @return {@code true} if {@code tripId} is positive and equals the live candidate trip ID
     */
    public static boolean isLiveCandidateTrip(long tripId) {
        return tripId > 0 && sCurrentPhase == TrackingPhase.AUTO_CANDIDATE && sActiveTripId == tripId;
    }

    /** Starts an explicit manual GPS trip immediately (unchanged workflow, never enters confirmation). */
    public static void startTrip(Context context, long vehicleId, String trackingSource) {
        if (context == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_START_TRIP);
        intent.putExtra(EXTRA_VEHICLE_ID, vehicleId);
        intent.putExtra(EXTRA_TRACKING_SOURCE,
                trackingSource != null ? trackingSource : TripRepository.SOURCE_MANUAL_GPS);
        try {
            ContextCompat.startForegroundService(context, intent);
        } catch (IllegalStateException ex) {
            PitStopLogger.warn("PitStopTracking", "Unable to start manual trip foreground service", ex);
        }
    }

    /** Starts persistent background automatic monitoring (called on user opt-in or foreground app open). */
    public static boolean startPersistentMonitoring(Context context) {
        if (context == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return false;
        Context appCtx = context.getApplicationContext();
        RepositoryProvider.init(appCtx);
        if (!RepositoryProvider.get().getSettings().isAutoTripTracking()) {
            return false;
        }
        Intent intent = new Intent(appCtx, TripTrackingService.class);
        intent.setAction(ACTION_START_MONITORING);
        try {
            ContextCompat.startForegroundService(appCtx, intent);
            return true;
        } catch (SecurityException ex) {
            AutoDriveDiagnostics.recordServiceStartError(
                    "SecurityException starting persistent monitoring: " + ex.getMessage(),
                    System.currentTimeMillis());
            return false;
        } catch (IllegalStateException ex) {
            String msg = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && ex instanceof ForegroundServiceStartNotAllowedException)
                    ? "ForegroundServiceStartNotAllowedException (background location permission may be missing)"
                    : "IllegalStateException starting persistent monitoring: " + ex.getMessage();
            AutoDriveDiagnostics.recordServiceStartError(msg, System.currentTimeMillis());
            return false;
        }
    }

    /** Stops continuous monitoring cleanly when user disables auto tracking or taps Stop Monitoring. */
    public static void stopPersistentMonitoring(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_STOP_MONITORING);
        try {
            context.startService(intent);
        } catch (IllegalStateException ex) {
            PitStopLogger.warn("PitStopTracking", "Unable to send stop monitoring command to service", ex);
        }
    }

    /** Starts high-accuracy speed-verification monitoring immediately upon probable movement. */
    public static boolean startAutoMonitor(Context context, long vehicleId, AutoDriveDetector.ActivityState initialState) {
        if (context == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return false;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_START_AUTO_MONITOR);
        intent.putExtra(EXTRA_VEHICLE_ID, vehicleId);
        intent.putExtra(EXTRA_ACTIVITY_STATE, (initialState != null ? initialState : AutoDriveDetector.ActivityState.UNKNOWN).name());
        try {
            ContextCompat.startForegroundService(context, intent);
            return true;
        } catch (SecurityException ex) {
            AutoDriveDiagnostics.recordServiceStartError(
                    "SecurityException starting auto monitor: " + ex.getMessage(), System.currentTimeMillis());
            return false;
        } catch (IllegalStateException ex) {
            String msg = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && ex instanceof ForegroundServiceStartNotAllowedException)
                    ? "ForegroundServiceStartNotAllowedException (background location permission may be missing)"
                    : "IllegalStateException starting auto monitor: " + ex.getMessage();
            AutoDriveDiagnostics.recordServiceStartError(msg, System.currentTimeMillis());
            return false;
        }
    }

    /**
     * Foreground-eligible starter used when the user opens the app while Auto Tracking is enabled,
     * keeping persistent background monitoring active without requiring manual trip clicks.
     */
    public static void startAutoMonitorIfEligible(Context context) {
        if (context == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        Context appCtx = context.getApplicationContext();
        RepositoryProvider.init(appCtx);
        if (!RepositoryProvider.get().getSettings().isAutoTripTracking()) return;
        if (sCurrentPhase != TrackingPhase.IDLE) return;

        boolean hasLoc = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(appCtx, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!hasLoc) return;

        startPersistentMonitoring(appCtx);
    }

    /**
     * Forwards a mapped Activity Recognition state update to the running tracking service when non-idle.
     *
     * @param context Android context
     * @param state latest detected {@link AutoDriveDetector.ActivityState}
     */
    public static void sendActivityUpdate(Context context, AutoDriveDetector.ActivityState state) {
        if (context == null || state == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        if (sCurrentPhase == TrackingPhase.IDLE) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_ACTIVITY_UPDATE);
        intent.putExtra(EXTRA_ACTIVITY_STATE, state.name());
        try {
            context.startService(intent);
        } catch (IllegalStateException ex) {
            PitStopLogger.warn("PitStopTracking", "Unable to forward activity update to tracking service", ex);
        }
    }

    /**
     * Sends a candidate trip decision action (such as reject or defer) to the tracking service.
     *
     * @param context Android context
     * @param action decision intent action constant
     * @param tripId target candidate trip ID
     */
    public static void sendCandidateDecision(Context context, String action, long tripId) {
        if (context == null || action == null || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_TRIP_ID, tripId);
        try {
            context.startService(intent);
        } catch (IllegalStateException | SecurityException ex) {
            PitStopLogger.warn("PitStopTracking", "Unable to send candidate decision action=" + action + " tripId=" + tripId, ex);
        }
    }

    /**
     * Sends a candidate confirmation command assigning the chosen vehicle to {@code tripId}.
     *
     * @param context Android context
     * @param tripId candidate trip ID to confirm
     * @param selectedVehicleId vehicle ID selected by the user
     */
    public static void confirmCandidateWithVehicle(Context context, long tripId, long selectedVehicleId) {
        if (context == null || tripId <= 0 || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_CONFIRM_CANDIDATE);
        intent.putExtra(EXTRA_TRIP_ID, tripId);
        intent.putExtra(EXTRA_SELECTED_VEHICLE_ID, selectedVehicleId);
        try {
            context.startService(intent);
        } catch (IllegalStateException | SecurityException ex) {
            PitStopLogger.warn("PitStopTracking", "Unable to confirm candidate tripId=" + tripId, ex);
        }
    }

    /**
     * Notifies the running tracking service that the user changed the selected vehicle in the app.
     *
     * @param context Android context
     * @param selectedVehicleId newly selected vehicle ID
     */
    public static void notifySelectedVehicleChanged(Context context, long selectedVehicleId) {
        if (context == null || sCurrentPhase == TrackingPhase.IDLE
                || !AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_SYNC_SELECTED_VEHICLE);
        intent.putExtra(EXTRA_SELECTED_VEHICLE_ID, selectedVehicleId);
        try {
            context.startService(intent);
        } catch (IllegalStateException | SecurityException ex) {
            PitStopLogger.warn("PitStopTracking", "Unable to notify selected vehicle change", ex);
        }
    }

    /**
     * Requests that the tracking service stop the currently active trip.
     *
     * @param context Android context
     */
    public static void stopTrip(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, TripTrackingService.class);
        intent.setAction(ACTION_STOP_TRIP);
        context.startService(intent);
    }

    private final Object locationLock = new Object();
    private FusedLocationProviderClient fusedClient;
    private LocationCallback locationCallback;
    private volatile long sessionGeneration = 0L;
    private TrackingStateMachine.GpsPowerProfile currentGpsProfile = TrackingStateMachine.GpsPowerProfile.NONE;
    private boolean manualGpsProfileActive = false;
    private final StationDwellDetector dwellDetector = new StationDwellDetector();
    private StationLookupProvider stationLookup;
    private final AutoDriveDetector autoDriveDetector = new AutoDriveDetector();
    private final ProvisionalTripBuffer provisionalBuffer = new ProvisionalTripBuffer();
    private final TrackingStateMachine stateMachine = new TrackingStateMachine();
    private final DriveDetectionTimingTracker timingTracker = new DriveDetectionTimingTracker();
    private LocationSampleFilter.Sample lastIdleSample = null;

    private volatile TrackingPhase phase = TrackingPhase.IDLE;
    private volatile long activeTripId = -1L;
    private volatile boolean creatingCandidate = false;
    // Four separated vehicle-context scopes (never conflated into one mutable activeVehicleId):
    private long monitoringVehicleId = -1L;
    private String monitoringVehicleName = "";
    private long candidateSuggestedVehicleId = -1L;
    private String candidateSuggestedVehicleName = "";
    private long confirmedTripVehicleId = -1L;
    private String confirmedTripVehicleName = "";
    private long stationWatchTripId = -1L;
    private long stationWatchVehicleId = -1L;
    private String stationWatchVehicleName = "";
    private String trackingSource = TripRepository.SOURCE_MANUAL_GPS;
    private long startedAtMs = 0L;
    private long monitorStartedAtMs = 0L;
    private long stationaryEnteredAtMs = 0L;
    private double accumulatedDistanceKm = 0.0;
    private double currentSpeedKmh = 0.0;
    private double speedSumKmh = 0.0;
    private int speedSamples = 0;
    private boolean candidatePromptPending = false;
    private long promptDispatchedForTripId = -1L;
    private LocationSampleFilter.Sample lastAcceptedSample = null;
    private final List<LocationSample> acceptedPoints = new ArrayList<>();

    /**
     * Registers the running service reference, initializes repositories, notification channels,
     * fused location client, and the Overpass station lookup provider.
     */
    @Override
    public void onCreate() {
        super.onCreate();
        sRunningInstance = new WeakReference<>(this);
        RepositoryProvider.init(this);
        NotificationHelper.ensureChannels(this);
        fusedClient = LocationServices.getFusedLocationProviderClient(this);
        stationLookup = new OverpassStationLookupProvider(this);
        AutoDriveDiagnostics.recordStationLookup(
                stationLookup.getProviderName(),
                stationLookup.isLiveApiConfigured(),
                stationLookup.getCachedStationCount(),
                stationLookup.isLiveApiConfigured() ? "" : stationLookup.getLastLookupStatus(),
                System.currentTimeMillis());
    }

    /**
     * Handles incoming tracking, monitoring, activity-update, vehicle-sync, and candidate-decision
     * commands, or reconstructs persisted monitoring state when recreated with a {@code null} intent.
     *
     * @param intent command intent, or {@code null} on system sticky recreation
     * @param flags delivery flags supplied by Android
     * @param startId unique start request identifier
     * @return {@link #START_STICKY} when monitoring/tracking should stay alive, otherwise {@link #START_NOT_STICKY}
     */
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) {
            forceQuiesceInstance();
            return START_NOT_STICKY;
        }
        if (intent == null) {
            // System-initiated START_STICKY process recreation: reconstruct persisted state safely.
            return recoverPersistedMonitoringSession();
        }
        String action = intent.getAction() != null ? intent.getAction() : ACTION_START_MONITORING;

        if (ACTION_STOP_MONITORING.equals(action)) {
            handleExplicitStopMonitoring();
            return START_NOT_STICKY;
        }
        if (ACTION_STOP_TRIP.equals(action)) {
            stopActiveTripAndReturnOrStop();
            return stateMachine.shouldServiceRemainAlive() ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_ACTIVITY_UPDATE.equals(action)) {
            handleActivityUpdateIntent(intent);
            return stateMachine.shouldServiceRemainAlive() || phase == TrackingPhase.MANUAL_ACTIVE
                    ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_CONFIRM_CANDIDATE.equals(action)) {
            long targetTripId = intent.getLongExtra(EXTRA_TRIP_ID, activeTripId);
            long selectedVehicleId = intent.getLongExtra(EXTRA_SELECTED_VEHICLE_ID, -1L);
            handleConfirmCandidate(targetTripId, selectedVehicleId);
            return stateMachine.shouldServiceRemainAlive() ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_SYNC_SELECTED_VEHICLE.equals(action)) {
            long selectedVehId = intent.getLongExtra(EXTRA_SELECTED_VEHICLE_ID, -1L);
            handleSyncSelectedVehicle(selectedVehId);
            return stateMachine.shouldServiceRemainAlive() || phase == TrackingPhase.MANUAL_ACTIVE
                    ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_REJECT_CANDIDATE.equals(action)) {
            long targetTripId = intent.getLongExtra(EXTRA_TRIP_ID, activeTripId);
            handleRejectCandidate(targetTripId);
            return stateMachine.shouldServiceRemainAlive() ? START_STICKY : START_NOT_STICKY;
        }
        if (ACTION_DEFER_CANDIDATE.equals(action)) {
            handleDeferCandidate();
            return stateMachine.shouldServiceRemainAlive() ? START_STICKY : START_NOT_STICKY;
        }

        if (!hasLocationPermission()) {
            SettingsRepository settings = RepositoryProvider.get().getSettings();
            AutoDriveDiagnostics.recordServiceStartError(
                    "Location permission missing/revoked; stopping tracking service cleanly",
                    System.currentTimeMillis());
            stateMachine.disableMonitoring();
            persistStateSnapshot(settings);
            abortToIdle();
            return START_NOT_STICKY;
        }

        long requestedVehicleId = intent.getLongExtra(EXTRA_VEHICLE_ID, -1L);

        if (ACTION_START_MONITORING.equals(action)) {
            if (!RepositoryProvider.get().getSettings().isAutoTripTracking()) {
                abortToIdle();
                return START_NOT_STICKY;
            }
            if (!startForegroundWithNotification("Automatic vehicle monitoring active")) {
                return START_NOT_STICKY;
            }
            if (phase == TrackingPhase.IDLE) {
                beginIdleMonitoringSession(requestedVehicleId);
            }
            return START_STICKY;
        }

        if (ACTION_START_AUTO_MONITOR.equals(action)) {
            if (!RepositoryProvider.get().getSettings().isAutoTripTracking()) {
                abortToIdle();
                return START_NOT_STICKY;
            }
            AutoDriveDetector.ActivityState initial = parseActivityState(
                    intent.getStringExtra(EXTRA_ACTIVITY_STATE));
            if (phase == TrackingPhase.MANUAL_ACTIVE || phase == TrackingPhase.AUTO_CANDIDATE
                    || phase == TrackingPhase.AUTO_CONFIRMED) {
                return START_STICKY;
            }
            if (phase == TrackingPhase.AUTO_MONITORING
                    && stateMachine.getState() == TrackingStateMachine.MonitoringState.VEHICLE_CANDIDATE) {
                return START_STICKY;
            }
            if (!startForegroundWithNotification("Checking vehicle movement...")) {
                return START_NOT_STICKY;
            }
            beginAutoMonitoring(requestedVehicleId, initial);
            return START_STICKY;
        }

        // Manual Start (ACTION_START_TRIP) — completely preserved manual workflow
        String requestedSource = intent.getStringExtra(EXTRA_TRACKING_SOURCE);
        if (!startForegroundWithNotification("0.0 km • 0 min")) {
            return START_NOT_STICKY;
        }
        if (phase != TrackingPhase.MANUAL_ACTIVE) {
            resetMonitorBuffers();
            beginManualTripSession(requestedVehicleId, requestedSource);
        }
        return START_STICKY;
    }

    /**
     * Records a diagnostic lifecycle entry when the user swipes the task from Recent Apps while
     * keeping active foreground monitoring or manual tracking alive.
     *
     * @param rootIntent root intent of the removed task
     */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Swiping PitStop Pro out of Recent Apps must NOT terminate background automatic monitoring.
        if (stateMachine.shouldServiceRemainAlive() || phase == TrackingPhase.MANUAL_ACTIVE) {
            AutoDriveDiagnostics.recordTrackingLifecycle(
                    stateMachine.getState().name(),
                    currentGpsProfile.name(),
                    "onTaskRemoved: continuing active foreground service",
                    System.currentTimeMillis());
        }
        super.onTaskRemoved(rootIntent);
    }

    private int recoverPersistedMonitoringSession() {
        if (!AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) {
            forceQuiesceInstance();
            return START_NOT_STICKY;
        }
        sessionGeneration = AppLifecycleQuiesceCoordinator.currentGeneration();
        final long capturedGen = sessionGeneration;
        SettingsRepository settings = RepositoryProvider.get().getSettings();
        if (!settings.isAutoTripTracking()) {
            stateMachine.disableMonitoring();
            persistStateSnapshot(settings);
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!hasLocationPermission()) {
            AutoDriveDiagnostics.recordServiceStartError(
                    "Process recreation stopped: location permission revoked",
                    System.currentTimeMillis());
            stateMachine.disableMonitoring();
            persistStateSnapshot(settings);
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!startForegroundWithNotification("Restoring automatic vehicle monitoring...")) {
            return START_NOT_STICKY;
        }
        AutoDriveDiagnostics.recordTrackingLifecycle(
                settings.getMonitoringState(), "RESTORING",
                "System recreated Sticky foreground service; restoring persisted state",
                System.currentTimeMillis());
        ActivityTransitionManager.registerIfPermitted(this);

        final long persistedVehId = settings.getMonitoringVehicleId();
        final TrackingStateMachine.MonitoringState persistedState = TrackingStateMachine.parseOrDefault(
                settings.getMonitoringState(), TrackingStateMachine.MonitoringState.IDLE_MONITORING);
        final long persistedWatchTripId = settings.getStationWatchTripId();
        final long persistedWatchVehicleId = settings.getStationWatchVehicleId();
        final String persistedWatchVehicleName = settings.getStationWatchVehicleName();

        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            Vehicle latestSelected = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            Vehicle monitoringVeh = latestSelected != null ? latestSelected : resolveVehicleSync(persistedVehId);
            if (monitoringVeh == null) {
                MainThreadHelper.post(() -> {
                    if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                        abortToIdle();
                    }
                });
                return;
            }
            TripEntity existingActive = RepositoryProvider.get().getDatabase().tripDao().getActiveTripSync();
            boolean hasCandidate = existingActive != null && existingActive.status == TripStatus.CANDIDATE;
            boolean hasConfirmed = existingActive != null && existingActive.status == TripStatus.ACTIVE
                    && TripRepository.SOURCE_AUTO_GPS.equals(existingActive.trackingSource);
            Vehicle existingTripVehicle = existingActive != null
                    ? resolveVehicleSync(existingActive.vehicleId) : null;

            MainThreadHelper.post(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                    return;
                }
                monitoringVehicleId = monitoringVeh.getVehicleId();
                monitoringVehicleName = monitoringVeh.getDisplayName();
                trackingSource = TripRepository.SOURCE_AUTO_GPS;
                TrackingStateMachine.MonitoringState restored = stateMachine.restoreState(
                        true, persistedState, hasCandidate, hasConfirmed);
                if (restored == TrackingStateMachine.MonitoringState.CONFIRMED_TRIP && existingActive != null) {
                    activeTripId = existingActive.tripId;
                    sActiveTripId = existingActive.tripId;
                    confirmedTripVehicleId = existingActive.vehicleId;
                    confirmedTripVehicleName = existingTripVehicle != null
                            ? existingTripVehicle.getDisplayName() : "";
                    candidateSuggestedVehicleId = -1L;
                    candidateSuggestedVehicleName = "";
                    startedAtMs = existingActive.startedAt;
                    accumulatedDistanceKm = existingActive.distanceKm;
                    setPhase(TrackingPhase.AUTO_CONFIRMED);
                    updateTrackingNotification();
                    publishLiveState(false);
                } else if (restored == TrackingStateMachine.MonitoringState.PROVISIONAL_TRIP && existingActive != null) {
                    activeTripId = existingActive.tripId;
                    sActiveTripId = existingActive.tripId;
                    candidateSuggestedVehicleId = existingActive.vehicleId;
                    candidateSuggestedVehicleName = existingTripVehicle != null
                            ? existingTripVehicle.getDisplayName() : "";
                    confirmedTripVehicleId = -1L;
                    confirmedTripVehicleName = "";
                    startedAtMs = existingActive.startedAt;
                    accumulatedDistanceKm = existingActive.distanceKm;
                    setPhase(TrackingPhase.AUTO_CANDIDATE);
                    updateTrackingNotification();
                    publishLiveState(false);
                } else {
                    setPhase(TrackingPhase.AUTO_MONITORING);
                    monitorStartedAtMs = System.currentTimeMillis();
                    if (restored == TrackingStateMachine.MonitoringState.VEHICLE_STATIONARY
                            || restored == TrackingStateMachine.MonitoringState.STATION_WATCH) {
                        stationaryEnteredAtMs = monitorStartedAtMs;
                        stationWatchTripId = persistedWatchTripId;
                        stationWatchVehicleId = persistedWatchVehicleId;
                        stationWatchVehicleName = persistedWatchVehicleName;
                    }
                    updateMonitoringNotification();
                    LIVE_STATE.postValue(LiveTrackingState.inactive());
                }
                applyPowerProfileForState();
                persistStateSnapshot(settings);
            });
        });
        return START_STICKY;
    }

    private void handleExplicitStopMonitoring() {
        SettingsRepository settings = RepositoryProvider.get().getSettings();
        settings.setAutoTripTracking(false);
        ActivityTransitionManager.unregister(this);
        stateMachine.disableMonitoring();
        settings.clearPendingStationState();
        persistStateSnapshot(settings);
        AutoDriveDiagnostics.recordTrackingLifecycle(
                "DISABLED", "NONE", "User stopped continuous monitoring", System.currentTimeMillis());
        if (activeTripId > 0) {
            stopActiveTripAndReturnOrStop();
        } else {
            abortToIdle();
        }
    }

    private boolean startForegroundWithNotification(String bodyText) {
        int fgType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0;
        try {
            ServiceCompat.startForeground(
                    this,
                    NotificationHelper.TRACKING_NOTIFICATION_ID,
                    buildTrackingNotification(bodyText),
                    fgType
            );
            return true;
        } catch (SecurityException ex) {
            AutoDriveDiagnostics.recordServiceStartError(
                    "SecurityException in startForeground: " + ex.getMessage(), System.currentTimeMillis());
            abortToIdle();
            return false;
        } catch (IllegalStateException ex) {
            AutoDriveDiagnostics.recordServiceStartError(
                    "IllegalStateException in startForeground: " + ex.getMessage(), System.currentTimeMillis());
            abortToIdle();
            return false;
        }
    }

    private void setPhase(TrackingPhase next) {
        this.phase = next;
        sCurrentPhase = next;
        AutoDriveDiagnostics.recordPhaseChange(next.name(), System.currentTimeMillis());
    }

    private void handleSyncSelectedVehicle(long selectedVehicleId) {
        final long capturedGen = sessionGeneration;
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            Vehicle latest = selectedVehicleId > 0
                    ? RepositoryProvider.get().getVehicles().getVehicleByIdSync(selectedVehicleId)
                    : RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            if (latest == null) {
                latest = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            }
            Vehicle resolved = latest;
            MainThreadHelper.post(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (resolved != null) {
                    // Only updates the selected monitoring vehicle for FUTURE candidate trips.
                    // Never mutates confirmedTripVehicleId, candidateSuggestedVehicleId, or stationWatchVehicleId.
                    monitoringVehicleId = resolved.getVehicleId();
                    monitoringVehicleName = resolved.getDisplayName();
                    RepositoryProvider.get().getSettings().setMonitoringVehicleId(monitoringVehicleId);
                }
            });
        });
    }

    private void beginManualTripSession(long requestedVehicleId, String requestedSource) {
        sessionGeneration = AppLifecycleQuiesceCoordinator.currentGeneration();
        final long capturedGen = sessionGeneration;
        setPhase(TrackingPhase.MANUAL_ACTIVE);
        trackingSource = requestedSource != null ? requestedSource : TripRepository.SOURCE_MANUAL_GPS;
        startedAtMs = System.currentTimeMillis();
        accumulatedDistanceKm = 0.0;
        currentSpeedKmh = 0.0;
        speedSumKmh = 0.0;
        speedSamples = 0;
        candidatePromptPending = false;
        promptDispatchedForTripId = -1L;
        lastAcceptedSample = null;
        synchronized (acceptedPoints) {
            acceptedPoints.clear();
        }
        dwellDetector.resetCurrentDwell();
        stationWatchTripId = -1L;
        stationWatchVehicleId = -1L;
        stationWatchVehicleName = "";
        RepositoryProvider.get().getSettings().clearStationWatchContext();

        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            Vehicle v = resolveVehicleSync(requestedVehicleId);
            if (v == null) {
                abortToIdle();
                return;
            }
            Trip started = RepositoryProvider.get().getTrips()
                    .startTripSync(v.getVehicleId(), trackingSource, "GPS Origin");
            if (started == null) {
                abortToIdle();
                return;
            }
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            activeTripId = started.getTripId();
            sActiveTripId = started.getTripId();
            confirmedTripVehicleId = v.getVehicleId();
            confirmedTripVehicleName = v.getDisplayName();
            candidateSuggestedVehicleId = -1L;
            candidateSuggestedVehicleName = "";
            publishLiveState(false);
            MainThreadHelper.post(() -> {
                if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                    startManualLocationUpdates();
                }
            });
        });
    }

    private void beginIdleMonitoringSession(long requestedVehicleId) {
        sessionGeneration = AppLifecycleQuiesceCoordinator.currentGeneration();
        final long capturedGen = sessionGeneration;
        long now = System.currentTimeMillis();
        stateMachine.enableMonitoring();
        setPhase(TrackingPhase.AUTO_MONITORING);
        trackingSource = TripRepository.SOURCE_AUTO_GPS;
        activeTripId = -1L;
        sActiveTripId = -1L;
        creatingCandidate = false;
        monitorStartedAtMs = now;
        startedAtMs = now;
        accumulatedDistanceKm = 0.0;
        currentSpeedKmh = 0.0;
        speedSumKmh = 0.0;
        speedSamples = 0;
        candidatePromptPending = false;
        promptDispatchedForTripId = -1L;
        lastAcceptedSample = null;
        resetMonitorBuffers();
        persistStateSnapshot(RepositoryProvider.get().getSettings());
        AutoDriveDiagnostics.recordTrackingLifecycle(
                stateMachine.getState().name(), stateMachine.getPowerProfile().name(),
                "Persistent background monitoring active", now);

        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            Vehicle v = resolveVehicleSync(requestedVehicleId);
            MainThreadHelper.post(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (v != null) {
                    monitoringVehicleId = v.getVehicleId();
                    monitoringVehicleName = v.getDisplayName();
                    persistStateSnapshot(RepositoryProvider.get().getSettings());
                }
                applyPowerProfileForState();
                updateMonitoringNotification();
            });
        });
    }

    private void beginAutoMonitoring(long requestedVehicleId, AutoDriveDetector.ActivityState initialState) {
        sessionGeneration = AppLifecycleQuiesceCoordinator.currentGeneration();
        final long capturedGen = sessionGeneration;
        long now = System.currentTimeMillis();
        autoDriveDetector.restoreCooldownUntilMs(sRejectionCooldownUntilMs);
        autoDriveDetector.resetCandidateStreak();
        autoDriveDetector.resetStationaryTimer();
        autoDriveDetector.onActivityChanged(initialState, now);

        SettingsRepository settings = RepositoryProvider.get().getSettings();
        if (autoDriveDetector.isInRejectionCooldown(now)
                || AutoDriveDetector.isSuppressedActivity(initialState)) {
            resetMonitorBuffers();
            if (settings.isAutoTripTracking()) {
                transitionToIdleMonitoring();
            } else {
                abortToIdle();
            }
            return;
        }

        stateMachine.enableMonitoring();
        stateMachine.onProbableVehicleMovement();
        setPhase(TrackingPhase.AUTO_MONITORING);
        trackingSource = TripRepository.SOURCE_AUTO_GPS;
        activeTripId = -1L;
        sActiveTripId = -1L;
        creatingCandidate = false;
        monitorStartedAtMs = now;
        startedAtMs = now;
        accumulatedDistanceKm = 0.0;
        currentSpeedKmh = 0.0;
        speedSumKmh = 0.0;
        speedSamples = 0;
        candidatePromptPending = false;
        promptDispatchedForTripId = -1L;
        lastAcceptedSample = null;
        resetMonitorBuffers();
        persistStateSnapshot(settings);
        AutoDriveDiagnostics.recordTrackingLifecycle(
                stateMachine.getState().name(), stateMachine.getPowerProfile().name(),
                "Entered high-accuracy vehicle candidate evaluation", now);

        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            Vehicle v = resolveVehicleSync(requestedVehicleId);
            if (v == null) {
                if (settings.isAutoTripTracking()) {
                    MainThreadHelper.post(() -> {
                        if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                            transitionToIdleMonitoring();
                        }
                    });
                } else {
                    abortToIdle();
                }
                return;
            }
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            monitoringVehicleId = v.getVehicleId();
            monitoringVehicleName = v.getDisplayName();
            persistStateSnapshot(settings);
            MainThreadHelper.post(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                timingTracker.reset();
                timingTracker.markActivityTransition(initialState != null ? initialState.name() : "UNKNOWN", now);
                lastIdleSample = null;
                applyPowerProfileForState();
                requestImmediateCurrentFix();
                updateMonitoringNotification();
            });
        });
    }

    private void transitionToIdleMonitoring() {
        SettingsRepository settings = RepositoryProvider.get().getSettings();
        if (!settings.isAutoTripTracking()) {
            abortToIdle();
            return;
        }
        resetMonitorBuffers();
        timingTracker.reset();
        lastIdleSample = null;
        creatingCandidate = false;
        activeTripId = -1L;
        sActiveTripId = -1L;
        candidateSuggestedVehicleId = -1L;
        candidateSuggestedVehicleName = "";
        candidatePromptPending = false;
        synchronized (acceptedPoints) {
            acceptedPoints.clear();
        }
        lastAcceptedSample = null;
        stateMachine.onCandidateRejectedOrSuppressed();
        if (stateMachine.getState() != TrackingStateMachine.MonitoringState.IDLE_MONITORING) {
            stateMachine.enableMonitoring();
        }
        setPhase(TrackingPhase.AUTO_MONITORING);
        LIVE_STATE.postValue(LiveTrackingState.inactive());
        persistStateSnapshot(settings);
        applyPowerProfileForState();
        updateMonitoringNotification();
        AutoDriveDiagnostics.recordTrackingLifecycle(
                stateMachine.getState().name(), stateMachine.getPowerProfile().name(),
                "Returned to low-power continuous monitoring", System.currentTimeMillis());
    }

    private void startManualLocationUpdates() {
        // Preserved manual GPS configuration (PRIORITY_HIGH_ACCURACY, 4000ms, 2500ms, 3m)
        manualGpsProfileActive = true;
        requestLocationProfile(
                Priority.PRIORITY_HIGH_ACCURACY,
                4000L,
                2500L,
                3f,
                TrackingStateMachine.GpsPowerProfile.HIGH_ACCURACY_ACTIVE);
    }

    private void applyPowerProfileForState() {
        if (phase == TrackingPhase.MANUAL_ACTIVE) {
            startManualLocationUpdates();
            return;
        }
        manualGpsProfileActive = false;
        TrackingStateMachine.GpsPowerProfile desired = stateMachine.getPowerProfile();
        if (desired == TrackingStateMachine.GpsPowerProfile.NONE) {
            stopLocationUpdates();
            return;
        }
        if (desired == TrackingStateMachine.GpsPowerProfile.LOW_POWER_IDLE) {
            requestLocationProfile(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    LOW_POWER_MONITOR_INTERVAL_MS,
                    LOW_POWER_MONITOR_MIN_INTERVAL_MS,
                    LOW_POWER_MONITOR_MIN_DISTANCE_M,
                    desired);
        } else if (desired == TrackingStateMachine.GpsPowerProfile.STATIONARY_WATCH) {
            requestLocationProfile(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    STATIONARY_WATCH_INTERVAL_MS,
                    STATIONARY_WATCH_MIN_INTERVAL_MS,
                    0f,
                    desired);
        } else {
            requestLocationProfile(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    AUTO_MONITOR_INTERVAL_MS,
                    AUTO_MONITOR_MIN_INTERVAL_MS,
                    AUTO_MONITOR_MIN_DISTANCE_M,
                    desired);
        }
    }

    private void requestLocationProfile(int priority, long intervalMs, long minIntervalMs,
                                        float minDistanceM, TrackingStateMachine.GpsPowerProfile profileTag) {
        if (!hasLocationPermission()) {
            AutoDriveDiagnostics.recordServiceStartError(
                    "Location permission denied when requesting " + profileTag.name(),
                    System.currentTimeMillis());
            return;
        }
        synchronized (locationLock) {
            if (locationCallback != null && currentGpsProfile == profileTag && !manualGpsProfileActive) {
                return;
            }
            if (locationCallback != null) {
                stopLocationUpdates();
            }
            currentGpsProfile = profileTag;
            LocationRequest req = new LocationRequest.Builder(priority, intervalMs)
                    .setMinUpdateIntervalMillis(minIntervalMs)
                    .setMinUpdateDistanceMeters(minDistanceM)
                    .build();

            locationCallback = new LocationCallback() {
                @Override
                public void onLocationResult(@NonNull LocationResult result) {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(sessionGeneration)) {
                        return;
                    }
                    for (Location loc : result.getLocations()) {
                        if (loc != null) {
                            handleIncomingLocation(loc);
                        }
                    }
                }
            };

            try {
                fusedClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper());
                AutoDriveDiagnostics.recordTrackingLifecycle(
                        stateMachine.getState().name(), profileTag.name(),
                        String.format(Locale.US, "GPS interval=%dms min=%dms dist=%.0fm",
                                intervalMs, minIntervalMs, minDistanceM),
                        System.currentTimeMillis());
            } catch (SecurityException ex) {
                AutoDriveDiagnostics.recordServiceStartError(
                        "SecurityException requesting location updates: " + ex.getMessage(),
                        System.currentTimeMillis());
                publishLiveState(true);
            }
        }
    }

    private void requestImmediateCurrentFix() {
        final long capturedGen = sessionGeneration;
        if (fusedClient == null || !hasLocationPermission()
                || !AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
        try {
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener(loc -> {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                            return;
                        }
                        if (loc != null && phase == TrackingPhase.AUTO_MONITORING
                                && stateMachine.getState() == TrackingStateMachine.MonitoringState.VEHICLE_CANDIDATE) {
                            handleIncomingLocation(loc);
                        }
                    });
        } catch (SecurityException ex) {
            PitStopLogger.warn("PitStopTracking", "Immediate GPS fix denied by missing location permission", ex);
        }
    }

    /**
     * Evaluates whether an idle or stationary location fix justifies escalating immediately
     * to HIGH_ACCURACY candidate evaluation: either reported speed >= 10 km/h OR displacement
     * >= 25m across 2..60s at >= 15 km/h implied speed even when balanced-power fixes omit speed.
     */
    public static boolean shouldEscalateFromIdle(double speedKmh, boolean hasSpeed, float accuracyM,
                                                 LocationSampleFilter.Sample prevIdle,
                                                 double lat, double lng, long fixTimeMs) {
        if (accuracyM <= 0f || accuracyM > LocationSampleFilter.MAX_ACCURACY_METERS) {
            return false;
        }
        if (hasSpeed && speedKmh >= AutoDriveDetector.AUTO_TRIP_SPEED_THRESHOLD_KMH) {
            return true;
        }
        if (prevIdle != null && fixTimeMs > prevIdle.timestampMs) {
            long dtMs = fixTimeMs - prevIdle.timestampMs;
            if (dtMs >= 2_000L && dtMs <= 60_000L) {
                double distM = LocationSampleFilter.haversineKm(prevIdle.latitude, prevIdle.longitude, lat, lng) * 1000.0;
                double impliedKmh = (distM / 1000.0) / (dtMs / 3_600_000.0);
                return distM >= 25.0 && impliedKmh >= 15.0 && impliedKmh <= LocationSampleFilter.MAX_IMPLIED_SPEED_KMH;
            }
        }
        return false;
    }

    private void handleIncomingLocation(@NonNull Location loc) {
        final long capturedGen = sessionGeneration;
        if (phase == TrackingPhase.IDLE || !AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;

        long wallNow = System.currentTimeMillis();
        long fixTimeMs = loc.getTime() > 0 ? loc.getTime() : wallNow;
        float accuracy = loc.hasAccuracy() ? loc.getAccuracy() : 99f;
        boolean hasSpeed = loc.hasSpeed();
        double speedKmh = hasSpeed ? AutoDriveDetector.mpsToKmh(loc.getSpeed()) : 0.0;
        boolean hasSpeedAcc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && loc.hasSpeedAccuracy();
        double speedAccKmh = hasSpeedAcc ? AutoDriveDetector.mpsToKmh(loc.getSpeedAccuracyMetersPerSecond()) : 0.0;

        if (phase == TrackingPhase.AUTO_MONITORING) {
            if (fixTimeMs < monitorStartedAtMs - 15_000L) {
                return;
            }
            handleAutoMonitoringFix(loc, fixTimeMs, wallNow, accuracy, hasSpeed, speedKmh, hasSpeedAcc, speedAccKmh);
            return;
        }

        if (activeTripId <= 0) return;

        long sampleTimeMs = (phase == TrackingPhase.AUTO_CANDIDATE || phase == TrackingPhase.AUTO_CONFIRMED)
                ? fixTimeMs : wallNow;
        if (lastAcceptedSample != null && sampleTimeMs <= lastAcceptedSample.timestampMs) {
            return;
        }

        LocationSampleFilter.Sample candidate = new LocationSampleFilter.Sample(
                loc.getLatitude(), loc.getLongitude(), accuracy, speedKmh, sampleTimeMs
        );
        LocationSampleFilter.FilterResult eval = LocationSampleFilter.evaluate(lastAcceptedSample, candidate);

        final long tripForSample = activeTripId;
        PitStopDatabase.DB_EXECUTOR.execute(() ->
                persistSampleIfActive(
                        capturedGen, tripForSample, candidate.latitude, candidate.longitude,
                        speedKmh, accuracy, sampleTimeMs, eval.accepted
                ));

        if (eval.accepted) {
            accumulatedDistanceKm += eval.deltaDistanceKm;
            currentSpeedKmh = speedKmh;
            speedSumKmh += speedKmh;
            speedSamples++;
            lastAcceptedSample = candidate;
            synchronized (acceptedPoints) {
                acceptedPoints.add(new LocationSample(
                        acceptedPoints.size() + 1L, activeTripId,
                        candidate.latitude, candidate.longitude, speedKmh, accuracy,
                        LocalDateTime.now(), true
                ));
            }
            if (phase == TrackingPhase.AUTO_CANDIDATE) {
                final double snapDist = accumulatedDistanceKm;
                final double snapAvg = speedSamples > 0 ? (speedSumKmh / speedSamples) : 0.0;
                PitStopDatabase.DB_EXECUTOR.execute(() -> {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                    RepositoryProvider.get().getTrips().updateProvisionalTripProgressSync(
                            tripForSample, snapDist, snapAvg);
                });
            }
            updateTrackingNotification();
            publishLiveState(false);
        } else {
            currentSpeedKmh = speedKmh;
            publishLiveState("accuracy_too_low".equals(eval.rejectionReason));
        }

        if (phase == TrackingPhase.MANUAL_ACTIVE || phase == TrackingPhase.AUTO_CONFIRMED
                || phase == TrackingPhase.AUTO_CANDIDATE) {
            evaluateStationDwell(candidate.latitude, candidate.longitude, accuracy, speedKmh, sampleTimeMs, wallNow);
        }

        if (phase == TrackingPhase.AUTO_CANDIDATE || phase == TrackingPhase.AUTO_CONFIRMED) {
            AutoDriveDetector.SpeedObservation endObs = new AutoDriveDetector.SpeedObservation(
                    speedKmh, hasSpeed, accuracy, hasSpeedAcc, speedAccKmh, sampleTimeMs, eval.accepted);
            AutoDriveDiagnostics.recordGpsEvaluation(
                    sampleTimeMs, autoDriveDetector.getCurrentActivity(), speedKmh, accuracy,
                    hasSpeedAcc, speedAccKmh, autoDriveDetector.getCurrentSustainedDurationMs(),
                    autoDriveDetector.getConsecutiveValidCount(), phase.name(), activeTripId, eval.accepted);
            if (autoDriveDetector.shouldEndTrip(endObs)) {
                finalizeAutoTripOnStationaryEnd();
            }
        }
    }

    private void handleAutoMonitoringFix(@NonNull Location loc, long fixTimeMs, long wallNow, float accuracy,
                                         boolean hasSpeed, double speedKmh,
                                         boolean hasSpeedAcc, double speedAccKmh) {
        TrackingStateMachine.MonitoringState machineState = stateMachine.getState();

        // Expire stale parked STILL (> 20s old) only when genuine tight-accuracy driving >= 15 km/h arrives.
        autoDriveDetector.expireStaleStillIfDriving(speedKmh, hasSpeed, accuracy, fixTimeMs);

        // While stationary/station-watch after a stop, keep evaluating 5s petrol station dwell and watch for departure
        if (machineState == TrackingStateMachine.MonitoringState.VEHICLE_STATIONARY
                || machineState == TrackingStateMachine.MonitoringState.STATION_WATCH
                || machineState == TrackingStateMachine.MonitoringState.IDLE_MONITORING) {
            if (accuracy > 0f && accuracy <= LocationSampleFilter.MAX_ACCURACY_METERS) {
                evaluateStationDwell(loc.getLatitude(), loc.getLongitude(), accuracy, speedKmh, fixTimeMs, wallNow);
            }
            if (shouldEscalateFromIdle(speedKmh, hasSpeed, accuracy, lastIdleSample,
                    loc.getLatitude(), loc.getLongitude(), fixTimeMs)
                    && !AutoDriveDetector.isSuppressedActivity(autoDriveDetector.getCurrentActivity())
                    && !autoDriveDetector.isInRejectionCooldown(fixTimeMs)) {
                timingTracker.reset();
                timingTracker.markFirstLocation(wallNow);
                stateMachine.onProbableVehicleMovement();
                monitorStartedAtMs = wallNow;
                lastIdleSample = null;
                applyPowerProfileForState();
                requestImmediateCurrentFix();
                persistStateSnapshot(RepositoryProvider.get().getSettings());
                updateMonitoringNotification();
            } else {
                if (accuracy > 0f && accuracy <= LocationSampleFilter.MAX_ACCURACY_METERS
                        && (lastIdleSample == null || fixTimeMs > lastIdleSample.timestampMs)) {
                    lastIdleSample = new LocationSampleFilter.Sample(
                            loc.getLatitude(), loc.getLongitude(), accuracy, speedKmh, fixTimeMs);
                }
                if (stateMachine.shouldAllowIdleDowngrade()
                        && stationaryEnteredAtMs > 0
                        && (wallNow - stationaryEnteredAtMs) >= STATIONARY_TO_IDLE_COOLDOWN_MS) {
                    stateMachine.onStationaryIdleCooldownElapsed();
                    stationWatchTripId = -1L;
                    stationWatchVehicleId = -1L;
                    stationWatchVehicleName = "";
                    RepositoryProvider.get().getSettings().clearStationWatchContext();
                    applyPowerProfileForState();
                    persistStateSnapshot(RepositoryProvider.get().getSettings());
                    updateMonitoringNotification();
                }
            }
            if (stateMachine.getState() != TrackingStateMachine.MonitoringState.VEHICLE_CANDIDATE) {
                return;
            }
        }

        timingTracker.markFirstLocation(wallNow);
        LocationSampleFilter.FilterResult eval = provisionalBuffer.recordSample(
                loc.getLatitude(), loc.getLongitude(), accuracy, speedKmh, fixTimeMs);
        if (creatingCandidate) {
            return;
        }
        RepositoryProvider.get().getSettings().setLastAcceptedLocationTs(fixTimeMs);

        boolean filterOkForMonitoring = eval.accepted || "jitter_below_threshold".equals(eval.rejectionReason);
        AutoDriveDetector.SpeedObservation obs = new AutoDriveDetector.SpeedObservation(
                speedKmh, hasSpeed, accuracy, hasSpeedAcc, speedAccKmh, fixTimeMs, filterOkForMonitoring);
        AutoDriveDetector.DetectionDecision decision = autoDriveDetector.evaluateCandidate(obs);

        if (decision != AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY
                && hasSpeed
                && filterOkForMonitoring
                && speedKmh >= AutoDriveDetector.AUTO_TRIP_SPEED_THRESHOLD_KMH
                && accuracy > 0f
                && accuracy <= AutoDriveDetector.MAX_HORIZONTAL_ACCURACY_M) {
            timingTracker.markFirstValidSpeed(speedKmh, accuracy, wallNow);
        }

        AutoDriveDiagnostics.recordGpsEvaluation(
                fixTimeMs,
                autoDriveDetector.getCurrentActivity(),
                speedKmh,
                accuracy,
                hasSpeedAcc,
                speedAccKmh,
                autoDriveDetector.getCurrentSustainedDurationMs(),
                autoDriveDetector.getConsecutiveValidCount(),
                phase.name(),
                -1L,
                filterOkForMonitoring);

        if (decision == AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY) {
            transitionToIdleMonitoring();
            return;
        }

        if (decision == AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE) {
            timingTracker.markCandidateDetected(
                    autoDriveDetector.getConsecutiveValidCount(),
                    autoDriveDetector.getCurrentSustainedDurationMs(),
                    System.currentTimeMillis());
            promoteMonitoringToCandidate();
            return;
        }

        if (!stateMachine.isStationWatchActive()
                && autoDriveDetector.getConsecutiveValidCount() == 0
                && (wallNow - monitorStartedAtMs) >= AUTO_MONITOR_IDLE_TIMEOUT_MS) {
            transitionToIdleMonitoring();
        }
    }

    private void promoteMonitoringToCandidate() {
        final long capturedGen = sessionGeneration;
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
        creatingCandidate = true;
        final ProvisionalTripBuffer.PromotionSnapshot snap = provisionalBuffer.drainForCandidatePromotion();
        final long startMs = snap.startedAtMs > 0 ? snap.startedAtMs : System.currentTimeMillis();

        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            // Lightweight single-query summary avoids N-vehicle KPI/fuel hydration latency
            VehicleRepository.LightweightVehicleSummary summary =
                    RepositoryProvider.get().getVehicles().getLightweightActiveVehicleSummarySync();
            int nonArchivedCount = summary.nonArchivedCount;
            if (summary.activeVehicleId <= 0) {
                AutoDriveDiagnostics.recordCandidateEvent(
                        -1L, "candidate_create_failed_no_vehicle", TrackingPhase.AUTO_MONITORING.name(),
                        System.currentTimeMillis());
                MainThreadHelper.post(() -> {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                    creatingCandidate = false;
                    resetMonitorBuffers();
                    abortToIdle();
                });
                return;
            }
            final long suggestedVehId = summary.activeVehicleId;
            final String suggestedVehName = summary.activeVehicleName;

            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            Trip candidateTrip = RepositoryProvider.get().getTrips()
                    .startCandidateTripSync(suggestedVehId, "GPS Origin", startMs);
            if (candidateTrip == null) {
                AutoDriveDiagnostics.recordCandidateEvent(
                        -1L, "candidate_create_failed", TrackingPhase.AUTO_MONITORING.name(),
                        System.currentTimeMillis());
                MainThreadHelper.post(() -> {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                    creatingCandidate = false;
                    resetMonitorBuffers();
                    abortToIdle();
                });
                return;
            }
            long newTripId = candidateTrip.getTripId();
            timingTracker.markCandidatePersisted(newTripId, System.currentTimeMillis());
            AutoDriveDiagnostics.recordCandidateEvent(
                    newTripId, "candidate_created", TrackingPhase.AUTO_CANDIDATE.name(),
                    System.currentTimeMillis());
            List<LocationSample> domainPts = new ArrayList<>();
            for (ProvisionalTripBuffer.BufferedSample bf : snap.samples) {
                if (!persistSampleIfActive(
                        capturedGen, newTripId, bf.latitude, bf.longitude,
                        bf.speedKmh, bf.accuracyMeters, bf.timestampMs, true)) {
                    return;
                }
                domainPts.add(new LocationSample(domainPts.size() + 1L, newTripId, bf.latitude, bf.longitude,
                        bf.speedKmh, bf.accuracyMeters, LocalDateTime.now(), true));
            }
            double avg = snap.speedSampleCount > 0 ? (snap.speedSumKmh / snap.speedSampleCount) : 0.0;
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            RepositoryProvider.get().getTrips().updateProvisionalTripProgressSync(
                    newTripId, snap.totalDistanceKm, avg);

            MainThreadHelper.post(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                    provisionalBuffer.clear();
                    return;
                }
                creatingCandidate = false;
                if (phase != TrackingPhase.AUTO_MONITORING) {
                    provisionalBuffer.clear();
                    PitStopDatabase.DB_EXECUTOR.execute(() -> {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        RepositoryProvider.get().getTrips().discardCandidateTripSync(newTripId);
                    });
                    return;
                }
                setPhase(TrackingPhase.AUTO_CANDIDATE);
                stateMachine.onCandidatePromotedToProvisional();
                activeTripId = newTripId;
                sActiveTripId = newTripId;
                monitoringVehicleId = suggestedVehId;
                monitoringVehicleName = suggestedVehName;
                candidateSuggestedVehicleId = suggestedVehId;
                candidateSuggestedVehicleName = suggestedVehName;
                confirmedTripVehicleId = -1L;
                confirmedTripVehicleName = "";
                stationWatchTripId = -1L;
                stationWatchVehicleId = -1L;
                stationWatchVehicleName = "";
                RepositoryProvider.get().getSettings().clearStationWatchContext();

                startedAtMs = startMs;
                persistStateSnapshot(RepositoryProvider.get().getSettings());
                accumulatedDistanceKm = snap.totalDistanceKm;
                speedSumKmh = snap.speedSumKmh;
                speedSamples = snap.speedSampleCount;
                lastAcceptedSample = snap.lastAcceptedSample;
                synchronized (acceptedPoints) {
                    acceptedPoints.clear();
                    acceptedPoints.addAll(domainPts);
                }

                List<ProvisionalTripBuffer.BufferedSample> inFlight = provisionalBuffer.drainInFlightSamples();
                if (!inFlight.isEmpty()) {
                    for (ProvisionalTripBuffer.BufferedSample extra : inFlight) {
                        accumulatedDistanceKm += extra.deltaDistanceKm;
                        speedSumKmh += extra.speedKmh;
                        speedSamples++;
                        lastAcceptedSample = extra.toFilterSample();
                        synchronized (acceptedPoints) {
                            acceptedPoints.add(new LocationSample(
                                    acceptedPoints.size() + 1L, newTripId, extra.latitude, extra.longitude,
                                    extra.speedKmh, extra.accuracyMeters, LocalDateTime.now(), true));
                        }
                    }
                    final double updatedDist = accumulatedDistanceKm;
                    final double updatedAvg = speedSamples > 0 ? (speedSumKmh / speedSamples) : 0.0;
                    final List<ProvisionalTripBuffer.BufferedSample> inFlightCopy = new ArrayList<>(inFlight);
                    PitStopDatabase.DB_EXECUTOR.execute(() -> {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        for (ProvisionalTripBuffer.BufferedSample extra : inFlightCopy) {
                            if (!persistSampleIfActive(
                                    capturedGen, newTripId, extra.latitude, extra.longitude,
                                    extra.speedKmh, extra.accuracyMeters, extra.timestampMs, true)) {
                                return;
                            }
                        }
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        RepositoryProvider.get().getTrips().updateProvisionalTripProgressSync(
                                newTripId, updatedDist, updatedAvg);
                    });
                }
                provisionalBuffer.clear();

                autoDriveDetector.resetStationaryTimer();
                dispatchCandidatePromptOnce(newTripId, accumulatedDistanceKm, suggestedVehName, nonArchivedCount);
                updateTrackingNotification();
                publishLiveState(false);
            });
        });
    }

    private void dispatchCandidatePromptOnce(long tripId, double provisionalDistKm,
                                             String suggestedVehicleName, int nonArchivedCount) {
        if (tripId <= 0 || promptDispatchedForTripId == tripId) return;
        promptDispatchedForTripId = tripId;
        candidatePromptPending = false;
        NotificationHelper.NotificationPostResult postResult =
                NotificationHelper.postAutoDrivePromptNotification(
                        this, tripId, provisionalDistKm, suggestedVehicleName, nonArchivedCount);
        timingTracker.markNotificationPosted(tripId, postResult.posted, System.currentTimeMillis());
        AutoDriveDiagnostics.recordCandidateEvent(
                tripId,
                postResult.posted ? "notification_posted" : "notification_blocked:" + postResult.failureReason,
                phase.name(),
                System.currentTimeMillis());
    }

    private void handleActivityUpdateIntent(Intent intent) {
        if (intent == null) return;
        AutoDriveDetector.ActivityState state = parseActivityState(intent.getStringExtra(EXTRA_ACTIVITY_STATE));
        long now = System.currentTimeMillis();
        autoDriveDetector.onActivityChanged(state, now);
        timingTracker.markActivityTransition(state.name(), now);

        if (phase == TrackingPhase.AUTO_MONITORING) {
            if ((state == AutoDriveDetector.ActivityState.IN_VEHICLE
                    || state == AutoDriveDetector.ActivityState.ON_BICYCLE)
                    && !autoDriveDetector.isInRejectionCooldown(now)) {
                stateMachine.onProbableVehicleMovement();
                monitorStartedAtMs = now;
                lastIdleSample = null;
                applyPowerProfileForState();
                requestImmediateCurrentFix();
                persistStateSnapshot(RepositoryProvider.get().getSettings());
                updateMonitoringNotification();
            } else if (AutoDriveDetector.isSuppressedActivity(state)
                    && !stateMachine.isStationWatchActive()) {
                transitionToIdleMonitoring();
            }
        }
    }

    private void handleConfirmCandidate(long targetTripId, long selectedVehicleId) {
        final long capturedGen = sessionGeneration;
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
        NotificationHelper.cancelAutoDrivePromptNotification(this, targetTripId);
        candidatePromptPending = false;
        if (targetTripId <= 0) return;

        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            VehicleRepository vehRepo = RepositoryProvider.get().getVehicles();
            List<Vehicle> activeGarage = vehRepo.getGarageVehiclesSync();
            VehicleAssociationPolicy.VehicleSelectionMode mode =
                    VehicleAssociationPolicy.resolveSelectionMode(activeGarage.size());

            long effectiveVehicleId = selectedVehicleId;
            if (effectiveVehicleId <= 0) {
                if (mode == VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES) {
                    return;
                }
                if (mode == VehicleAssociationPolicy.VehicleSelectionMode.MULTIPLE_VEHICLES) {
                    // Multi-vehicle policy: never auto-confirm without explicit user selection
                    MainThreadHelper.post(() -> {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        Intent chooseIntent = new Intent(this, AutoTripVehicleConfirmationActivity.class);
                        chooseIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        chooseIntent.putExtra(Constants.EXTRA_TRIP_ID, targetTripId);
                        startActivity(chooseIntent);
                    });
                    return;
                }
                Trip existingTrip = RepositoryProvider.get().getTrips().getTripByIdSync(targetTripId);
                VehicleAssociationPolicy.VehicleResolutionResult origRes = existingTrip != null
                        ? vehRepo.resolveVehicleExplicitlySync(existingTrip.getVehicleId())
                        : VehicleAssociationPolicy.VehicleResolutionResult.notFound(-1L);
                if (!VehicleAssociationPolicy.shouldBypassVehicleChooser(activeGarage.size(), origRes.status)) {
                    MainThreadHelper.post(() -> {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        Intent chooseIntent = new Intent(this, AutoTripVehicleConfirmationActivity.class);
                        chooseIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        chooseIntent.putExtra(Constants.EXTRA_TRIP_ID, targetTripId);
                        startActivity(chooseIntent);
                    });
                    return;
                }
                effectiveVehicleId = activeGarage.get(0).getVehicleId();
            }

            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            final long chosenVehicleId = effectiveVehicleId;
            TripRepository trips = RepositoryProvider.get().getTrips();
            if (phase == TrackingPhase.AUTO_CANDIDATE && activeTripId == targetTripId) {
                TripRepository.TripConfirmationResult res =
                        trips.reassignAndPromoteCandidateToActiveSync(targetTripId, chosenVehicleId);
                if (res == null || !res.success || res.trip == null) {
                    return;
                }
                Vehicle confirmedVeh = RepositoryProvider.get().getVehicles().getVehicleByIdSync(res.trip.getVehicleId());
                String confirmedName = confirmedVeh != null ? confirmedVeh.getDisplayName() : "";
                long lockedVehicleId = res.trip.getVehicleId();
                AutoDriveDiagnostics.recordCandidateEvent(
                        targetTripId, "user_confirmed_yes", TrackingPhase.AUTO_CONFIRMED.name(),
                        System.currentTimeMillis());

                MainThreadHelper.post(() -> {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                    if (phase == TrackingPhase.AUTO_CANDIDATE && activeTripId == targetTripId) {
                        confirmedTripVehicleId = lockedVehicleId;
                        confirmedTripVehicleName = confirmedName;
                        candidateSuggestedVehicleId = -1L;
                        candidateSuggestedVehicleName = "";
                        setPhase(TrackingPhase.AUTO_CONFIRMED);
                        stateMachine.onCandidateConfirmed();
                        persistStateSnapshot(RepositoryProvider.get().getSettings());
                        updateTrackingNotification();
                        publishLiveState(false);
                    }
                });
            } else {
                TripRepository.TripConfirmationResult res =
                        trips.confirmPendingTripForVehicleSync(targetTripId, chosenVehicleId);
                if (res != null && res.success) {
                    AutoDriveDiagnostics.recordCandidateEvent(
                            targetTripId, "user_confirmed_pending", TrackingPhase.AUTO_CONFIRMED.name(),
                            System.currentTimeMillis());
                }
            }
        });
    }

    private void handleRejectCandidate(long targetTripId) {
        NotificationHelper.cancelAutoDrivePromptNotification(this, targetTripId);
        candidatePromptPending = false;
        long now = System.currentTimeMillis();
        autoDriveDetector.onCandidateRejected(now);
        sRejectionCooldownUntilMs = autoDriveDetector.getCooldownUntilMs();
        AutoDriveDiagnostics.recordCandidateEvent(
                targetTripId, "user_rejected_no", TrackingPhase.IDLE.name(), now);

        if (targetTripId > 0) {
            final long capturedGen = sessionGeneration;
            PitStopDatabase.DB_EXECUTOR.execute(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                RepositoryProvider.get().getTrips().discardCandidateTripSync(targetTripId);
            });
        }
        if (RepositoryProvider.get().getSettings().isAutoTripTracking()) {
            transitionToIdleMonitoring();
        } else {
            resetMonitorBuffers();
            synchronized (acceptedPoints) {
                acceptedPoints.clear();
            }
            lastAcceptedSample = null;
            abortToIdle();
        }
    }

    private void handleDeferCandidate() {
        NotificationHelper.cancelAutoDrivePromptNotification(this, activeTripId);
        candidatePromptPending = false;
        AutoDriveDiagnostics.recordCandidateEvent(
                activeTripId, "user_deferred_later", phase.name(), System.currentTimeMillis());
        if (phase == TrackingPhase.AUTO_CANDIDATE) {
            publishLiveState(false);
        }
    }

    private void finalizeAutoTripOnStationaryEnd() {
        final TrackingPhase prevPhase = phase;
        final long tripToFinalize = activeTripId;
        final long lockedVehId = confirmedTripVehicleId;
        final String lockedVehName = confirmedTripVehicleName;
        final double dist = accumulatedDistanceKm;
        final double avgSpeed = speedSamples > 0 ? (speedSumKmh / speedSamples) : 0.0;
        final boolean keepMonitoring = RepositoryProvider.get().getSettings().isAutoTripTracking();

        if (prevPhase == TrackingPhase.AUTO_CONFIRMED && tripToFinalize > 0 && lockedVehId > 0) {
            stationWatchTripId = tripToFinalize;
            stationWatchVehicleId = lockedVehId;
            stationWatchVehicleName = lockedVehName;
            RepositoryProvider.get().getSettings().setStationWatchContext(
                    stationWatchTripId, stationWatchVehicleId, stationWatchVehicleName);
        } else {
            stationWatchTripId = -1L;
            stationWatchVehicleId = -1L;
            stationWatchVehicleName = "";
            RepositoryProvider.get().getSettings().clearStationWatchContext();
        }

        NotificationHelper.cancelAutoDrivePromptNotification(this, tripToFinalize);
        candidatePromptPending = false;
        resetMonitorBuffers();
        synchronized (acceptedPoints) {
            acceptedPoints.clear();
        }
        lastAcceptedSample = null;
        activeTripId = -1L;
        sActiveTripId = -1L;
        confirmedTripVehicleId = -1L;
        confirmedTripVehicleName = "";
        candidateSuggestedVehicleId = -1L;
        candidateSuggestedVehicleName = "";
        LIVE_STATE.postValue(LiveTrackingState.inactive());

        if (tripToFinalize > 0) {
            final long capturedGen = sessionGeneration;
            PitStopDatabase.DB_EXECUTOR.execute(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (prevPhase == TrackingPhase.AUTO_CONFIRMED) {
                    RepositoryProvider.get().getTrips()
                            .completeTripSync(tripToFinalize, dist, "Trip Destination", avgSpeed);
                } else {
                    RepositoryProvider.get().getTrips()
                            .finalizeAsPendingConfirmationSync(tripToFinalize, dist, "Trip Destination", avgSpeed);
                }
                MainThreadHelper.post(() -> {
                    if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                        enterPostTripMonitoringOrStop(keepMonitoring);
                    }
                });
            });
        } else {
            enterPostTripMonitoringOrStop(keepMonitoring);
        }
    }

    private void enterPostTripMonitoringOrStop(boolean keepMonitoring) {
        if (!keepMonitoring) {
            stopLocationUpdates();
            stateMachine.disableMonitoring();
            setPhase(TrackingPhase.IDLE);
            persistStateSnapshot(RepositoryProvider.get().getSettings());
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }
        stationaryEnteredAtMs = System.currentTimeMillis();
        stateMachine.onVehicleStopped();
        setPhase(TrackingPhase.AUTO_MONITORING);
        applyPowerProfileForState();
        persistStateSnapshot(RepositoryProvider.get().getSettings());
        updateMonitoringNotification();
        final long capturedGen = sessionGeneration;
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            Vehicle latestSelected = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            MainThreadHelper.post(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (latestSelected != null) {
                    monitoringVehicleId = latestSelected.getVehicleId();
                    monitoringVehicleName = latestSelected.getDisplayName();
                    persistStateSnapshot(RepositoryProvider.get().getSettings());
                }
            });
        });
        AutoDriveDiagnostics.recordTrackingLifecycle(
                stateMachine.getState().name(), stateMachine.getPowerProfile().name(),
                "Vehicle stopped; maintaining stationary watch for station dwell or next departure",
                stationaryEnteredAtMs);
    }

    private void evaluateStationDwell(double lat, double lng, float accuracyM,
                                      double speedKmh, long fixTimeMs, long wallNow) {
        SettingsRepository settings = RepositoryProvider.get().getSettings();
        if (!settings.isPetrolStationPrompts()) return;

        if (stationLookup != null) {
            stationLookup.refreshNearbyStationsAsync(
                    lat, lng, StationCachePolicy.DEFAULT_SEARCH_RADIUS_M, wallNow);
        }
        StationDwellDetector.EvaluationResult res =
                dwellDetector.evaluateFix(lat, lng, speedKmh, accuracyM, fixTimeMs, stationLookup);

        String watchPlaceId = res.watchedStation != null ? res.watchedStation.placeId : "";
        AutoDriveDiagnostics.recordStationEvaluation(
                stationLookup != null ? stationLookup.getProviderName() : "None",
                watchPlaceId,
                res.proximityMeters,
                accuracyM,
                speedKmh,
                res.dwellDurationMs,
                res.validDwellSamples,
                res.state.name(),
                res.triggeredStation != null,
                wallNow);

        boolean hasConfirmedActiveTrip = (phase == TrackingPhase.MANUAL_ACTIVE
                || phase == TrackingPhase.AUTO_CONFIRMED) && activeTripId > 0 && confirmedTripVehicleId > 0;
        boolean inPostTripStationWatch = (stateMachine.getState() == TrackingStateMachine.MonitoringState.VEHICLE_STATIONARY
                || stateMachine.getState() == TrackingStateMachine.MonitoringState.STATION_WATCH)
                && stationWatchTripId > 0 && stationWatchVehicleId > 0;
        final VehicleAssociationPolicy.StationVehicleContext stationCtx =
                VehicleAssociationPolicy.resolveStationEventVehicle(
                        hasConfirmedActiveTrip, activeTripId, confirmedTripVehicleId, confirmedTripVehicleName,
                        inPostTripStationWatch, stationWatchTripId, stationWatchVehicleId, stationWatchVehicleName);

        if (res.state == StationDwellDetector.WatchState.APPROACHING
                || res.state == StationDwellDetector.WatchState.DWELLING) {
            stateMachine.onStationApproached();
            if (res.watchedStation != null) {
                final StationLookupProvider.StationInfo watched = res.watchedStation;
                PendingStationEvent approachEvent = new PendingStationEvent(
                        watched.placeId + "_" + dwellDetector.getDwellStartedAtMs(),
                        null,
                        watched.placeId,
                        watched.name,
                        watched.latitude,
                        watched.longitude,
                        stationCtx.vehicleId,
                        stationCtx.vehicleName,
                        stationCtx.tripId,
                        dwellDetector.getDwellStartedAtMs(),
                        false);
                settings.savePendingStationEvent(approachEvent);
            }
            if (phase == TrackingPhase.AUTO_MONITORING) {
                applyPowerProfileForState();
                updateMonitoringNotification();
            }
        } else if (stateMachine.isStationWatchActive() && res.triggeredStation == null) {
            stateMachine.onStationWatchResolved(speedKmh >= AutoDriveDetector.AUTO_TRIP_SPEED_THRESHOLD_KMH);
            settings.clearPendingStationEvent();
            if (phase == TrackingPhase.AUTO_MONITORING) {
                applyPowerProfileForState();
                updateMonitoringNotification();
            }
        }

        if (res.triggeredStation == null) return;
        if (settings.isStationSnoozed(res.triggeredStation.placeId, wallNow)) {
            dwellDetector.resetCurrentDwell();
            return;
        }

        final StationLookupProvider.StationInfo triggered = res.triggeredStation;
        final long capturedGen = sessionGeneration;
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            PetrolStationEntity dbStation = RepositoryProvider.get().getDatabase()
                    .petrolStationDao().getByPlaceIdSync(triggered.placeId);
            Long dbStationId = dbStation != null ? dbStation.stationId : null;

            long resolvedVehicleId = stationCtx.vehicleId;
            String resolvedVehicleName = stationCtx.vehicleName;
            if (resolvedVehicleId > 0) {
                VehicleAssociationPolicy.VehicleResolutionResult vehCheck =
                        RepositoryProvider.get().getVehicles().resolveVehicleExplicitlySync(resolvedVehicleId);
                if (vehCheck.isValid()) {
                    resolvedVehicleName = vehCheck.vehicle.getDisplayName();
                } else {
                    resolvedVehicleName = "";
                }
            }

            PendingStationEvent event = new PendingStationEvent(
                    triggered.placeId + "_" + wallNow,
                    dbStationId,
                    triggered.placeId,
                    triggered.name,
                    triggered.latitude,
                    triggered.longitude,
                    resolvedVehicleId,
                    resolvedVehicleName,
                    stationCtx.tripId,
                    wallNow,
                    false);
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            settings.savePendingStationEvent(event);

            NotificationHelper.NotificationPostResult postRes =
                    NotificationHelper.postStationPromptNotification(this, triggered, event);
            if (postRes.posted && AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                settings.setLastStationPrompt(triggered.placeId, wallNow);
            }
        });

        if (stateMachine.isStationWatchActive()) {
            stateMachine.onStationWatchResolved(false);
            if (phase == TrackingPhase.AUTO_MONITORING) {
                applyPowerProfileForState();
                updateMonitoringNotification();
            }
        }
    }

    private void stopActiveTripAndReturnOrStop() {
        NotificationHelper.cancelAutoDrivePromptNotification(this, activeTripId);

        final TrackingPhase prevPhase = phase;
        final long tripToClose = activeTripId;
        final long lockedVehId = confirmedTripVehicleId;
        final String lockedVehName = confirmedTripVehicleName;
        final double dist = accumulatedDistanceKm;
        final double avgSpeed = speedSamples > 0 ? (speedSumKmh / speedSamples) : 0.0;
        final boolean keepMonitoring = RepositoryProvider.get().getSettings().isAutoTripTracking()
                && stateMachine.isMonitoringEnabled();

        if ((prevPhase == TrackingPhase.MANUAL_ACTIVE || prevPhase == TrackingPhase.AUTO_CONFIRMED)
                && tripToClose > 0 && lockedVehId > 0) {
            stationWatchTripId = tripToClose;
            stationWatchVehicleId = lockedVehId;
            stationWatchVehicleName = lockedVehName;
            RepositoryProvider.get().getSettings().setStationWatchContext(
                    stationWatchTripId, stationWatchVehicleId, stationWatchVehicleName);
        } else {
            stationWatchTripId = -1L;
            stationWatchVehicleId = -1L;
            stationWatchVehicleName = "";
            RepositoryProvider.get().getSettings().clearStationWatchContext();
        }

        resetMonitorBuffers();
        synchronized (acceptedPoints) {
            acceptedPoints.clear();
        }
        lastAcceptedSample = null;
        creatingCandidate = false;
        activeTripId = -1L;
        sActiveTripId = -1L;
        confirmedTripVehicleId = -1L;
        confirmedTripVehicleName = "";
        candidateSuggestedVehicleId = -1L;
        candidateSuggestedVehicleName = "";
        candidatePromptPending = false;
        LIVE_STATE.postValue(LiveTrackingState.inactive());

        if (tripToClose > 0) {
            final long capturedGen = sessionGeneration;
            PitStopDatabase.DB_EXECUTOR.execute(() -> {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (prevPhase == TrackingPhase.AUTO_CANDIDATE) {
                    RepositoryProvider.get().getTrips()
                            .finalizeAsPendingConfirmationSync(tripToClose, dist, "Trip Destination", avgSpeed);
                } else {
                    RepositoryProvider.get().getTrips()
                            .completeTripSync(tripToClose, dist, "Trip Destination", avgSpeed);
                }
                MainThreadHelper.post(() -> {
                    if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                        enterPostTripMonitoringOrStop(keepMonitoring);
                    }
                });
            });
        } else {
            enterPostTripMonitoringOrStop(keepMonitoring);
        }
    }

    private void abortToIdle() {
        MainThreadHelper.post(() -> {
            stopLocationUpdates();
            NotificationHelper.cancelAutoDrivePromptNotification(this, activeTripId);
            resetMonitorBuffers();
            synchronized (acceptedPoints) {
                acceptedPoints.clear();
            }
            lastAcceptedSample = null;
            creatingCandidate = false;
            setPhase(TrackingPhase.IDLE);
            activeTripId = -1L;
            sActiveTripId = -1L;
            confirmedTripVehicleId = -1L;
            confirmedTripVehicleName = "";
            candidateSuggestedVehicleId = -1L;
            candidateSuggestedVehicleName = "";
            candidatePromptPending = false;
            LIVE_STATE.postValue(LiveTrackingState.inactive());
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        });
    }

    /**
     * Immediately stops tracking and clears all in-memory session/vehicle/buffer state
     * without saving or completing any in-flight trip and without touching persisted user settings.
     */
    void forceQuiesceInstance() {
        sessionGeneration = 0L;
        creatingCandidate = false;
        setPhase(TrackingPhase.IDLE);
        activeTripId = -1L;
        sActiveTripId = -1L;
        monitoringVehicleId = -1L;
        monitoringVehicleName = "";
        candidateSuggestedVehicleId = -1L;
        candidateSuggestedVehicleName = "";
        confirmedTripVehicleId = -1L;
        confirmedTripVehicleName = "";
        stationWatchTripId = -1L;
        stationWatchVehicleId = -1L;
        stationWatchVehicleName = "";
        startedAtMs = 0L;
        monitorStartedAtMs = 0L;
        stationaryEnteredAtMs = 0L;
        accumulatedDistanceKm = 0.0;
        currentSpeedKmh = 0.0;
        speedSumKmh = 0.0;
        speedSamples = 0;
        candidatePromptPending = false;
        promptDispatchedForTripId = -1L;
        lastAcceptedSample = null;
        lastIdleSample = null;
        synchronized (acceptedPoints) {
            acceptedPoints.clear();
        }
        provisionalBuffer.clear();
        dwellDetector.resetCurrentDwell();
        autoDriveDetector.resetCandidateStreak();
        autoDriveDetector.resetStationaryTimer();
        autoDriveDetector.restoreCooldownUntilMs(0L);
        timingTracker.reset();
        stateMachine.disableMonitoring();
        if (stationLookup instanceof OverpassStationLookupProvider) {
            ((OverpassStationLookupProvider) stationLookup).clearInMemoryCache();
        }
        stopLocationUpdates();
        LIVE_STATE.postValue(LiveTrackingState.inactive());
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ex) {
            PitStopLogger.warn("PitStopTracking", "stopForeground failed during quiesce", ex);
        }
        try {
            stopSelf();
        } catch (Throwable ex) {
            PitStopLogger.warn("PitStopTracking", "stopSelf failed during quiesce", ex);
        }
    }

    private void stopLocationUpdates() {
        synchronized (locationLock) {
            manualGpsProfileActive = false;
            currentGpsProfile = TrackingStateMachine.GpsPowerProfile.NONE;
            if (locationCallback != null) {
                LocationCallback cb = locationCallback;
                locationCallback = null;
                if (fusedClient != null) {
                    try {
                        fusedClient.removeLocationUpdates(cb);
                    } catch (RuntimeException ex) {
                        PitStopLogger.warn("PitStopTracking", "removeLocationUpdates failed during teardown", ex);
                    }
                }
            }
        }
    }

    private void persistStateSnapshot(SettingsRepository settings) {
        if (settings == null) return;
        settings.setMonitoringState(stateMachine.getState().name());
        if (monitoringVehicleId > 0) {
            settings.setMonitoringVehicleId(monitoringVehicleId);
        }
        if (phase == TrackingPhase.AUTO_CANDIDATE) {
            settings.setCandidateTripId(activeTripId);
            settings.setActiveTripId(-1L);
        } else if (phase == TrackingPhase.AUTO_CONFIRMED || phase == TrackingPhase.MANUAL_ACTIVE) {
            settings.setActiveTripId(activeTripId);
            settings.setCandidateTripId(-1L);
        } else {
            settings.setActiveTripId(-1L);
            settings.setCandidateTripId(-1L);
        }
    }

    private void resetMonitorBuffers() {
        provisionalBuffer.clear();
    }

    private Vehicle resolveVehicleSync(long requestedVehicleId) {
        return requestedVehicleId > 0
                ? RepositoryProvider.get().getVehicles().getVehicleByIdSync(requestedVehicleId)
                : RepositoryProvider.get().getVehicles().getActiveVehicleSync();
    }

    private void publishLiveState(boolean gpsLoss) {
        if (phase == TrackingPhase.IDLE || phase == TrackingPhase.AUTO_MONITORING) {
            LIVE_STATE.postValue(LiveTrackingState.inactive());
            return;
        }
        long elapsedSec = startedAtMs > 0 ? Math.max(0L, (System.currentTimeMillis() - startedAtMs) / 1000L) : 0L;
        List<LocationSample> snapshot;
        synchronized (acceptedPoints) {
            snapshot = new ArrayList<>(acceptedPoints);
        }
        boolean isConfirmedPhase = phase == TrackingPhase.MANUAL_ACTIVE || phase == TrackingPhase.AUTO_CONFIRMED;
        long liveVehId = isConfirmedPhase ? confirmedTripVehicleId : candidateSuggestedVehicleId;
        String liveVehName = isConfirmedPhase ? confirmedTripVehicleName : candidateSuggestedVehicleName;
        LIVE_STATE.postValue(new LiveTrackingState(
                true,
                phase == TrackingPhase.AUTO_CANDIDATE,
                candidatePromptPending,
                activeTripId,
                liveVehId,
                liveVehName,
                accumulatedDistanceKm,
                elapsedSec,
                currentSpeedKmh,
                trackingSource,
                gpsLoss,
                snapshot
        ));
    }

    private void updateMonitoringNotification() {
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(sessionGeneration)) return;
        if (!NotificationHelper.hasNotificationPermission(this)) return;
        TrackingStateMachine.MonitoringState ms = stateMachine.getState();
        String body;
        if (ms == TrackingStateMachine.MonitoringState.STATION_WATCH) {
            String stName = dwellDetector.getCurrentPlaceName();
            body = stName.isEmpty() ? "Evaluating stop near petrol station..." : "Stopped near " + stName + "...";
        } else if (ms == TrackingStateMachine.MonitoringState.VEHICLE_STATIONARY) {
            body = "Vehicle stationary • watching for fuel stop or departure";
        } else if (ms == TrackingStateMachine.MonitoringState.VEHICLE_CANDIDATE) {
            body = "Checking vehicle movement...";
        } else {
            body = "Automatic vehicle monitoring active";
        }
        try {
            NotificationManagerCompat.from(this).notify(
                    NotificationHelper.TRACKING_NOTIFICATION_ID,
                    buildTrackingNotification(body)
            );
        } catch (SecurityException ex) {
            PitStopLogger.warn("PitStopTracking", "Notification permission revoked while updating monitoring notification", ex);
        }
    }

    private void updateTrackingNotification() {
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(sessionGeneration)) return;
        if (!NotificationHelper.hasNotificationPermission(this)) return;
        long elapsedSec = startedAtMs > 0 ? Math.max(0L, (System.currentTimeMillis() - startedAtMs) / 1000L) : 0L;
        long mins = Math.max(0L, elapsedSec / 60L);
        String prefix = phase == TrackingPhase.AUTO_CANDIDATE ? "Provisional: " : "";
        String body = prefix + String.format(Locale.US, "%.1f km • %d min", accumulatedDistanceKm, mins);
        try {
            NotificationManagerCompat.from(this).notify(
                    NotificationHelper.TRACKING_NOTIFICATION_ID,
                    buildTrackingNotification(body)
            );
        } catch (SecurityException ex) {
            PitStopLogger.warn("PitStopTracking", "Notification permission revoked while updating active trip notification", ex);
        }
    }

    private Notification buildTrackingNotification(String body) {
        Intent openTrips = new Intent(this, MainActivity.class);
        openTrips.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_TRIPS);
        openTrips.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(
                this, 6001, openTrips, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        boolean activeTripMode = phase == TrackingPhase.MANUAL_ACTIVE
                || phase == TrackingPhase.AUTO_CANDIDATE
                || phase == TrackingPhase.AUTO_CONFIRMED;

        Intent actionIntent = new Intent(this, TripTrackingService.class);
        actionIntent.setAction(activeTripMode ? ACTION_STOP_TRIP : ACTION_STOP_MONITORING);
        PendingIntent actionPi = PendingIntent.getService(
                this, activeTripMode ? 6002 : 6003, actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title;
        if (phase == TrackingPhase.AUTO_CANDIDATE) {
            title = "PitStop Pro Provisional Recording";
        } else if (activeTripMode) {
            title = "PitStop Pro Trip Tracking Active";
        } else {
            title = "PitStop Pro Auto Monitoring";
        }
        return new NotificationCompat.Builder(this, NotificationHelper.CHANNEL_TRACKING)
                .setSmallIcon(R.drawable.ic_nav_trips)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentPi)
                .addAction(0, activeTripMode ? "Stop Trip" : "Stop Monitoring", actionPi)
                .build();
    }

    private static AutoDriveDetector.ActivityState parseActivityState(String raw) {
        if (raw == null || raw.trim().isEmpty()) return AutoDriveDetector.ActivityState.UNKNOWN;
        try {
            return AutoDriveDetector.ActivityState.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return AutoDriveDetector.ActivityState.UNKNOWN;
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Returns {@code null} because {@link TripTrackingService} is a started service and does not
     * support binding.
     *
     * @param intent bind intent (unused)
     * @return always {@code null}
     */
    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /**
     * Clears the running instance reference, stops location updates, and resets static phase and
     * active trip tracking fields.
     */
    @Override
    public void onDestroy() {
        if (sRunningInstance.get() == this) {
            sRunningInstance = new WeakReference<>(null);
        }
        stopLocationUpdates();
        sCurrentPhase = TrackingPhase.IDLE;
        sActiveTripId = -1L;
        super.onDestroy();
    }
}
