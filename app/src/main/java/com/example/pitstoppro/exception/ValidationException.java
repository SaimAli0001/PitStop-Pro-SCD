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

    /**
     * Creates a validation exception for an invalid field or contract precondition.
     *
     * @param fieldName offending field name, or {@code null} if cross-field
     * @param message clear user-facing validation error message
     */
    public ValidationException(@Nullable String fieldName, @NonNull String message) {
        super(ERROR_CODE, message);
        this.fieldName = fieldName;
    }

    /**
     * Creates a validation exception preserving the underlying parse or numeric cause.
     *
     * @param fieldName offending field name, or {@code null} if cross-field
     * @param message clear user-facing validation error message
     * @param cause underlying exception cause, or {@code null}
     */
    public ValidationException(@Nullable String fieldName, @NonNull String message, @Nullable Throwable cause) {
        super(ERROR_CODE, message, cause);
        this.fieldName = fieldName;
    }

    /** Returns the name of the failing field, or {@code null} if not field-specific. */
    @Nullable
    public String getFieldName() {
        return fieldName;
    }
}
