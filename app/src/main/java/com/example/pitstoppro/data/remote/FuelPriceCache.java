package com.example.pitstoppro.data.remote;

import androidx.annotation.Nullable;

/** Local persistence contract for the latest Pakistan fuel price snapshot. */
public interface FuelPriceCache {
    @Nullable
    FuelPriceSnapshot loadSnapshot();

    void saveSnapshot(FuelPriceSnapshot snapshot);

    void clear();
}
