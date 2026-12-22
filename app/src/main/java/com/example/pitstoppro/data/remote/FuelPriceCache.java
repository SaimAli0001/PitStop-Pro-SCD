package com.example.pitstoppro.data.remote;

import androidx.annotation.Nullable;

/** Local persistence contract for the latest Pakistan fuel price snapshot. */
public interface FuelPriceCache {
    /** Loads the cached {@link FuelPriceSnapshot}, or {@code null} if none is stored or valid. */
    @Nullable
    FuelPriceSnapshot loadSnapshot();

    /**
     * Persists the provided fuel price snapshot locally.
     *
     * @param snapshot snapshot to store
     */
    void saveSnapshot(FuelPriceSnapshot snapshot);

    /** Removes any cached fuel price snapshot from local storage. */
    void clear();
}
