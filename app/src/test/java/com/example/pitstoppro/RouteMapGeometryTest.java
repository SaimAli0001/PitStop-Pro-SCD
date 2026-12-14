package com.example.pitstoppro;

import com.example.pitstoppro.boundary.view.PitStopRouteMapView;
import com.example.pitstoppro.control.RouteMapGeometry;
import com.example.pitstoppro.entity.LocationSample;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying MapLibre GeoJSON `[longitude, latitude]` route geometry conversion,
 * exact start/end markers, route bounds, direction preservation, and OpenFreeMap style URLs.
 */
public class RouteMapGeometryTest {

    @Test
    public void recordedSamples_buildExactPolylineStartEndAndBoundingBox() {
        List<LocationSample> samples = Arrays.asList(
                new LocationSample(1L, 9L, 33.6844, 73.0479, 24.0, 7f, LocalDateTime.now(), true),
                new LocationSample(2L, 9L, 33.6910, 73.0550, 42.0, 6f, LocalDateTime.now(), true),
                new LocationSample(3L, 9L, 33.7020, 73.0620, 31.0, 8f, LocalDateTime.now(), true)
        );

        RouteMapGeometry geom = RouteMapGeometry.fromSamples(samples);
        assertTrue(geom.hasRoute());
        assertTrue(geom.hasDistinctBounds());
        assertFalse(geom.isEmpty());
        assertEquals(3, geom.getPointCount());

        assertNotNull(geom.getStartPoint());
        assertNotNull(geom.getEndPoint());
        assertEquals(33.6844, geom.getStartPoint().latitude, 0.00001);
        assertEquals(73.0479, geom.getStartPoint().longitude, 0.00001);
        assertEquals(33.7020, geom.getEndPoint().latitude, 0.00001);
        assertEquals(73.0620, geom.getEndPoint().longitude, 0.00001);

        // Verify MapLibre GeoJSON [longitude, latitude] ordering & direction preservation
        List<double[]> lngLats = geom.toLngLatCoordinates();
        assertEquals(3, lngLats.size());
        assertEquals(73.0479, lngLats.get(0)[0], 0.00001);
        assertEquals(33.6844, lngLats.get(0)[1], 0.00001);
        assertEquals(73.0620, lngLats.get(2)[0], 0.00001);
        assertEquals(33.7020, lngLats.get(2)[1], 0.00001);

        // Bounds tightly enclose all recorded points
        assertEquals(33.6844, geom.getMinLat(), 0.00001);
        assertEquals(33.7020, geom.getMaxLat(), 0.00001);
        assertEquals(73.0479, geom.getMinLng(), 0.00001);
        assertEquals(73.0620, geom.getMaxLng(), 0.00001);
    }

    @Test
    public void insufficientOrInvalidSamples_neverFabricateFakeRoutePoints() {
        RouteMapGeometry empty = RouteMapGeometry.fromSamples(Collections.emptyList());
        assertTrue(empty.isEmpty());
        assertFalse(empty.hasRoute());
        assertNull(empty.getStartPoint());
        assertTrue(empty.toLngLatCoordinates().isEmpty());

        RouteMapGeometry single = RouteMapGeometry.fromSamples(Arrays.asList(
                new LocationSample(1L, 2L, 0.0, 0.0, 0.0, 10f, LocalDateTime.now(), true),
                new LocationSample(2L, 2L, Double.NaN, 73.0, 0.0, 10f, LocalDateTime.now(), true),
                new LocationSample(3L, 2L, 33.7215, 73.0561, 0.0, 9f, LocalDateTime.now(), true)
        ));
        assertTrue(single.hasSinglePoint());
        assertFalse(single.hasRoute());
        assertFalse(single.hasDistinctBounds());
        assertEquals(1, single.getPointCount());
    }

    @Test
    public void openFreeMapStylesAndIdenticalCoordinateBounds_handledProperly() {
        assertEquals("https://tiles.openfreemap.org/styles/liberty", PitStopRouteMapView.STYLE_URL_LIBERTY);
        assertEquals("https://tiles.openfreemap.org/styles/dark", PitStopRouteMapView.STYLE_URL_DARK);

        RouteMapGeometry identicalPoints = RouteMapGeometry.fromSamples(Arrays.asList(
                new LocationSample(1L, 4L, 33.7215, 73.0561, 0.0, 6f, LocalDateTime.now(), true),
                new LocationSample(2L, 4L, 33.7215, 73.0561, 0.0, 6f, LocalDateTime.now(), true)
        ));
        assertTrue(identicalPoints.hasRoute());
        assertFalse(identicalPoints.hasDistinctBounds());
    }
}
