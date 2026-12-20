package com.example.pitstoppro.service;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.work.WorkManager;

import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.data.remote.FuelPriceProvider;
import com.example.pitstoppro.data.remote.SharedPrefsFuelPriceCache;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.utils.PitStopLogger;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Coordinates safe shutdown, cancellation, cache invalidation, and generation-epoch guards
 * across background tracking, Activity Transitions, notifications, WorkManager jobs, and
 * async callbacks during destructive lifecycle operations (Clear Data and Backup Restore).
 */
public final class AppLifecycleQuiesceCoordinator {
    private static final AtomicLong LIFECYCLE_GENERATION = new AtomicLong(1L);
    private static final AtomicInteger ACTIVE_QUIESCE_COUNT = new AtomicInteger(0);
    private static volatile QuiesceDelegate sDelegate = new DefaultQuiesceDelegate();

    private AppLifecycleQuiesceCoordinator() {}

    /** Abstraction for the ordered quiesce actions so unit tests can observe or wrap real execution. */
    public interface QuiesceDelegate {
        void stopTrackingService(@NonNull Context appContext);
        void unregisterActivityTransitions(@NonNull Context appContext);
        void cancelAppNotifications(@NonNull Context appContext);
        void cancelPendingBackgroundWork(@NonNull Context appContext);
        void clearRuntimeCaches(@NonNull Context appContext);
    }

    /** Default production implementation delegating to Android services, managers, and caches. */
    public static class DefaultQuiesceDelegate implements QuiesceDelegate {
        @Override
        public void stopTrackingService(@NonNull Context appContext) {
            TripTrackingService.forceQuiesceNow(appContext);
        }

        @Override
        public void unregisterActivityTransitions(@NonNull Context appContext) {
            ActivityTransitionManager.unregister(appContext);
            ActivityTransitionReceiver.resetState();
        }

        @Override
        public void cancelAppNotifications(@NonNull Context appContext) {
            NotificationHelper.cancelAllAppNotifications(appContext);
        }

        @Override
        public void cancelPendingBackgroundWork(@NonNull Context appContext) {
            try {
                if (WorkManager.isInitialized()) {
                    WorkManager.getInstance(appContext)
                            .cancelUniqueWork(MaintenanceAlertWorker.WORK_NAME);
                }
            } catch (RuntimeException ex) {
                PitStopLogger.info("PitStopLifecycle", "Skipping WorkManager cancellation (not initialized): " + ex.getMessage());
            }
        }

        @Override
        public void clearRuntimeCaches(@NonNull Context appContext) {
            if (RepositoryProvider.isInitialized()) {
                RepositoryProvider rp = RepositoryProvider.get();
                FuelPriceProvider fpp = rp.getFuelPriceProvider();
                if (fpp != null) {
                    fpp.clearCache();
                }
                rp.getSettings().clearTransientRuntimeState();
            }
            new SharedPrefsFuelPriceCache(appContext).clear();
            AutoDriveDiagnostics.reset();
            ActivityTransitionReceiver.resetState();
            TripTrackingService.resetStaticRuntimeState();
        }
    }

    /** Idempotent guard releasing the quiesce state and advancing the epoch when closed. */
    public static final class QuiesceToken implements AutoCloseable {
        private final AtomicBoolean closed = new AtomicBoolean(false);

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                LIFECYCLE_GENERATION.incrementAndGet();
                ACTIVE_QUIESCE_COUNT.updateAndGet(cur -> Math.max(0, cur - 1));
            }
        }
    }

    public static long currentGeneration() {
        return LIFECYCLE_GENERATION.get();
    }

    public static boolean isQuiescing() {
        return ACTIVE_QUIESCE_COUNT.get() > 0;
    }

    public static boolean canStartBackgroundWork() {
        return !isQuiescing();
    }

    public static boolean isGenerationActive(long capturedGeneration) {
        return !isQuiescing()
                && capturedGeneration > 0L
                && LIFECYCLE_GENERATION.get() == capturedGeneration;
    }

    public static boolean runIfGenerationActive(long capturedGeneration, @NonNull Runnable action) {
        if (!isGenerationActive(capturedGeneration)) {
            return false;
        }
        action.run();
        return true;
    }

    /**
     * Marks lifecycle quiesce active, invalidates all previously captured generation epochs,
     * and runs every shutdown/cleanup step in deterministic order before returning a token
     * that must be closed in a finally/try-with-resources block.
     */
    public static QuiesceToken beginQuiesce(@Nullable Context context, @NonNull String reason) {
        ACTIVE_QUIESCE_COUNT.incrementAndGet();
        LIFECYCLE_GENERATION.incrementAndGet();
        if (context != null) {
            Context appCtx = context.getApplicationContext();
            QuiesceDelegate delegate = sDelegate;
            runStep(reason, "stopTrackingService", () -> delegate.stopTrackingService(appCtx));
            runStep(reason, "unregisterActivityTransitions", () -> delegate.unregisterActivityTransitions(appCtx));
            runStep(reason, "cancelAppNotifications", () -> delegate.cancelAppNotifications(appCtx));
            runStep(reason, "cancelPendingBackgroundWork", () -> delegate.cancelPendingBackgroundWork(appCtx));
            runStep(reason, "clearRuntimeCaches", () -> delegate.clearRuntimeCaches(appCtx));
        }
        return new QuiesceToken();
    }

    private static void runStep(String reason, String stepName, Runnable step) {
        try {
            step.run();
        } catch (Throwable ex) {
            AutoDriveDiagnostics.logW(
                    AutoDriveDiagnostics.TAG_TRACKING,
                    "quiesce step error (" + reason + "/" + stepName + "): " + ex.getMessage());
        }
    }

    @VisibleForTesting
    public static void setDelegateForTesting(@Nullable QuiesceDelegate delegate) {
        sDelegate = delegate != null ? delegate : new DefaultQuiesceDelegate();
    }

    @VisibleForTesting
    public static void resetForTesting() {
        sDelegate = new DefaultQuiesceDelegate();
        ACTIVE_QUIESCE_COUNT.set(0);
        LIFECYCLE_GENERATION.incrementAndGet();
    }
}
