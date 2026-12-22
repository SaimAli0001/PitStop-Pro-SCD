package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room entity mapping table {@code location_samples}, storing raw and filtered GPS fixes recorded
 * for a {@link TripEntity}. Cascades on delete of the parent trip.
 */
@Entity(
        tableName = "location_samples",
        foreignKeys = @ForeignKey(
                entity = TripEntity.class,
                parentColumns = "trip_id",
                childColumns = "trip_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index(value = {"trip_id", "recorded_at"})}
)
public class LocationSampleEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "sample_id")
    public long sampleId;

    @ColumnInfo(name = "trip_id")
    public long tripId;

    @ColumnInfo(name = "latitude")
    public double latitude;

    @ColumnInfo(name = "longitude")
    public double longitude;

    @ColumnInfo(name = "speed_kmh")
    public double speedKmh;

    @ColumnInfo(name = "accuracy_m")
    public float accuracyM;

    @ColumnInfo(name = "recorded_at")
    public long recordedAt;

    @ColumnInfo(name = "accepted")
    public boolean accepted;
}
