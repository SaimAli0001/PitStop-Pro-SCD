package com.example.pitstoppro.utils;

import android.util.Log;

import androidx.annotation.Nullable;

/**
 * Android-compatible structured logging utility supporting DEBUG, INFO, WARN, and ERROR levels.
 * Safely degrades to a no-op when executed in pure-JVM unit tests where {@code android.util.Log}
 * is not mocked.
 *
 * <p><strong>Security rule:</strong> Never pass API keys, bearer tokens, passwords, authentication
 * headers, receipt image contents, or precise latitude/longitude coordinates to this logger.</p>
 */
public final class PitStopLogger {
    private static volatile boolean sAndroidLogAvailable = true;

    private PitStopLogger() {}

    /**
     * Logs a {@link Log#DEBUG} message, or no-ops if Android logging is unavailable in tests.
     *
     * @param tag log tag (defaults to {@code "PitStopPro"} if null or empty)
     * @param message message text (must not contain secrets or precise coordinates)
     */
    public static void debug(String tag, String message) {
        log(Log.DEBUG, tag, message, null);
    }

    /**
     * Logs an {@link Log#INFO} message, or no-ops if Android logging is unavailable in tests.
     *
     * @param tag log tag (defaults to {@code "PitStopPro"} if null or empty)
     * @param message message text (must not contain secrets or precise coordinates)
     */
    public static void info(String tag, String message) {
        log(Log.INFO, tag, message, null);
    }

    /**
     * Logs a {@link Log#WARN} message without a throwable, or no-ops if Android logging is unavailable.
     *
     * @param tag log tag (defaults to {@code "PitStopPro"} if null or empty)
     * @param message message text (must not contain secrets or precise coordinates)
     */
    public static void warn(String tag, String message) {
        log(Log.WARN, tag, message, null);
    }

    /**
     * Logs a {@link Log#WARN} message with an optional throwable, or no-ops if Android logging is unavailable.
     *
     * @param tag log tag (defaults to {@code "PitStopPro"} if null or empty)
     * @param message message text (must not contain secrets or precise coordinates)
     * @param error optional throwable to log alongside the message
     */
    public static void warn(String tag, String message, @Nullable Throwable error) {
        log(Log.WARN, tag, message, error);
    }

    /**
     * Logs an {@link Log#ERROR} message without a throwable, or no-ops if Android logging is unavailable.
     *
     * @param tag log tag (defaults to {@code "PitStopPro"} if null or empty)
     * @param message message text (must not contain secrets or precise coordinates)
     */
    public static void error(String tag, String message) {
        log(Log.ERROR, tag, message, null);
    }

    /**
     * Logs an {@link Log#ERROR} message with an optional throwable, or no-ops if Android logging is unavailable.
     *
     * @param tag log tag (defaults to {@code "PitStopPro"} if null or empty)
     * @param message message text (must not contain secrets or precise coordinates)
     * @param error optional throwable to log alongside the message
     */
    public static void error(String tag, String message, @Nullable Throwable error) {
        log(Log.ERROR, tag, message, error);
    }

    private static void log(int priority, String tag, String message, @Nullable Throwable error) {
        if (!sAndroidLogAvailable) {
            return;
        }
        String safeTag = (tag == null || tag.isEmpty()) ? "PitStopPro" : tag;
        String safeMsg = message == null ? "" : message;
        try {
            if (priority == Log.DEBUG) {
                Log.d(safeTag, safeMsg);
            } else if (priority == Log.INFO) {
                Log.i(safeTag, safeMsg);
            } else if (priority == Log.WARN) {
                if (error != null) {
                    Log.w(safeTag, safeMsg, error);
                } else {
                    Log.w(safeTag, safeMsg);
                }
            } else {
                if (error != null) {
                    Log.e(safeTag, safeMsg, error);
                } else {
                    Log.e(safeTag, safeMsg);
                }
            }
        } catch (RuntimeException | LinkageError ex) {
            // Pure-JVM unit tests run against stubbed android.util.Log; disable Android log dispatch
            // for this test process so subsequent calls stay fast and never recurse.
            sAndroidLogAvailable = false;
        }
    }
}
