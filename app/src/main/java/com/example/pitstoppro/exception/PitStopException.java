package com.example.pitstoppro.exception;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Base runtime exception for domain, validation, and persistence failures in PitStop Pro.
 * Carries a stable machine-readable {@code errorCode} while preserving the original cause.
 */
public class PitStopException extends RuntimeException {
    private final String errorCode;

    public PitStopException(@NonNull String errorCode, @NonNull String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public PitStopException(@NonNull String errorCode, @NonNull String message, @Nullable Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    @NonNull
    public String getErrorCode() {
        return errorCode;
    }
}
