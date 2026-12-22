package com.example.pitstoppro;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.service.ActivityTransitionManager;
import com.example.pitstoppro.service.MaintenanceAlertWorker;
import com.example.pitstoppro.service.NotificationHelper;

import org.maplibre.android.MapLibre;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Application entry point initializing Room database, notification channels, periodic maintenance
 * alert checks, Activity Recognition transitions, and foreground-visibility tracking.
 */
public class PitStopApplication extends Application {
    private static final AtomicInteger STARTED_ACTIVITY_COUNT = new AtomicInteger(0);

    /**
     * Returns whether at least one activity in the application is currently started.
     *
     * @return {@code true} if the started-activity count is greater than zero
     */
    public static boolean isAppInForeground() {
        return STARTED_ACTIVITY_COUNT.get() > 0;
    }

    /**
     * Initializes MapLibre, repositories, notification channels, foreground-visibility tracking,
     * automatic Activity Recognition registration (when enabled), and daily maintenance alert work.
     */
    @Override
    public void onCreate() {
        super.onCreate();
        MapLibre.getInstance(this);
        RepositoryProvider.init(this);
        NotificationHelper.ensureChannels(this);

        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {}

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                STARTED_ACTIVITY_COUNT.incrementAndGet();
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {}

            @Override
            public void onActivityPaused(@NonNull Activity activity) {}

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                STARTED_ACTIVITY_COUNT.updateAndGet(cur -> Math.max(0, cur - 1));
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {}

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {}
        });

        if (RepositoryProvider.get().getSettings().isAutoTripTracking()) {
            ActivityTransitionManager.registerIfPermitted(this);
        }

        PeriodicWorkRequest alertWork = new PeriodicWorkRequest.Builder(
                MaintenanceAlertWorker.class,
                24,
                TimeUnit.HOURS
        ).build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                MaintenanceAlertWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                alertWork
        );
    }
}
