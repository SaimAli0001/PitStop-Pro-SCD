package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.List;

/**
 * Room entity mapping table {@code diagnostic_sessions}, storing AI vehicle-care questions,
 * sanitized vehicle context snapshots, structured guidance, and provider status.
 * Cascades on delete of the owning {@link VehicleEntity}.
 */
@Entity(
        tableName = "diagnostic_sessions",
        foreignKeys = @ForeignKey(
                entity = VehicleEntity.class,
                parentColumns = "vehicle_id",
                childColumns = "vehicle_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index(value = {"vehicle_id", "created_at"})}
)
public class DiagnosticSessionEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "session_id")
    public long sessionId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "question")
    public String question;

    @ColumnInfo(name = "vehicle_context_snapshot")
    public String vehicleContextSnapshot;

    @ColumnInfo(name = "response")
    public String response;

    @ColumnInfo(name = "urgency_label")
    public String urgencyLabel;

    @ColumnInfo(name = "possible_causes_json")
    public List<String> possibleCauses;

    @ColumnInfo(name = "basic_inspection")
    public String basicInspection;

    @ColumnInfo(name = "safety_warning")
    public String safetyWarning;

    @ColumnInfo(name = "provider_name")
    public String providerName;

    @ColumnInfo(name = "status")
    public String status;

    @ColumnInfo(name = "created_at")
    public long createdAt;
}
