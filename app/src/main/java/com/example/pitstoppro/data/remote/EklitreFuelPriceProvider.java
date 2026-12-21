package com.example.pitstoppro.data.remote;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import okhttp3.OkHttpClient;
import okhttp3.ResponseBody;
import retrofit2.Response;
import retrofit2.Retrofit;

/**
 * Retrieves Pakistan's latest notified petrol and diesel prices from https://eklitre.pk/v2/latest
 * with 6-hour local caching, exponential failure backoff, strict null/unsettled safety,
 * and background-thread execution.
 */
public class EklitreFuelPriceProvider implements FuelPriceProvider {
    public static final String BASE_URL = "https://eklitre.pk/";
    public static final String DATA_ATTRIBUTION_URL = "https://eklitre.pk/data/";
    public static final long CACHE_TTL_MS = 6L * 60L * 60L * 1000L; // 6 hours
    public static final long BASE_BACKOFF_MS = 30_000L;
    public static final long MAX_BACKOFF_MS = 15L * 60L * 1000L;

    private final EklitreApiService apiService;
    private final FuelPriceCache cache;
    private final LongSupplier clock;
    private final ExecutorService networkExecutor;

    private volatile int consecutiveFailures = 0;
    private volatile long nextRetryAllowedAtMs = 0L;

    /**
     * Creates a provider backed by the default Retrofit client, {@link SharedPrefsFuelPriceCache},
     * system clock, and a single-thread background executor.
     *
     * @param context Android context used to initialize local SharedPreferences caching
     */
    public EklitreFuelPriceProvider(@NonNull Context context) {
        this(createDefaultApiService(BASE_URL),
                new SharedPrefsFuelPriceCache(context),
                System::currentTimeMillis,
                Executors.newSingleThreadExecutor());
    }

    /**
     * Creates a provider with injected collaborators for deterministic testing.
     *
     * @param apiService Retrofit service for fetching raw JSON payloads
     * @param cache local snapshot cache
     * @param clock epoch-millisecond clock source
     * @param networkExecutor executor running asynchronous network calls
     */
    @VisibleForTesting
    public EklitreFuelPriceProvider(@NonNull EklitreApiService apiService,
                                    @NonNull FuelPriceCache cache,
                                    @NonNull LongSupplier clock,
                                    @NonNull ExecutorService networkExecutor) {
        this.apiService = apiService;
        this.cache = cache;
        this.clock = clock;
        this.networkExecutor = networkExecutor;
    }

    /**
     * Creates an {@link EklitreApiService} targeting {@code baseUrl} with 8 s connect and 10 s
     * read/write timeouts.
     *
     * @param baseUrl API base URL; a trailing slash is appended if missing
     * @return configured Retrofit service
     */
    public static EklitreApiService createDefaultApiService(@NonNull String baseUrl) {
        String normalized = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build();
        return new Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .build()
                .create(EklitreApiService.class);
    }

    /**
     * Asynchronously resolves the latest fuel price quote on the provider's executor and posts
     * the result to the main thread.
     *
     * @param rawFuelType vehicle fuel type or grade label
     * @param forceRefresh when {@code true}, bypasses fresh cache and failure backoff checks
     * @param callback optional callback invoked on the main thread with the resolved quote
     */
    @Override
    public void fetchLatestPriceAsync(String rawFuelType, boolean forceRefresh,
                                      ResultCallback<FuelPriceQuote> callback) {
        networkExecutor.execute(() -> {
            FuelPriceQuote quote = getLatestPriceSync(rawFuelType, forceRefresh);
            if (callback != null) {
                MainThreadHelper.post(() -> callback.onResult(quote));
            }
        });
    }

    /** Resets retry backoff counters and clears the cached fuel price snapshot. */
    @Override
    public void clearCache() {
        consecutiveFailures = 0;
        nextRetryAllowedAtMs = 0L;
        cache.clear();
    }

    /**
     * Synchronously resolves a fuel price quote from fresh cache, backoff state, or the remote
     * ek litre v2 API, falling back to stale cache when available on error or unsettled data.
     *
     * @param rawFuelType vehicle fuel type or grade label
     * @param forceRefresh when {@code true}, bypasses fresh cache and failure backoff checks
     * @return resolved {@link FuelPriceQuote}
     */
    @Override
    public synchronized FuelPriceQuote getLatestPriceSync(String rawFuelType, boolean forceRefresh) {
        long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        long nowMs = clock.getAsLong();
        FuelPriceProductType productType = FuelPriceProductType.fromFuelType(rawFuelType);
        if (!productType.isSupported()) {
            return FuelPriceQuote.unsupported(nowMs, rawFuelType);
        }

        FuelPriceSnapshot cached = cache.loadSnapshot();
        if (!forceRefresh && isFreshCacheValid(cached, productType, nowMs)) {
            return cached.toQuote(productType, true, false);
        }

        if (!forceRefresh && nowMs < nextRetryAllowedAtMs) {
            if (cached != null && cached.hasValidPriceFor(productType)) {
                return cached.toQuote(productType, true, true);
            }
            return FuelPriceQuote.unavailable(
                    productType, nowMs,
                    cached != null ? cached.effectiveDate : null,
                    false,
                    "backoff",
                    "Waiting before retrying after recent price lookup failure.");
        }

        try {
            Response<ResponseBody> response = apiService.getLatestPrices().execute();
            if (!response.isSuccessful() || response.body() == null) {
                recordFailure(nowMs);
                return fallbackOrUnavailable(cached, productType, nowMs, null, false,
                        "HTTP " + response.code() + " retrieving fuel price.");
            }
            String rawJson;
            try (ResponseBody body = response.body()) {
                rawJson = body.string();
            }
            FuelPriceSnapshot parsed = parseSnapshot(rawJson, nowMs);
            if (parsed == null) {
                recordFailure(nowMs);
                return fallbackOrUnavailable(cached, productType, nowMs, null, false,
                        "Malformed fuel price JSON response.");
            }

            consecutiveFailures = 0;
            nextRetryAllowedAtMs = 0L;

            if (parsed.hasValidPriceFor(productType)) {
                if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                    cache.saveSnapshot(parsed);
                }
                return parsed.toQuote(productType, false, false);
            }

            // Valid HTTP JSON response, but requested product is null, invalid, or marked unsettled.
            boolean unsettled = parsed.isUnsettledFor(productType);
            if (cached != null && cached.hasValidPriceFor(productType)) {
                FuelPriceQuote stale = cached.toQuote(productType, true, true);
                return new FuelPriceQuote(
                        stale.productType,
                        stale.pricePerLitrePkr,
                        stale.effectiveDate,
                        stale.sourceName,
                        stale.fetchedAtMs,
                        unsettled ? "unsettled" : stale.verificationStatus,
                        false,
                        true,
                        true,
                        unsettled ? "Latest price is unsettled; showing cached rate." : null);
            }
            return parsed.toQuote(productType, false, false);
        } catch (Exception ex) {
            recordFailure(nowMs);
            return fallbackOrUnavailable(cached, productType, nowMs, null, false,
                    ex.getMessage() != null ? ex.getMessage() : "Network error retrieving fuel price.");
        }
    }

    private boolean isFreshCacheValid(@Nullable FuelPriceSnapshot cached,
                                      FuelPriceProductType type,
                                      long nowMs) {
        if (cached == null || !cached.hasValidPriceFor(type)) {
            return false;
        }
        long ageMs = nowMs - cached.fetchedAtMs;
        return ageMs >= 0L && ageMs < CACHE_TTL_MS;
    }

    private void recordFailure(long nowMs) {
        consecutiveFailures++;
        long shift = Math.min(5, Math.max(0, consecutiveFailures - 1));
        long delayMs = Math.min(MAX_BACKOFF_MS, BASE_BACKOFF_MS << shift);
        nextRetryAllowedAtMs = nowMs + delayMs;
    }

    private FuelPriceQuote fallbackOrUnavailable(@Nullable FuelPriceSnapshot cached,
                                                 FuelPriceProductType type,
                                                 long nowMs,
                                                 @Nullable String effectiveDate,
                                                 boolean unsettled,
                                                 String errorMsg) {
        if (cached != null && cached.hasValidPriceFor(type)) {
            return cached.toQuote(type, true, true);
        }
        return FuelPriceQuote.unavailable(
                type,
                nowMs,
                effectiveDate,
                unsettled,
                unsettled ? "unsettled" : "unavailable",
                errorMsg);
    }

    /** Returns the current consecutive network/parse failure count used for backoff calculation. */
    @VisibleForTesting
    public synchronized int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    /** Returns the earliest epoch timestamp (ms) at which the next non-forced retry is allowed. */
    @VisibleForTesting
    public synchronized long getNextRetryAllowedAtMs() {
        return nextRetryAllowedAtMs;
    }

    /**
     * Parses ek litre v2 JSON (`https://eklitre.pk/v2/latest`) defensively without assuming
     * any product or field is guaranteed non-null. Returns null on malformed/non-object JSON.
     */
    @Nullable
    public static FuelPriceSnapshot parseSnapshot(@Nullable String rawJson, long nowMs) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement rootEl = JsonParser.parseString(rawJson);
            if (rootEl == null || !rootEl.isJsonObject()) {
                return null;
            }
            JsonObject root = rootEl.getAsJsonObject();
            JsonElement topUnsettled = root.get("unsettled");

            JsonObject dayObj = getAsObject(root, "day");
            if (dayObj == null) {
                // Allow direct day-shaped payload if someone passes inner object, else require valid day
                if (!root.has("products") && !root.has("effective_date")) {
                    return null;
                }
                dayObj = root;
            }

            String effectiveDate = getAsString(dayObj, "effective_date");
            String dayStatus = getAsString(dayObj, "status");
            boolean wholeDayUnsettled = isDayUnsettled(dayStatus, topUnsettled);

            JsonObject productsObj = getAsObject(dayObj, "products");
            ParsedProduct petrol = parseProduct(productsObj, "petrol", wholeDayUnsettled, topUnsettled);
            ParsedProduct diesel = parseProduct(productsObj, "diesel", wholeDayUnsettled, topUnsettled);

            return new FuelPriceSnapshot(
                    effectiveDate,
                    dayStatus,
                    nowMs,
                    petrol.price,
                    petrol.source,
                    petrol.unsettled,
                    diesel.price,
                    diesel.source,
                    diesel.unsettled);
        } catch (Exception ex) {
            return null;
        }
    }

    private static final class ParsedProduct {
        @Nullable final Double price;
        final String source;
        final boolean unsettled;

        ParsedProduct(@Nullable Double price, String source, boolean unsettled) {
            this.price = price;
            this.source = source;
            this.unsettled = unsettled;
        }
    }

    private static ParsedProduct parseProduct(@Nullable JsonObject productsObj,
                                              String key,
                                              boolean wholeDayUnsettled,
                                              @Nullable JsonElement topUnsettled) {
        boolean flagUnsettled = wholeDayUnsettled || isProductInUnsettledElement(topUnsettled, key);
        if (productsObj == null) {
            return new ParsedProduct(null, "", flagUnsettled);
        }
        JsonObject prodObj = getAsObject(productsObj, key);
        if (prodObj == null) {
            return new ParsedProduct(null, "", flagUnsettled);
        }

        String status = getAsString(prodObj, "status");
        Boolean unsettledProp = getAsBoolean(prodObj, "unsettled");
        if ("unsettled".equalsIgnoreCase(status) || Boolean.TRUE.equals(unsettledProp)) {
            flagUnsettled = true;
        }

        String source = getAsString(prodObj, "source");
        Double price = getAsPositiveDouble(prodObj, "pump_price");
        if (flagUnsettled || price == null) {
            return new ParsedProduct(null, source != null ? source : "", flagUnsettled);
        }
        return new ParsedProduct(price, source != null ? source : "", false);
    }

    private static boolean isDayUnsettled(@Nullable String dayStatus, @Nullable JsonElement topUnsettled) {
        if ("unsettled".equalsIgnoreCase(dayStatus)) {
            return true;
        }
        return topUnsettled != null && topUnsettled.isJsonPrimitive()
                && topUnsettled.getAsJsonPrimitive().isBoolean()
                && topUnsettled.getAsBoolean();
    }

    private static boolean isProductInUnsettledElement(@Nullable JsonElement unsettledEl, String productKey) {
        if (unsettledEl == null || unsettledEl.isJsonNull()) {
            return false;
        }
        if (unsettledEl.isJsonArray()) {
            JsonArray arr = unsettledEl.getAsJsonArray();
            for (JsonElement el : arr) {
                if (el != null && el.isJsonPrimitive()) {
                    String s = el.getAsString();
                    if (productKey.equalsIgnoreCase(s)) {
                        return true;
                    }
                }
            }
        } else if (unsettledEl.isJsonObject()) {
            JsonObject obj = unsettledEl.getAsJsonObject();
            if (obj.has(productKey)) {
                JsonElement v = obj.get(productKey);
                if (v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean()) {
                    return v.getAsBoolean();
                }
                return v != null && !v.isJsonNull();
            }
        }
        return false;
    }

    @Nullable
    private static JsonObject getAsObject(@Nullable JsonObject parent, String key) {
        if (parent == null || !parent.has(key)) return null;
        JsonElement el = parent.get(key);
        return (el != null && el.isJsonObject()) ? el.getAsJsonObject() : null;
    }

    @Nullable
    private static String getAsString(@Nullable JsonObject parent, String key) {
        if (parent == null || !parent.has(key)) return null;
        JsonElement el = parent.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return null;
        try {
            return el.getAsString();
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    private static Boolean getAsBoolean(@Nullable JsonObject parent, String key) {
        if (parent == null || !parent.has(key)) return null;
        JsonElement el = parent.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return null;
        if (el.getAsJsonPrimitive().isBoolean()) {
            return el.getAsBoolean();
        }
        return null;
    }

    @Nullable
    private static Double getAsPositiveDouble(@Nullable JsonObject parent, String key) {
        if (parent == null || !parent.has(key)) return null;
        JsonElement el = parent.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return null;
        if (!el.getAsJsonPrimitive().isNumber()) {
            // Also try parsing strict numeric string if formatted as text
            try {
                String str = el.getAsString().trim().toLowerCase(Locale.US);
                if (str.isEmpty() || "unsettled".equals(str) || "null".equals(str)) return null;
                double v = Double.parseDouble(str);
                return (Double.isFinite(v) && v > 0.0) ? v : null;
            } catch (Exception ignored) {
                return null;
            }
        }
        try {
            double v = el.getAsDouble();
            return (Double.isFinite(v) && v > 0.0) ? v : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
