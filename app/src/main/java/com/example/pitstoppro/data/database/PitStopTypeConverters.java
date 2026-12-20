package com.example.pitstoppro.data.database;

import androidx.room.TypeConverter;

import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.TripStatus;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Room TypeConverters preserving BigDecimal precision, timestamps, enums, and JSON string lists. */
public final class PitStopTypeConverters {
    private static final Gson GSON = new Gson();
    private static final Type STRING_LIST_TYPE = new TypeToken<List<String>>() {}.getType();

    private PitStopTypeConverters() {}

    @TypeConverter
    public static Long fromLocalDateTime(LocalDateTime dateTime) {
        if (dateTime == null) return null;
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    @TypeConverter
    public static LocalDateTime toLocalDateTime(Long epochMillis) {
        if (epochMillis == null) return null;
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }

    @TypeConverter
    public static String fromBigDecimal(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    @TypeConverter
    public static BigDecimal toBigDecimal(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        return new BigDecimal(raw.trim());
    }

    @TypeConverter
    public static String fromTripStatus(TripStatus status) {
        return status == null ? null : status.name();
    }

    @TypeConverter
    public static TripStatus toTripStatus(String raw) {
        if (raw == null || raw.trim().isEmpty()) return TripStatus.COMPLETED;
        try {
            return TripStatus.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return TripStatus.COMPLETED;
        }
    }

    @TypeConverter
    public static String fromMaintenanceStatus(MaintenanceStatus status) {
        return status == null ? null : status.name();
    }

    @TypeConverter
    public static MaintenanceStatus toMaintenanceStatus(String raw) {
        if (raw == null || raw.trim().isEmpty()) return MaintenanceStatus.NOT_CONFIGURED;
        try {
            return MaintenanceStatus.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return MaintenanceStatus.NOT_CONFIGURED;
        }
    }

    @TypeConverter
    public static String fromStringList(List<String> list) {
        return list == null ? "[]" : GSON.toJson(list);
    }

    @TypeConverter
    public static List<String> toStringList(String json) {
        if (json == null || json.trim().isEmpty()) return new ArrayList<>();
        try {
            List<String> parsed = GSON.fromJson(json, STRING_LIST_TYPE);
            return parsed != null ? parsed : new ArrayList<>();
        } catch (Exception ex) {
            return new ArrayList<>();
        }
    }
}
