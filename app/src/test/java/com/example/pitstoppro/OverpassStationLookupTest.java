package com.example.pitstoppro;

import com.example.pitstoppro.control.OverpassStationParser;
import com.example.pitstoppro.control.StationCachePolicy;
import com.example.pitstoppro.service.OverpassStationLookupProvider;
import com.example.pitstoppro.service.StationLookupProvider;

import org.junit.Test;

import java.net.SocketTimeoutException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Overpass API fuel query construction, OSM node/way/relation parsing,
 * deduplication, missing tag safety, network/HTTP/JSON error resilience, cache controls,
 * and offline fallback behavior.
 */
public class OverpassStationLookupTest {

    private static final Executor DIRECT_EXECUTOR = Runnable::run;

    @Test
    public void buildFuelQuery_formatsOverpassQlForNodesWaysRelations() {
        String q = OverpassStationParser.buildFuelQuery(33.7215, 73.0561, 3000);
        assertTrue(q.contains("[out:json][timeout:25];"));
        assertTrue(q.contains("node[\"amenity\"=\"fuel\"](around:3000,33.721500,73.056100);"));
        assertTrue(q.contains("way[\"amenity\"=\"fuel\"](around:3000,33.721500,73.056100);"));
        assertTrue(q.contains("relation[\"amenity\"=\"fuel\"](around:3000,33.721500,73.056100);"));
        assertTrue(q.contains("out center tags;"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void buildFuelQuery_rejectsInvalidZeroOrNaNCoordinates() {
        OverpassStationParser.buildFuelQuery(0.0, 0.0, 3000);
    }

    @Test
    public void parseResponse_handlesNodeWayRelationMissingTagsInvalidCoordsAndDuplicates() {
        String json = "{"
                + "\"elements\": ["
                + "  {\"type\":\"node\",\"id\":101,\"lat\":33.7215,\"lon\":73.0561,\"tags\":{\"name\":\"PSO F-7\",\"brand\":\"PSO\",\"addr:street\":\"Jinnah Ave\",\"addr:city\":\"Islamabad\"}},"
                + "  {\"type\":\"node\",\"id\":101,\"lat\":33.7215,\"lon\":73.0561,\"tags\":{\"name\":\"PSO F-7 Duplicate\"}},"
                + "  {\"type\":\"way\",\"id\":202,\"center\":{\"lat\":33.7112,\"lon\":73.0638},\"tags\":{\"brand\":\"Shell\"}},"
                + "  {\"type\":\"relation\",\"id\":303,\"center\":{\"lat\":33.6883,\"lon\":73.0338},\"tags\":{\"operator\":\"Total Parco\"}},"
                + "  {\"type\":\"node\",\"id\":404,\"lat\":33.6967,\"lon\":73.0124,\"tags\":{}},"
                + "  {\"type\":\"node\",\"id\":505,\"lat\":0.0,\"lon\":0.0,\"tags\":{\"name\":\"Invalid Null Island\"}},"
                + "  {\"type\":\"way\",\"id\":606,\"tags\":{\"name\":\"Way Without Center\"}}"
                + "]"
                + "}";

        OverpassStationParser.ParseResult res = OverpassStationParser.parseResponse(json, 33.7215, 73.0561);
        assertTrue(res.validJson);
        // Only 4 valid unique stations (duplicate 101 merged, invalid 505 and centerless 606 dropped)
        assertEquals(4, res.stations.size());

        StationLookupProvider.StationInfo sNode = res.stations.get(0);
        assertEquals("osm:node:101", sNode.placeId);
        assertEquals("Jinnah Ave, Islamabad", sNode.address);

        StationLookupProvider.StationInfo sWay = res.stations.get(1);
        assertEquals("osm:way:202", sWay.placeId);
        assertEquals("Shell", sWay.name);
        assertEquals(33.7112, sWay.latitude, 0.0001);

        StationLookupProvider.StationInfo sRel = res.stations.get(2);
        assertEquals("osm:relation:303", sRel.placeId);
        assertEquals("Total Parco", sRel.name);

        StationLookupProvider.StationInfo sNameless = res.stations.get(3);
        assertEquals("osm:node:404", sNameless.placeId);
        assertEquals("Petrol Station", sNameless.name);
        assertEquals("", sNameless.brand);
    }

    @Test
    public void parseResponse_handlesEmptyAndMalformedJsonSafely() {
        OverpassStationParser.ParseResult empty = OverpassStationParser.parseResponse("{\"elements\":[]}", 33.7, 73.0);
        assertTrue(empty.validJson);
        assertTrue(empty.stations.isEmpty());

        OverpassStationParser.ParseResult malformed = OverpassStationParser.parseResponse("{not-json", 33.7, 73.0);
        assertFalse(malformed.validJson);
        assertTrue(malformed.stations.isEmpty());
    }

    @Test
    public void provider_handlesTimeoutsHttpErrorsAndMalformedJsonWithOfflineFallback() {
        AtomicInteger callCount = new AtomicInteger(0);

        // 1. Network timeout -> liveApiSucceeded remains false, fallback still works offline
        OverpassStationLookupProvider timeoutProvider = new OverpassStationLookupProvider(
                null,
                (url, body) -> {
                    callCount.incrementAndGet();
                    throw new SocketTimeoutException("Read timed out");
                },
                DIRECT_EXECUTOR);
        timeoutProvider.refreshNearbyStationsAsync(33.7215, 73.0561, 3000.0, 1_000_000L);
        assertFalse(timeoutProvider.hasLiveRefreshSucceeded());
        assertTrue(timeoutProvider.getLastLookupStatus().contains("Timeout"));
        StationLookupProvider.StationInfo fallback = timeoutProvider.findNearestStation(33.7215, 73.0561, 75.0);
        assertNotNull(fallback);
        assertEquals("Offline Fallback (Local Dataset)", timeoutProvider.getProviderName());

        // 2. Repeated immediate call at same location is throttled (no flood / backoff active)
        timeoutProvider.refreshNearbyStationsAsync(33.7215, 73.0561, 3000.0, 1_005_000L);
        assertEquals(1, callCount.get());

        // 3. HTTP 503 / 429 error -> never claims live OSM success
        OverpassStationLookupProvider httpErrProvider = new OverpassStationLookupProvider(
                null,
                (url, body) -> new OverpassStationLookupProvider.HttpResult(429, "Too Many Requests"),
                DIRECT_EXECUTOR);
        httpErrProvider.refreshNearbyStationsAsync(33.7215, 73.0561, 3000.0, 1_000_000L);
        assertFalse(httpErrProvider.hasLiveRefreshSucceeded());
        assertTrue(httpErrProvider.getLastLookupStatus().contains("429"));

        // 4. Malformed JSON -> never claims live OSM success
        OverpassStationLookupProvider badJsonProvider = new OverpassStationLookupProvider(
                null,
                (url, body) -> new OverpassStationLookupProvider.HttpResult(200, "<html>502 Bad Gateway</html>"),
                DIRECT_EXECUTOR);
        badJsonProvider.refreshNearbyStationsAsync(33.7215, 73.0561, 3000.0, 1_000_000L);
        assertFalse(badJsonProvider.hasLiveRefreshSucceeded());
        assertTrue(badJsonProvider.getLastLookupStatus().contains("Malformed"));
    }

    @Test
    public void provider_cachesLiveStationsAcrossSubsequentOfflinePeriods() {
        AtomicInteger networkCalls = new AtomicInteger(0);
        OverpassStationLookupProvider provider = new OverpassStationLookupProvider(
                null,
                (url, body) -> {
                    int c = networkCalls.incrementAndGet();
                    if (c == 1) {
                        return new OverpassStationLookupProvider.HttpResult(200,
                                "{\"elements\":[{\"type\":\"way\",\"id\":777,\"center\":{\"lat\":31.5000,\"lon\":74.3000},\"tags\":{\"name\":\"Live Attock Highway\"}}]}");
                    }
                    throw new SocketTimeoutException("Device lost internet");
                },
                DIRECT_EXECUTOR);

        // Initial live fetch populates OSM cache
        provider.refreshNearbyStationsAsync(31.5000, 74.3000, 3000.0, 10_000_000L);
        assertTrue(provider.hasLiveRefreshSucceeded());
        assertEquals(1, provider.getCachedStationCount());
        assertEquals("OpenStreetMap (Overpass API)", provider.getProviderName());

        // Simulate movement > 1km after cache expiry while offline -> second call fails,
        // but cached OSM station from initial fetch remains usable!
        long afterTtl = 10_000_000L + StationCachePolicy.CACHE_TTL_MS + 1_000L;
        provider.refreshNearbyStationsAsync(31.5150, 74.3000, 3000.0, afterTtl);
        assertFalse(provider.hasLiveRefreshSucceeded());
        StationLookupProvider.StationInfo cachedHit = provider.findNearestStation(31.5000, 74.3000, 75.0);
        assertNotNull(cachedHit);
        assertEquals("osm:way:777", cachedHit.placeId);
        assertEquals("Live Attock Highway", cachedHit.name);
        assertEquals("Offline Cache (OpenStreetMap)", provider.getProviderName());

        // Outside station proximity returns null
        assertNull(provider.findNearestStation(31.5200, 74.3000, 75.0));
    }
}
