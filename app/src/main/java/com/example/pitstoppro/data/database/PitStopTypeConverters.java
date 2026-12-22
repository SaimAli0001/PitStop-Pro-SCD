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

    /** Converts a {@link LocalDateTime} to epoch milliseconds using the system default time zone. */
    @TypeConverter
    public static Long fromLocalDateTime(LocalDateTime dateTime) {
        if (dateTime == null) return null;
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** Converts epoch milliseconds to a {@link LocalDateTime} using the system default time zone. */
    @TypeConverter
    public static LocalDateTime toLocalDateTime(Long epochMillis) {
        if (epochMillis == null) return null;
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }

    /** Converts a {@link BigDecimal} to its plain decimal string, or {@code null} if unset. */
    @TypeConverter
    public static String fromBigDecimal(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    /** Parses a trimmed decimal string into a {@link BigDecimal}, or {@code null} if blank. */
    @TypeConverter
    public static BigDecimal toBigDecimal(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        return new BigDecimal(raw.trim());
    }

    /** Serializes a {@link TripStatus} enum to its constant name, or {@code null} if unset. */
    @TypeConverter
    public static String fromTripStatus(TripStatus status) {
        return status == null ? null : status.name();
    }

    /** Parses a {@link TripStatus} name, falling back to {@link TripStatus#COMPLETED} if blank or invalid. */
    @TypeConverter
    public static TripStatus toTripStatus(String raw) {
        if (raw == null || raw.trim().isEmpty()) return TripStatus.COMPLETED;
        try {
            return TripStatus.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return TripStatus.COMPLETED;
        }
    }

    /** Serializes a {@link MaintenanceStatus} enum to its constant name, or {@code null} if unset. */
    @TypeConverter
    public static String fromMaintenanceStatus(MaintenanceStatus status) {
        return status == null ? null : status.name();
    }

    /** Parses a {@link MaintenanceStatus} name, falling back to {@link MaintenanceStatus#NOT_CONFIGURED} if blank or invalid. */
    @TypeConverter
    public static MaintenanceStatus toMaintenanceStatus(String raw) {
        if (raw == null || raw.trim().isEmpty()) return MaintenanceStatus.NOT_CONFIGURED;
        try {
            return MaintenanceStatus.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return MaintenanceStatus.NOT_CONFIGURED;
        }
    }

    /** Serializes a list of strings to a JSON array, returning {@code "[]"} when {@code list} is {@code null}. */
    @TypeConverter
    public static String fromStringList(List<String> list) {
        return list == null ? "[]" : GSON.toJson(list);
    }

    /** Deserializes a JSON string array into a list, returning an empty list on blank or invalid input. */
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
