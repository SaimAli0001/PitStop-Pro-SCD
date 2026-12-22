package com.example.pitstoppro.utils;

import android.os.Handler;
import android.os.Looper;

/** Safely dispatches callbacks to the Android main thread when Looper is available. */
public final class MainThreadHelper {
    private static volatile Handler mainHandler;

    private MainThreadHelper() {}

    /**
     * Executes {@code action} immediately if already on the main thread or when no main
     * {@link Looper} exists (such as in pure-JVM tests); otherwise posts it to the main thread.
     *
     * @param action runnable to execute; ignored if {@code null}
     */
    public static void post(Runnable action) {
        if (action == null) return;
        Looper mainLooper = Looper.getMainLooper();
        if (mainLooper == null || Looper.myLooper() == mainLooper) {
            action.run();
            return;
        }
        if (mainHandler == null || mainHandler.getLooper() != mainLooper) {
            mainHandler = new Handler(mainLooper);
        }
        mainHandler.post(action);
    }
}
