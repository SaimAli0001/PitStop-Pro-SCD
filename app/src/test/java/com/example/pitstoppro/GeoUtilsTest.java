package com.example.pitstoppro;

import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.PetrolStation;
import com.example.pitstoppro.utils.GeoUtils;

import org.junit.Test;

import java.time.LocalDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link GeoUtils} verifying distance accuracy, symmetry, unit conversion,
 * edge coordinates, and delegation parity across existing callers.
 */
public class GeoUtilsTest {

    @Test
    public void haversine_identicalCoordinates_returnsZero() {
        assertEquals(0.0, GeoUtils.haversineKm(0.0, 0.0, 0.0, 0.0), 1e-12);
        assertEquals(0.0, GeoUtils.haversineKm(31.5204, 74.3587, 31.5204, 74.3587), 1e-12);
        assertEquals(0.0, GeoUtils.haversineMeters(90.0, 0.0, 90.0, 0.0), 1e-9);
        assertEquals(0.0, GeoUtils.haversineMeters(-90.0, 180.0, -90.0, 180.0), 1e-9);
    }

    @Test
    public void haversine_symmetry_aToBEqualsBToA() {
        double latA = 31.5204;
        double lngA = 74.3587;
        double latB = 33.6844;
        double lngB = 73.0479;

        assertEquals(
                GeoUtils.haversineKm(latA, lngA, latB, lngB),
                GeoUtils.haversineKm(latB, lngB, latA, lngA),
                1e-12);
        assertEquals(
                GeoUtils.haversineMeters(latA, lngA, latB, lngB),
                GeoUtils.haversineMeters(latB, lngB, latA, lngA),
                1e-9);
    }

    @Test
    public void haversine_knownGeographicalDistances_matchExpectedKilometresAndMetres() {
        // 1 degree of latitude along a meridian is ~111.195 km on a sphere of radius 6371 km.
        double oneDegKm = GeoUtils.haversineKm(0.0, 0.0, 1.0, 0.0);
        assertEquals(111.195, oneDegKm, 0.05);
        assertEquals(111_195.0, GeoUtils.haversineMeters(0.0, 0.0, 1.0, 0.0), 50.0);

        // Lahore to Islamabad great-circle distance is ~270 km.
        double lhrToIsbKm = GeoUtils.haversineKm(31.5204, 74.3587, 33.6844, 73.0479);
        assertEquals(270.3, lhrToIsbKm, 1.5);
    }

    @Test
    public void haversine_kilometreAndMetreConsistency_andCallerDelegationParity() {
        double lat1 = 31.4825;
        double lng1 = 74.3160;
        double lat2 = 31.5012;
        double lng2 = 74.3428;

        double km = GeoUtils.haversineKm(lat1, lng1, lat2, lng2);
        double meters = GeoUtils.haversineMeters(lat1, lng1, lat2, lng2);
        assertEquals(km * GeoUtils.METERS_PER_KM, meters, 1e-9);

        assertEquals(km, LocationSampleFilter.haversineKm(lat1, lng1, lat2, lng2), 1e-12);

        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 7, 0);
        LocationSample sampleA = new LocationSample(1L, lat1, lng1, 30.0, 10f, now);
        LocationSample sampleB = new LocationSample(2L, lat2, lng2, 30.0, 10f, now.plusSeconds(10));
        assertEquals(0.0, sampleA.distanceFrom(null), 1e-12);
        assertEquals(km, sampleA.distanceFrom(sampleB), 1e-12);

        PetrolStation station = new PetrolStation("pso-1", "PSO", lat1, lng1, "Lahore");
        assertEquals(meters, station.distanceFrom(lat2, lng2), 1e-9);
    }

    @Test
    public void haversine_edgeCoordinatesPolesAntimeridianAndAntipodes_returnFiniteExpectedDistances() {
        double halfCircumferenceKm = Math.PI * GeoUtils.EARTH_RADIUS_KM;

        double poleToPoleKm = GeoUtils.haversineKm(90.0, 0.0, -90.0, 0.0);
        assertTrue(Double.isFinite(poleToPoleKm));
        assertEquals(halfCircumferenceKm, poleToPoleKm, 0.01);

        double antimeridianKm = GeoUtils.haversineKm(0.0, 179.5, 0.0, -179.5);
        assertTrue(Double.isFinite(antimeridianKm));
        assertEquals(111.195, antimeridianKm, 0.05);

        double antipodalKm = GeoUtils.haversineKm(0.0, 0.0, 0.0, 180.0);
        assertTrue(Double.isFinite(antipodalKm));
        assertEquals(halfCircumferenceKm, antipodalKm, 0.01);
    }
}
