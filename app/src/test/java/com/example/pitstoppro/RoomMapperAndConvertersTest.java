package com.example.pitstoppro;

import com.example.pitstoppro.data.database.PitStopTypeConverters;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordWithExpense;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Unit tests for PitStopTypeConverters and domain-to-Room EntityMapper contracts. */
public class RoomMapperAndConvertersTest {

    @Test
    public void typeConverters_preserveBigDecimalTimestampsEnumsAndLists() {
        BigDecimal price = new BigDecimal("258.54");
        assertEquals(price, PitStopTypeConverters.toBigDecimal(PitStopTypeConverters.fromBigDecimal(price)));

        LocalDateTime now = LocalDateTime.of(2026, 12, 5, 19, 30, 0);
        LocalDateTime roundTripped = PitStopTypeConverters.toLocalDateTime(
                PitStopTypeConverters.fromLocalDateTime(now));
        assertEquals(now, roundTripped);

        assertEquals(TripStatus.ACTIVE,
                PitStopTypeConverters.toTripStatus(PitStopTypeConverters.fromTripStatus(TripStatus.ACTIVE)));
        assertEquals(MaintenanceStatus.DUE_SOON,
                PitStopTypeConverters.toMaintenanceStatus(PitStopTypeConverters.fromMaintenanceStatus(MaintenanceStatus.DUE_SOON)));

        List<String> causes = Arrays.asList("Worn brake pad", "Warped rotor");
        assertEquals(causes, PitStopTypeConverters.toStringList(PitStopTypeConverters.fromStringList(causes)));
    }

    @Test
    public void entityMapper_preservesVehicleAndJoinedFuelRecord() {
        Vehicle domainVehicle = new Vehicle(
                7L, "Honda", "Civic RS", 2023, "LEA-4921",
                "Petrol", "1500cc", "Sedan", 48000, 48210,
                "/data/user/0/com.example.pitstoppro/files/vehicle_photos/veh_1.jpg", true);
        domainVehicle.setArchived(true);

        VehicleEntity entity = EntityMapper.toEntity(domainVehicle, 1000L, 2000L, 3000L);
        assertTrue(entity.archived);
        Vehicle mappedBack = EntityMapper.toDomain(entity);
        assertNotNull(mappedBack);
        assertEquals("Honda", mappedBack.getMake());
        assertEquals("Civic RS", mappedBack.getModel());
        assertTrue(mappedBack.isArchived());
        assertEquals(48210.0, mappedBack.getCurrentOdometerKm(), 0.001);

        ExpenseEntity exp = new ExpenseEntity();
        exp.expenseId = 42L;
        exp.vehicleId = 7L;
        exp.expenseType = ExpenseEntity.TYPE_FUEL;
        exp.category = "Fuel";
        exp.amountPkr = new BigDecimal("9000.00");
        exp.description = "Fuel • PSO Gulberg";
        exp.dateLabel = "05 Dec 2026";
        exp.incurredAt = System.currentTimeMillis();

        FuelRecordEntity fuel = new FuelRecordEntity();
        fuel.expenseId = 42L;
        fuel.vehicleId = 7L;
        fuel.odometerKm = 48210.0;
        fuel.litres = 34.81;
        fuel.pricePerLitre = new BigDecimal("258.54");
        fuel.fullTank = true;
        fuel.stationName = "PSO Gulberg";
        fuel.fuelGrade = "Petrol (Super)";
        fuel.cycleEconomyKmL = 13.80;

        FuelRecordWithExpense joined = new FuelRecordWithExpense();
        joined.expense = exp;
        joined.fuelRecord = fuel;
        FuelRecord mappedFuel = EntityMapper.toDomain(joined);
        assertNotNull(mappedFuel);
        assertEquals(42L, mappedFuel.getExpenseId());
        assertEquals(new BigDecimal("9000.00"), mappedFuel.getAmountPKR());
        assertEquals(new BigDecimal("258.54"), mappedFuel.getPricePerLitre());
        assertTrue(mappedFuel.isFullTank());
        assertEquals("Fuel", mappedFuel.getCategory());
    }

    @Test
    public void maintenanceItem_supportsDateAndKmIntervalsAcrossFourStates() {
        long now = System.currentTimeMillis();
        MaintenanceItem item = new MaintenanceItem(
                1L, 7L, "Engine Oil", "Engine Oil & Filter",
                5000.0, 500.0, 40000.0, "Baseline", 45000.0, MaintenanceStatus.ON_TRACK);
        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(44000.0, now));
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(44600.0, now));
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(45100.0, now));

        // Date-based schedule triggers DUE_SOON when within earlyAlertDays even if km is on track
        MaintenanceItem dateItem = new MaintenanceItem(
                2L, 7L, "Brake Fluid", "Brake Fluid",
                0.0, 0.0, 40000.0, "Baseline", 40000.0, MaintenanceStatus.NOT_CONFIGURED);
        dateItem.setIntervalDays(180);
        dateItem.setEarlyAlertDays(7);
        dateItem.setDueAtDate(now + (3L * 86_400_000L));
        assertEquals(MaintenanceStatus.DUE_SOON, dateItem.updateStatus(40100.0, now));

        dateItem.setDueAtDate(now - 10_000L);
        assertEquals(MaintenanceStatus.OVERDUE, dateItem.updateStatus(40100.0, now));
        assertFalse(dateItem.isEnabled() && dateItem.getStatus() == MaintenanceStatus.NOT_CONFIGURED);
    }
}
