package com.example.pitstoppro.data.remote;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

/**
 * SharedPreferences-backed cache storing only the latest valid Pakistan fuel price snapshot.
 */
public class SharedPrefsFuelPriceCache implements FuelPriceCache {
    private static final String PREFS_NAME = "pitstop_fuel_price_cache";
    private static final String KEY_LATEST_SNAPSHOT = "latest_snapshot_json";

    private final SharedPreferences prefs;

    /**
     * Creates a cache backed by private {@link SharedPreferences} named {@code pitstop_fuel_price_cache}.
     *
     * @param context Android context used to open application-scoped preferences
     */
    public SharedPrefsFuelPriceCache(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Loads and parses the stored {@link FuelPriceSnapshot} JSON, or {@code null} if absent or invalid. */
    @Nullable
    @Override
    public FuelPriceSnapshot loadSnapshot() {
        String raw = prefs.getString(KEY_LATEST_SNAPSHOT, null);
        return FuelPriceSnapshot.fromJson(raw);
    }

    /**
     * Serializes and asynchronously saves {@code snapshot} to preferences; ignores {@code null}.
     *
     * @param snapshot fuel price snapshot to persist
     */
    @Override
    public void saveSnapshot(FuelPriceSnapshot snapshot) {
        if (snapshot == null) return;
        prefs.edit().putString(KEY_LATEST_SNAPSHOT, snapshot.toJson()).apply();
    }

    /** Removes the stored fuel price snapshot entry from preferences. */
    @Override
    public void clear() {
        prefs.edit().remove(KEY_LATEST_SNAPSHOT).apply();
    }
}
