package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;

import java.util.List;

@Dao
public interface DiagnosticSessionDao {
    @Query("SELECT * FROM diagnostic_sessions WHERE vehicle_id = :vehicleId ORDER BY created_at ASC, session_id ASC")
    List<DiagnosticSessionEntity> getSessionsForVehicleSync(long vehicleId);

    @Query("SELECT * FROM diagnostic_sessions ORDER BY session_id ASC")
    List<DiagnosticSessionEntity> getAllSessionsSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertSession(DiagnosticSessionEntity session);

    @Update
    void updateSession(DiagnosticSessionEntity session);

    @Query("DELETE FROM diagnostic_sessions WHERE vehicle_id = :vehicleId")
    void deleteForVehicle(long vehicleId);

    @Query("DELETE FROM diagnostic_sessions")
    void deleteAllSessions();
}
