package com.example.pitstoppro.exception;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Signals violation of an input or domain-contract precondition (for example, invalid fuel entry,
 * negative odometer reading, invalid adjustment timeline, or malformed CSV row).
 */
public class ValidationException extends PitStopException {
    public static final String ERROR_CODE = "VALIDATION_ERROR";

    @Nullable
    private final String fieldName;

    public ValidationException(@Nullable String fieldName, @NonNull String message) {
        super(ERROR_CODE, message);
        this.fieldName = fieldName;
    }

    public ValidationException(@Nullable String fieldName, @NonNull String message, @Nullable Throwable cause) {
        super(ERROR_CODE, message, cause);
        this.fieldName = fieldName;
    }

    @Nullable
    public String getFieldName() {
        return fieldName;
    }
}
