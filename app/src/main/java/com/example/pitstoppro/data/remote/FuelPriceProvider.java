package com.example.pitstoppro.data.remote;

import com.example.pitstoppro.data.repository.ResultCallback;

/**
 * Provider abstraction for asynchronous and synchronous fuel price retrieval.
 */
public interface FuelPriceProvider {
    /**
     * Asynchronously retrieves the latest fuel price quote for {@code rawFuelType}.
     *
     * @param rawFuelType vehicle fuel type or grade label
     * @param forceRefresh when {@code true}, bypasses fresh local cache when supported by the provider
     * @param callback optional callback invoked with the resolved {@link FuelPriceQuote}
     */
    void fetchLatestPriceAsync(String rawFuelType, boolean forceRefresh, ResultCallback<FuelPriceQuote> callback);

    /**
     * Synchronously retrieves the latest fuel price quote for {@code rawFuelType}.
     *
     * @param rawFuelType vehicle fuel type or grade label
     * @param forceRefresh when {@code true}, bypasses fresh local cache when supported by the provider
     * @return resolved {@link FuelPriceQuote}
     */
    FuelPriceQuote getLatestPriceSync(String rawFuelType, boolean forceRefresh);

    /** Returns the source attribution URL displayed alongside fetched fuel prices. */
    default String getAttributionUrl() {
        return EklitreFuelPriceProvider.DATA_ATTRIBUTION_URL;
    }

    /** Clears any cached fuel price data; no-op by default. */
    default void clearCache() {}
}
