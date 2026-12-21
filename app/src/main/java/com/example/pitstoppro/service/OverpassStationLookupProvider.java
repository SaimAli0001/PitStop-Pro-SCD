package com.example.pitstoppro.service;

import android.content.Context;

import androidx.annotation.Nullable;

import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.control.OverpassStationParser;
import com.example.pitstoppro.control.StationCachePolicy;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.repository.RepositoryProvider;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Free OpenStreetMap petrol station provider using the public Overpass API (`amenity=fuel` nodes,
 * ways, and relations) cached locally in Room PetrolStationDao with offline LocalStationDatasetProvider fallback.
 * Never floods public Overpass servers or claims live OSM success when network requests fail.
 */
public class OverpassStationLookupProvider implements StationLookupProvider {
    /** Raw HTTP status and body returned by an {@link HttpExecutor} call to Overpass. */
    public static final class HttpResult {
        public final int statusCode;
        public final String body;

        public HttpResult(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body != null ? body : "";
        }
    }

    /** Strategy interface for issuing HTTP POST requests to the Overpass API (swappable in tests). */
    public interface HttpExecutor {
        HttpResult post(String endpointUrl, String queryBody) throws IOException;
    }

    private final Context appContext;
    private final HttpExecutor httpExecutor;
    private final Executor networkExecutor;
    private final StationCachePolicy cachePolicy = new StationCachePolicy();
    private final LocalStationDatasetProvider devFallbackProvider = new LocalStationDatasetProvider();
    private final CopyOnWriteArrayList<StationInfo> cachedOsmStations = new CopyOnWriteArrayList<>();
    private final AtomicBoolean queryInFlight = new AtomicBoolean(false);

    private volatile boolean liveApiSucceeded = false;
    private volatile String lastLookupStatus = "OpenStreetMap Overpass ready (awaiting location refresh)";
    private volatile String activeSourceLabel = "Offline Cache (OpenStreetMap)";

    public OverpassStationLookupProvider(Context context) {
        this(context, createDefaultHttpExecutor(), Executors.newSingleThreadExecutor());
        hydrateOsmCacheFromRoom();
    }

    public OverpassStationLookupProvider(@Nullable Context context,
                                         HttpExecutor httpExecutor,
                                         Executor networkExecutor) {
        this.appContext = context != null ? context.getApplicationContext() : null;
        this.httpExecutor = httpExecutor;
        this.networkExecutor = networkExecutor;
    }

    private static HttpExecutor createDefaultHttpExecutor() {
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build();
        MediaType plain = MediaType.parse("text/plain; charset=utf-8");
        return (endpointUrl, queryBody) -> {
            RequestBody body = RequestBody.create(queryBody, plain);
            Request req = new Request.Builder()
                    .url(endpointUrl)
                    .header("User-Agent", "PitStopPro-Android/1.0")
                    .post(body)
                    .build();
            try (Response resp = client.newCall(req).execute()) {
                String respBody = resp.body() != null ? resp.body().string() : "";
                return new HttpResult(resp.code(), respBody);
            }
        };
    }

    public void clearInMemoryCache() {
        cachedOsmStations.clear();
        liveApiSucceeded = false;
        lastLookupStatus = "OpenStreetMap Overpass ready (awaiting location refresh)";
        activeSourceLabel = "Offline Cache (OpenStreetMap)";
    }

    private void hydrateOsmCacheFromRoom() {
        if (appContext == null || !RepositoryProvider.isInitialized()) return;
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
            List<PetrolStationEntity> rows = RepositoryProvider.get().getDatabase()
                    .petrolStationDao().getAllStationsSync();
            for (PetrolStationEntity e : rows) {
                if (e.placeId != null && e.placeId.startsWith("osm:")) {
                    cachedOsmStations.add(new StationInfo(
                            e.placeId, e.name, "", e.latitude, e.longitude, "", 0.0, e.address));
                }
            }
            if (!cachedOsmStations.isEmpty() && !liveApiSucceeded) {
                lastLookupStatus = "Loaded " + cachedOsmStations.size() + " cached OpenStreetMap stations";
            }
        });
    }

    @Override
    public String getProviderName() {
        if (liveApiSucceeded) {
            return "OpenStreetMap (Overpass API)";
        }
        return !cachedOsmStations.isEmpty() ? activeSourceLabel : "Offline Fallback (Local Dataset)";
    }

    @Override
    public boolean isLiveApiConfigured() {
        return true;
    }

    public boolean hasLiveRefreshSucceeded() {
        return liveApiSucceeded;
    }

    @Override
    public String getLastLookupStatus() {
        return lastLookupStatus;
    }

    @Override
    public int getCachedStationCount() {
        return cachedOsmStations.size();
    }

    @Nullable
    @Override
    public StationInfo findNearestStation(double latitude, double longitude, double radiusMeters) {
        StationInfo best = findNearestInList(cachedOsmStations, latitude, longitude, radiusMeters);
        if (best != null) {
            activeSourceLabel = liveApiSucceeded
                    ? "OpenStreetMap (Overpass API)"
                    : "Offline Cache (OpenStreetMap)";
            return best;
        }
        if (!liveApiSucceeded) {
            StationInfo fallback = devFallbackProvider.findNearestStation(latitude, longitude, radiusMeters);
            if (fallback != null) {
                activeSourceLabel = "Offline Fallback (Local Dataset)";
                return fallback;
            }
        }
        return null;
    }

    @Nullable
    private static StationInfo findNearestInList(List<StationInfo> list,
                                                 double lat, double lng, double radiusMeters) {
        StationInfo best = null;
        double bestDist = Double.MAX_VALUE;
        for (StationInfo s : list) {
            double distMeters = LocationSampleFilter.haversineKm(lat, lng, s.latitude, s.longitude) * 1000.0;
            if (distMeters <= radiusMeters && distMeters < bestDist) {
                bestDist = distMeters;
                best = new StationInfo(
                        s.placeId, s.name, s.brand, s.latitude, s.longitude, s.city, distMeters, s.address);
            }
        }
        return best;
    }

    @Override
    public void refreshNearbyStationsAsync(double latitude, double longitude,
                                           double radiusMeters, long nowMillis) {
        if (!AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) {
            return;
        }
        if (!cachePolicy.shouldRefresh(latitude, longitude, nowMillis, !cachedOsmStations.isEmpty())) {
            return;
        }
        if (!queryInFlight.compareAndSet(false, true)) {
            return;
        }
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        final String query;
        try {
            int r = radiusMeters > 0 ? (int) Math.round(radiusMeters) : OverpassStationParser.DEFAULT_RADIUS_METERS;
            query = OverpassStationParser.buildFuelQuery(latitude, longitude, r);
        } catch (IllegalArgumentException ex) {
            queryInFlight.set(false);
            return;
        }
        cachePolicy.markAttempt(nowMillis);

        networkExecutor.execute(() -> {
            try {
                HttpResult http = httpExecutor.post(OverpassStationParser.OVERPASS_ENDPOINT, query);
                long doneAt = nowMillis;
                if (http.statusCode < 200 || http.statusCode >= 300) {
                    handleFailure("Overpass HTTP " + http.statusCode, doneAt);
                    return;
                }
                OverpassStationParser.ParseResult parsed =
                        OverpassStationParser.parseResponse(http.body, latitude, longitude);
                if (!parsed.validJson) {
                    handleFailure("Malformed Overpass JSON: " + parsed.errorMessage, doneAt);
                    return;
                }

                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                    return;
                }
                mergeIntoCache(parsed.stations);
                cachePolicy.markSuccess(latitude, longitude, doneAt);
                liveApiSucceeded = true;
                activeSourceLabel = "OpenStreetMap (Overpass API)";
                lastLookupStatus = "Overpass live success (" + parsed.stations.size() + " stations)";
                AutoDriveDiagnostics.recordStationLookup(
                        getProviderName(), true, parsed.stations.size(), "", doneAt);
                persistStationsToRoom(parsed.stations, capturedGen);
            } catch (IOException ex) {
                String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                handleFailure("Network/Timeout: " + msg, nowMillis);
            } catch (Throwable ex) {
                handleFailure("Overpass failure: " + ex.getMessage(), nowMillis);
            } finally {
                queryInFlight.set(false);
            }
        });
    }

    private void handleFailure(String reason, long timestampMs) {
        liveApiSucceeded = false;
        cachePolicy.markFailure(timestampMs);
        lastLookupStatus = (!cachedOsmStations.isEmpty() ? "Using cached OSM stations • " : "Offline fallback active • ") + reason;
        AutoDriveDiagnostics.recordStationLookup(
                getProviderName(), false, cachedOsmStations.size(), reason, timestampMs);
    }

    private void mergeIntoCache(List<StationInfo> fresh) {
        if (fresh == null || fresh.isEmpty()) return;
        for (StationInfo incoming : fresh) {
            boolean updated = false;
            for (int i = 0; i < cachedOsmStations.size(); i++) {
                if (incoming.placeId.equals(cachedOsmStations.get(i).placeId)) {
                    cachedOsmStations.set(i, incoming);
                    updated = true;
                    break;
                }
            }
            if (!updated) {
                cachedOsmStations.add(incoming);
            }
        }
    }

    private void persistStationsToRoom(List<StationInfo> list, long capturedGen) {
        if (appContext == null || list == null || list.isEmpty() || !RepositoryProvider.isInitialized()) {
            return;
        }
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            for (StationInfo s : list) {
                PetrolStationEntity entity = new PetrolStationEntity();
                entity.placeId = s.placeId;
                entity.name = s.name;
                entity.latitude = s.latitude;
                entity.longitude = s.longitude;
                entity.address = s.address;
                RepositoryProvider.get().getDatabase().petrolStationDao().upsertStation(entity);
            }
        });
    }
}
