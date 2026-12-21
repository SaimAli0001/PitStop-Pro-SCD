package com.example.pitstoppro.exception;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Base runtime exception for domain, validation, and persistence failures in PitStop Pro.
 * Carries a stable machine-readable {@code errorCode} while preserving the original cause.
 */
public class PitStopException extends RuntimeException {
    private final String errorCode;

    /**
     * Creates a new exception with a machine-readable error code and message.
     *
     * @param errorCode stable error identifier (e.g., {@code "VALIDATION_ERROR"})
     * @param message human-readable failure description
     */
    public PitStopException(@NonNull String errorCode, @NonNull String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * Creates a new exception preserving an underlying cause.
     *
     * @param errorCode stable error identifier
     * @param message human-readable failure description
     * @param cause root exception cause, or {@code null}
     */
    public PitStopException(@NonNull String errorCode, @NonNull String message, @Nullable Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /** Returns the machine-readable error code identifying this failure category. */
    @NonNull
    public String getErrorCode() {
        return errorCode;
    }
}
