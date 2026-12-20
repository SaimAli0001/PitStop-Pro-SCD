package com.example.pitstoppro.exception;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Signals failure during backup export, staging validation, database restore, or CSV serialization.
 * Tracks the failing {@link Phase} and whether the Room database transaction had already committed
 * so callers can preserve committed media and display honest recovery guidance.
 */
public class BackupPersistenceException extends PitStopException {
    public static final String ERROR_CODE = "BACKUP_PERSISTENCE_ERROR";

    /** Lifecycle phase where the backup or CSV persistence failure occurred. */
    public enum Phase {
        EXPORT,
        STAGE_VALIDATION,
        PRE_RESTORE_SNAPSHOT,
        PRE_COMMIT,
        POST_COMMIT,
        CSV_EXPORT,
        CSV_IMPORT
    }

    private final Phase phase;
    private final boolean databaseCommitted;

    public BackupPersistenceException(@NonNull Phase phase,
                                      boolean databaseCommitted,
                                      @NonNull String message) {
        super(ERROR_CODE, message);
        this.phase = phase;
        this.databaseCommitted = databaseCommitted;
    }

    public BackupPersistenceException(@NonNull Phase phase,
                                      boolean databaseCommitted,
                                      @NonNull String message,
                                      @Nullable Throwable cause) {
        super(ERROR_CODE, message, cause);
        this.phase = phase;
        this.databaseCommitted = databaseCommitted;
    }

    @NonNull
    public Phase getPhase() {
        return phase;
    }

    public boolean isDatabaseCommitted() {
        return databaseCommitted;
    }
}
