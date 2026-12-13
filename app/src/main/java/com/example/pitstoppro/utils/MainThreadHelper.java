package com.example.pitstoppro.utils;

import android.os.Handler;
import android.os.Looper;

/** Safely dispatches callbacks to the Android main thread when Looper is available. */
public final class MainThreadHelper {
    private static volatile Handler mainHandler;

    private MainThreadHelper() {}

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
