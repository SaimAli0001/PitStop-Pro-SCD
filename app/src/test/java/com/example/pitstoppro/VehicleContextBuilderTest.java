package com.example.pitstoppro;

import com.example.pitstoppro.control.VehicleContextBuilder;
import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Vehicle;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Unit tests for Milestone 7 AI vehicle context sanitization (no registration plate, PII, or GPS). */
public class VehicleContextBuilderTest {

    @Test
    public void build_includesSafeTelemetryAndExcludesPlateAndGps() {
        Vehicle v = new Vehicle(
                1L, "Honda", "Civic RS", 2024, "LEA-24-9999",
                "Petrol (Super)", "1500cc Turbo", "Sedan",
                42000.0, 45200.0, "/data/user/0/secret_owner_photo.jpg", true
        );
        FuelEconomySummary eco = new FuelEconomySummary(12.45, 3, 2500.0, 200.0, 14.0, true, 45000.0);
        MaintenanceItem item = new MaintenanceItem(
                2L, 1L, "Engine Oil", "Engine Oil",
                5000.0, 500.0, 41000.0, "Baseline", 46000.0, MaintenanceStatus.DUE_SOON
        );
        FuelRecord rec = new FuelRecord(
                5L, 1L, LocalDateTime.now(), new BigDecimal("5000"),
                "PSO Station", "Today", 45000.0, 18.87, new BigDecimal("265"),
                true, "Petrol", 12.4
        );

        AiDiagnoseRequestDto.VehicleContextDto dto = VehicleContextBuilder.build(
                v, eco, Collections.singletonList(item), Collections.singletonList(rec)
        );

        assertEquals("Honda", dto.make);
        assertEquals("Civic RS", dto.model);
        assertEquals(2024, dto.modelYear);
        assertEquals("Petrol (Super)", dto.fuelType);
        assertEquals("Sedan", dto.bodyStyle);
        assertEquals("1500cc Turbo", dto.engineCapacity);
        assertEquals(45200.0, dto.estimatedOdometerKm, 0.01);
        assertEquals(12.45, dto.averageFuelEconomyKmL, 0.01);
        assertEquals(Integer.valueOf(3), dto.fuelCyclesCount);
        assertNotNull(dto.maintenanceSummary);
        assertTrue(dto.maintenanceSummary.contains("Engine Oil: DUE_SOON"));
        assertNotNull(dto.recentFuelSummary);
        assertTrue(dto.recentFuelSummary.contains("18.9L @ 45000 km"));

        String snapshot = VehicleContextBuilder.toCompactSnapshotString(dto);
        assertFalse(snapshot.contains("LEA-24-9999"));
        assertFalse(snapshot.contains("secret_owner_photo"));
        assertFalse(dto.maintenanceSummary.contains("LEA-24-9999"));
        assertFalse(dto.recentFuelSummary.contains("LEA-24-9999"));
        assertFalse(dto.recentFuelSummary.contains("33.")); // no GPS coords
    }
}
