package com.example.pitstoppro.service;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * Periodic WorkManager job evaluating vehicle odometer &amp; calendar maintenance intervals
 * and posting local notifications for newly due/overdue reminders.
 */
public class MaintenanceAlertWorker extends Worker {
    public static final String WORK_NAME = "pitstop_maintenance_alert_check";

    public MaintenanceAlertWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        if (!AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) {
            return Result.success();
        }
        long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            NotificationHelper.evaluateAndNotifyMaintenance(getApplicationContext());
        }
        return Result.success();
    }
}
