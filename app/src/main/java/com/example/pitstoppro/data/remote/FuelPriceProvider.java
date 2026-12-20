package com.example.pitstoppro.data.remote;

import com.example.pitstoppro.data.repository.ResultCallback;

/**
 * Provider abstraction for asynchronous and synchronous fuel price retrieval.
 */
public interface FuelPriceProvider {
    void fetchLatestPriceAsync(String rawFuelType, boolean forceRefresh, ResultCallback<FuelPriceQuote> callback);

    FuelPriceQuote getLatestPriceSync(String rawFuelType, boolean forceRefresh);

    default String getAttributionUrl() {
        return EklitreFuelPriceProvider.DATA_ATTRIBUTION_URL;
    }

    default void clearCache() {}
}
