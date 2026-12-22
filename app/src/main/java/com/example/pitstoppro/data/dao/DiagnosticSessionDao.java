package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;

import java.util.List;

/**
 * Room DAO managing persisted AI vehicle-care diagnostic sessions in {@code diagnostic_sessions}.
 * All synchronous query methods must be invoked off the Android main thread (e.g., via {@code DB_EXECUTOR}).
 */
@Dao
public interface DiagnosticSessionDao {
    /** Returns all diagnostic sessions for a vehicle ordered chronologically. */
    @Query("SELECT * FROM diagnostic_sessions WHERE vehicle_id = :vehicleId ORDER BY created_at ASC, session_id ASC")
    List<DiagnosticSessionEntity> getSessionsForVehicleSync(long vehicleId);

    /** Returns every diagnostic session across all vehicles for backup export. */
    @Query("SELECT * FROM diagnostic_sessions ORDER BY session_id ASC")
    List<DiagnosticSessionEntity> getAllSessionsSync();

    /**
     * Inserts or replaces a diagnostic session row.
     *
     * @param session entity to persist
     * @return generated or replaced {@code session_id}
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertSession(DiagnosticSessionEntity session);

    /** Updates an existing diagnostic session row in place. */
    @Update
    void updateSession(DiagnosticSessionEntity session);

    /** Deletes all diagnostic sessions belonging to {@code vehicleId}. */
    @Query("DELETE FROM diagnostic_sessions WHERE vehicle_id = :vehicleId")
    void deleteForVehicle(long vehicleId);

    /** Deletes all rows from {@code diagnostic_sessions}. */
    @Query("DELETE FROM diagnostic_sessions")
    void deleteAllSessions();
}
