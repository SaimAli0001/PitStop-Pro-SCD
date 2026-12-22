package com.example.pitstoppro.control;

import com.example.pitstoppro.service.StationLookupProvider;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java Overpass QL query builder and JSON response parser for OpenStreetMap
 * `amenity=fuel` nodes, ways, and relations. Deduplicates elements by stable OSM ID
 * and validates coordinates safely.
 */
public final class OverpassStationParser {
    public static final String OVERPASS_ENDPOINT = "https://overpass-api.de/api/interpreter";
    public static final int DEFAULT_RADIUS_METERS = 3000;

    /** Immutable result of parsing an Overpass API JSON response payload. */
    public static final class ParseResult {
        public final boolean validJson;
        public final List<StationLookupProvider.StationInfo> stations;
        public final String errorMessage;

        private ParseResult(boolean validJson,
                            List<StationLookupProvider.StationInfo> stations,
                            String errorMessage) {
            this.validJson = validJson;
            this.stations = Collections.unmodifiableList(stations);
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        /**
         * Creates a successful parse result containing deduplicated fuel stations.
         *
         * @param stations parsed {@link StationLookupProvider.StationInfo} entries
         * @return successful {@link ParseResult}
         */
        public static ParseResult ok(List<StationLookupProvider.StationInfo> stations) {
            return new ParseResult(true, stations, "");
        }

        /**
         * Creates a failed parse result carrying an error message.
         *
         * @param errorMessage reason parsing failed
         * @return failed {@link ParseResult}
         */
        public static ParseResult failure(String errorMessage) {
            return new ParseResult(false, Collections.emptyList(), errorMessage);
        }
    }

    private OverpassStationParser() {}

    /**
     * Builds an Overpass QL query for {@code amenity=fuel} nodes, ways, and relations around a coordinate.
     * Non-positive radii default to {@link #DEFAULT_RADIUS_METERS}; radii above 25,000 m are clamped.
     *
     * @param latitude     center latitude in decimal degrees
     * @param longitude    center longitude in decimal degrees
     * @param radiusMeters search radius in meters
     * @return Overpass QL query string
     * @throws IllegalArgumentException if the coordinates fail {@link RouteMapGeometry#isValidCoordinate(double, double)}
     */
    public static String buildFuelQuery(double latitude, double longitude, int radiusMeters) {
        if (!RouteMapGeometry.isValidCoordinate(latitude, longitude)) {
            throw new IllegalArgumentException("Invalid query coordinates");
        }
        int safeRadius = radiusMeters > 0 ? Math.min(25_000, radiusMeters) : DEFAULT_RADIUS_METERS;
        return String.format(Locale.US,
                "[out:json][timeout:25];\n"
                        + "(\n"
                        + "  node[\"amenity\"=\"fuel\"](around:%d,%.6f,%.6f);\n"
                        + "  way[\"amenity\"=\"fuel\"](around:%d,%.6f,%.6f);\n"
                        + "  relation[\"amenity\"=\"fuel\"](around:%d,%.6f,%.6f);\n"
                        + ");\n"
                        + "out center tags;",
                safeRadius, latitude, longitude,
                safeRadius, latitude, longitude,
                safeRadius, latitude, longitude);
    }

    /**
     * Parses an Overpass API JSON response into deduplicated fuel stations with optional distances from a reference point.
     *
     * @param jsonBody raw JSON response text
     * @param refLat   reference latitude for distance calculation, or invalid to report {@code 0.0} m
     * @param refLng   reference longitude for distance calculation, or invalid to report {@code 0.0} m
     * @return {@link ParseResult} containing parsed stations or a failure message
     */
    public static ParseResult parseResponse(String jsonBody, double refLat, double refLng) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return ParseResult.failure("Empty Overpass response");
        }
        try {
            JsonElement rootEl = JsonParser.parseString(jsonBody);
            if (!rootEl.isJsonObject()) {
                return ParseResult.failure("Expected JSON object");
            }
            JsonObject root = rootEl.getAsJsonObject();
            if (!root.has("elements") || !root.get("elements").isJsonArray()) {
                return ParseResult.failure("Missing elements array in Overpass response");
            }
            JsonArray elements = root.getAsJsonArray("elements");
            Map<String, StationLookupProvider.StationInfo> deduped = new LinkedHashMap<>();

            for (JsonElement el : elements) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String type = getStringOrEmpty(obj, "type").toLowerCase(Locale.US);
                if (!"node".equals(type) && !"way".equals(type) && !"relation".equals(type)) {
                    continue;
                }
                if (!obj.has("id") || !obj.get("id").isJsonPrimitive()) continue;
                long osmId = obj.get("id").getAsLong();
                if (osmId <= 0L) continue;

                double lat = Double.NaN;
                double lon = Double.NaN;
                if ("node".equals(type)) {
                    lat = getDoubleOrNaN(obj, "lat");
                    lon = getDoubleOrNaN(obj, "lon");
                } else if (obj.has("center") && obj.get("center").isJsonObject()) {
                    JsonObject center = obj.getAsJsonObject("center");
                    lat = getDoubleOrNaN(center, "lat");
                    lon = getDoubleOrNaN(center, "lon");
                }
                if (!RouteMapGeometry.isValidCoordinate(lat, lon)) {
                    continue;
                }

                JsonObject tags = (obj.has("tags") && obj.get("tags").isJsonObject())
                        ? obj.getAsJsonObject("tags") : null;
                String name = getStringOrEmpty(tags, "name");
                String brand = getStringOrEmpty(tags, "brand");
                String operator = getStringOrEmpty(tags, "operator");
                String resolvedName = !name.isEmpty() ? name
                        : (!brand.isEmpty() ? brand
                        : (!operator.isEmpty() ? operator : "Petrol Station"));
                String resolvedBrand = !brand.isEmpty() ? brand : operator;

                String city = getStringOrEmpty(tags, "addr:city");
                String address = buildAddress(tags);
                String placeId = "osm:" + type + ":" + osmId;

                double distMeters = RouteMapGeometry.isValidCoordinate(refLat, refLng)
                        ? LocationSampleFilter.haversineKm(refLat, refLng, lat, lon) * 1000.0
                        : 0.0;

                StationLookupProvider.StationInfo info = new StationLookupProvider.StationInfo(
                        placeId, resolvedName, resolvedBrand, lat, lon, city, distMeters, address);
                if (!deduped.containsKey(placeId)) {
                    deduped.put(placeId, info);
                }
            }
            return ParseResult.ok(new ArrayList<>(deduped.values()));
        } catch (Exception ex) {
            return ParseResult.failure(ex.getMessage() != null ? ex.getMessage() : "Malformed JSON");
        }
    }

    private static String buildAddress(JsonObject tags) {
        if (tags == null) return "";
        String full = getStringOrEmpty(tags, "addr:full");
        if (!full.isEmpty()) return full;

        StringBuilder sb = new StringBuilder();
        appendPart(sb, getStringOrEmpty(tags, "addr:housenumber"));
        appendPart(sb, getStringOrEmpty(tags, "addr:street"));
        appendPart(sb, getStringOrEmpty(tags, "addr:suburb"));
        appendPart(sb, getStringOrEmpty(tags, "addr:city"));
        return sb.toString();
    }

    private static void appendPart(StringBuilder sb, String part) {
        if (part == null || part.isEmpty()) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(part);
    }

    private static String getStringOrEmpty(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
        try {
            return obj.get(key).getAsString().trim();
        } catch (Exception ex) {
            return "";
        }
    }

    private static double getDoubleOrNaN(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return Double.NaN;
        try {
            return obj.get(key).getAsDouble();
        } catch (Exception ex) {
            return Double.NaN;
        }
    }
}
