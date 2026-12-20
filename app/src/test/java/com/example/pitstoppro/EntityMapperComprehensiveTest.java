package com.example.pitstoppro;

import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordWithExpense;
import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.ArchivedVehicleSummary;
import com.example.pitstoppro.entity.DiagnosticSession;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.GeneralExpense;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.PetrolStation;
import com.example.pitstoppro.entity.ReceiptData;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.ServiceRecord;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Comprehensive tests for {@link EntityMapper} across all Room/domain entity mappings,
 * null inputs, nullable field defaults, round-trips, and domain value objects.
 */
public class EntityMapperComprehensiveTest {

    @Test
    public void vehicle_roundTripAndNullInput() {
        assertNull(EntityMapper.toDomain((VehicleEntity) null));

        Vehicle v = new Vehicle(7L, "Honda", "Civic", 2024, " LEA-100 ", "Petrol",
                " 1500cc ", "Sedan", 1000.0, 2500.0, "/tmp/car.jpg", true);
        v.setArchived(true);

        VehicleEntity e = EntityMapper.toEntity(v, 100L, 200L, 300L);
        assertEquals(7L, e.vehicleId);
        assertEquals("LEA-100", e.registrationNo);
        assertEquals("1500cc", e.engineCapacity);
        assertTrue(e.active);
        assertTrue(e.archived);
        assertEquals(Long.valueOf(300L), e.archivedAt);
        assertEquals(100L, e.createdAt);
        assertEquals(200L, e.updatedAt);

        Vehicle roundTripped = EntityMapper.toDomain(e);
        assertNotNull(roundTripped);
        assertEquals("Honda", roundTripped.getMake());
        assertEquals("Civic", roundTripped.getModel());
        assertEquals(2024, roundTripped.getModelYear());
        assertEquals(1500.0, roundTripped.totalDistanceKm(), 0.001);
        assertEquals("/tmp/car.jpg", roundTripped.getPhotoPath());
        assertTrue(roundTripped.isArchived());

        ArchivedVehicleSummary summary = new ArchivedVehicleSummary(roundTripped, 300L, 4, 2, 1, 3);
        assertEquals(roundTripped, summary.vehicle);
        assertEquals(Long.valueOf(300L), summary.archivedAtMillis);
        assertEquals(4, summary.tripCount);
        assertEquals(2, summary.fuelCount);
        assertEquals(1, summary.maintenanceCount);
        assertEquals(3, summary.expenseCount);
    }

    @Test
    public void fuelRecordWithExpense_validNullComponentsAndBlankDateLabel() {
        assertNull(EntityMapper.toDomain((FuelRecordWithExpense) null));

        FuelRecordWithExpense missingExpense = new FuelRecordWithExpense();
        missingExpense.fuelRecord = new FuelRecordEntity();
        assertNull(EntityMapper.toDomain(missingExpense));

        FuelRecordWithExpense missingFuel = new FuelRecordWithExpense();
        missingFuel.expense = new ExpenseEntity();
        assertNull(EntityMapper.toDomain(missingFuel));

        FuelRecordWithExpense valid = new FuelRecordWithExpense();
        valid.expense = new ExpenseEntity();
        valid.expense.expenseId = 11L;
        valid.expense.vehicleId = 2L;
        valid.expense.incurredAt = Instant.parse("2026-12-10T10:00:00Z").toEpochMilli();
        valid.expense.dateLabel = "   ";
        valid.expense.amountPkr = null;

        valid.fuelRecord = new FuelRecordEntity();
        valid.fuelRecord.stationName = "PSO";
        valid.fuelRecord.odometerKm = 12345.0;
        valid.fuelRecord.litres = 20.0;
        valid.fuelRecord.pricePerLitre = null;
        valid.fuelRecord.fullTank = true;
        valid.fuelRecord.fuelGrade = "Petrol";
        valid.fuelRecord.cycleEconomyKmL = 13.5;

        FuelRecord domain = EntityMapper.toDomain(valid);
        assertNotNull(domain);
        assertEquals(11L, domain.getExpenseId());
        assertEquals(BigDecimal.ZERO, domain.getAmountPKR());
        assertEquals(BigDecimal.ZERO, domain.getPricePerLitre());
        assertFalse(domain.getDateLabel().trim().isEmpty());
        assertTrue(domain.isFullTank());
        assertEquals(13.5, domain.getCycleEconomyKmL(), 0.001);
    }

    @Test
    public void expenseEntity_allThreeTypesAndNullInput() {
        assertNull(EntityMapper.toDomain((ExpenseEntity) null));
        long ts = Instant.parse("2026-12-12T08:00:00Z").toEpochMilli();

        ExpenseEntity fuel = new ExpenseEntity();
        fuel.expenseId = 1L;
        fuel.vehicleId = 5L;
        fuel.expenseType = ExpenseEntity.TYPE_FUEL;
        fuel.description = "Fuel • Shell";
        fuel.amountPkr = new BigDecimal("5000");
        fuel.incurredAt = ts;
        fuel.dateLabel = "12 Dec";
        Expense fuelDomain = EntityMapper.toDomain(fuel);
        assertTrue(fuelDomain instanceof FuelRecord);
        assertEquals("Shell", ((FuelRecord) fuelDomain).getStationName());
        assertEquals("Fuel • Shell", fuelDomain.getDescription());

        ExpenseEntity svc = new ExpenseEntity();
        svc.expenseId = 2L;
        svc.vehicleId = 5L;
        svc.expenseType = ExpenseEntity.TYPE_SERVICE;
        svc.description = "Oil Change";
        svc.amountPkr = null;
        svc.incurredAt = ts;
        svc.dateLabel = "";
        Expense svcDomain = EntityMapper.toDomain(svc);
        assertTrue(svcDomain instanceof ServiceRecord);
        assertEquals(BigDecimal.ZERO, svcDomain.getAmountPKR());
        assertEquals("Maintenance", svcDomain.getCategory());

        ExpenseEntity gen = new ExpenseEntity();
        gen.expenseId = 3L;
        gen.vehicleId = 5L;
        gen.expenseType = ExpenseEntity.TYPE_GENERAL;
        gen.category = "Parking";
        gen.description = "Mall Parking";
        gen.amountPkr = new BigDecimal("300");
        gen.incurredAt = ts;
        gen.receiptUri = "content://receipt/3";
        Expense genDomain = EntityMapper.toDomain(gen);
        assertTrue(genDomain instanceof GeneralExpense);
        assertEquals("Parking", genDomain.getCategory());
        assertEquals("content://receipt/3", ((GeneralExpense) genDomain).getReceiptUri());
    }

    @Test
    public void maintenanceItem_roundTripNullDefaultsAndNullInput() {
        assertNull(EntityMapper.toDomain((MaintenanceItemEntity) null));

        MaintenanceItemEntity e = new MaintenanceItemEntity();
        e.itemId = 4L;
        e.vehicleId = 1L;
        e.componentName = "Brake Pads";
        e.dashboardTitle = null;
        e.intervalKm = 20000.0;
        e.earlyAlertKm = 2000.0;
        e.intervalDays = 365;
        e.earlyAlertDays = 14;
        e.lastServiceOdometerKm = 10000.0;
        e.lastServiceAt = 1_700_000_000_000L;
        e.lastServiceDateLabel = null;
        e.dueAtOdometerKm = 30000.0;
        e.dueAtDate = 1_731_536_000_000L;
        e.status = MaintenanceStatus.ON_TRACK;
        e.enabled = false;

        MaintenanceItem domain = EntityMapper.toDomain(e);
        assertNotNull(domain);
        assertEquals("Brake Pads", domain.getDashboardTitle());
        assertEquals("Initial baseline", domain.getLastServiceDateLabel());
        assertFalse(domain.isEnabled());

        MaintenanceItemEntity back = EntityMapper.toEntity(domain);
        assertEquals(4L, back.itemId);
        assertEquals(365, back.intervalDays.intValue());
        assertEquals(14, back.earlyAlertDays.intValue());
        assertEquals(MaintenanceStatus.ON_TRACK, back.status);
        assertFalse(back.enabled);
    }

    @Test
    public void serviceRecord_validNullFieldsAndNullInput() {
        assertNull(EntityMapper.toDomain((ServiceRecordEntity) null));

        ServiceRecordEntity withExpense = new ServiceRecordEntity();
        withExpense.serviceId = 10L;
        withExpense.expenseId = 99L;
        withExpense.vehicleId = 1L;
        withExpense.maintenanceItemId = 4L;
        withExpense.odometerKm = 15000.0;
        withExpense.serviceType = "Oil Change";
        withExpense.workshopName = "Honda Center";
        withExpense.notes = "5W-30";
        withExpense.amountPkr = new BigDecimal("8500");
        withExpense.dateLabel = "15 Dec";
        withExpense.servicedAt = Instant.parse("2026-12-15T10:00:00Z").toEpochMilli();

        ServiceRecord sr = EntityMapper.toDomain(withExpense);
        assertNotNull(sr);
        assertEquals(99L, sr.getExpenseId());
        assertEquals(4L, sr.getMaintenanceItemId());
        assertEquals(15000.0, sr.getOdometerKm(), 0.001);
        assertEquals("Oil Change", sr.getServiceType());
        assertEquals("5W-30", sr.getNotes());
        assertEquals("Honda Center", sr.getWorkshopName());
        assertTrue(sr.validate());

        ServiceRecordEntity fallback = new ServiceRecordEntity();
        fallback.serviceId = 12L;
        fallback.expenseId = null;
        fallback.maintenanceItemId = null;
        fallback.odometerKm = -1.0;
        fallback.amountPkr = null;
        fallback.dateLabel = null;
        fallback.servicedAt = withExpense.servicedAt;
        fallback.serviceType = "Filter";

        ServiceRecord sr2 = EntityMapper.toDomain(fallback);
        assertEquals(12L, sr2.getExpenseId());
        assertEquals(0L, sr2.getMaintenanceItemId());
        assertEquals(BigDecimal.ZERO, sr2.getAmountPKR());
        assertFalse(sr2.validate());
    }

    @Test
    public void trip_completedActiveDurationBucketsNullDefaultsAndNullInput() {
        assertNull(EntityMapper.toDomain((TripEntity) null));

        // Today, completed, 90 min -> "1h 30m"
        long todayStart = LocalDateTime.now().toLocalDate().atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli() + 3_600_000L;
        TripEntity t1 = new TripEntity();
        t1.tripId = 1L;
        t1.vehicleId = 2L;
        t1.startedAt = todayStart;
        t1.endedAt = todayStart + (90L * 60_000L);
        t1.distanceKm = 42.5;
        t1.status = null;
        t1.startLocationLabel = null;
        t1.endLocationLabel = null;
        t1.trackingSource = null;
        t1.odometerApplied = true;
        Trip d1 = EntityMapper.toDomain(t1);
        assertEquals(TripStatus.COMPLETED, d1.getStatus());
        assertEquals("Start", d1.getStartLocation());
        assertEquals("Destination", d1.getEndLocation());
        assertEquals("GPS Est.", d1.getSourceLabel());
        assertEquals("1h 30m", d1.getDurationLabel());
        assertEquals("Today", d1.getFilterBucket());
        assertTrue(d1.isOdometerApplied());

        // This Week, active (null endedAt) -> "0 min", "Active"
        TripEntity t2 = new TripEntity();
        t2.tripId = 2L;
        t2.startedAt = todayStart - (3L * 86_400_000L);
        t2.endedAt = null;
        t2.status = TripStatus.ACTIVE;
        Trip d2 = EntityMapper.toDomain(t2);
        assertTrue(d2.getTimeRangeLabel().endsWith("Active"));
        assertEquals("0 min", d2.getDurationLabel());
        assertEquals("This Week", d2.getFilterBucket());

        // This Month, 25 min -> "25 min"
        TripEntity t3 = new TripEntity();
        t3.tripId = 3L;
        t3.startedAt = todayStart - (15L * 86_400_000L);
        t3.endedAt = t3.startedAt + (25L * 60_000L);
        t3.status = TripStatus.COMPLETED;
        Trip d3 = EntityMapper.toDomain(t3);
        assertEquals("25 min", d3.getDurationLabel());
        assertEquals("This Month", d3.getFilterBucket());
    }

    @Test
    public void locationSampleReminderPetrolStationReceiptAndDiagnosticSession_validAndNullInputs() {
        assertNull(EntityMapper.toDomain((LocationSampleEntity) null));
        assertNull(EntityMapper.toDomain((ReminderEntity) null));
        assertNull(EntityMapper.toDomain((PetrolStationEntity) null));
        assertNull(EntityMapper.toDomain((ReceiptDataEntity) null));
        assertNull(EntityMapper.toDomain((DiagnosticSessionEntity) null));

        // LocationSample
        LocationSampleEntity lse = new LocationSampleEntity();
        lse.sampleId = 1L;
        lse.tripId = 2L;
        lse.latitude = 31.50;
        lse.longitude = 74.30;
        lse.speedKmh = 40.0;
        lse.accuracyM = 12f;
        lse.recordedAt = 1_700_000_000_000L;
        lse.accepted = true;
        LocationSample ls = EntityMapper.toDomain(lse);
        assertTrue(ls.isValid());
        assertEquals(0.0, ls.distanceFrom(null), 0.001);
        assertEquals(0.0, ls.distanceFrom(ls), 0.001);
        LocationSample lsBad = new LocationSample(2L, 31.51, 74.31, 10.0, 55f, ls.getRecordedAt());
        assertFalse(lsBad.isValid());
        assertTrue(ls.distanceFrom(lsBad) > 1.0);
        lsBad.setTripId(9L);
        lsBad.setAccepted(false);
        assertEquals(9L, lsBad.getTripId());
        assertFalse(lsBad.isAccepted());

        // Reminder
        ReminderEntity re = new ReminderEntity();
        re.reminderId = 3L;
        re.vehicleId = 1L;
        re.maintenanceItemId = 4L;
        re.title = "Oil Due";
        re.message = "Change oil soon";
        re.triggerOdometerKm = 15000.0;
        re.triggerAt = 1_700_000_000_000L;
        re.status = "PENDING";
        re.snoozedUntil = null;
        re.createdAt = 1_699_000_000_000L;
        Reminder rem = EntityMapper.toDomain(re);
        assertEquals("Oil Due", rem.getTitle());
        assertEquals("Change oil soon", rem.getMessage());
        assertEquals(15000.0, rem.getTriggerOdometerKm(), 0.001);
        rem.markSent();
        assertEquals("SENT", rem.getStatus());
        rem.snooze(2);
        assertEquals("SNOOZED", rem.getStatus());
        assertNotNull(rem.getSnoozedUntil());

        // PetrolStation
        PetrolStationEntity pse = new PetrolStationEntity();
        pse.placeId = "pso-1";
        pse.name = "PSO Liberty";
        pse.latitude = 31.51;
        pse.longitude = 74.34;
        pse.address = "Liberty Roundabout";
        PetrolStation ps = EntityMapper.toDomain(pse);
        assertEquals("pso-1", ps.getPlaceId());
        assertEquals("PSO Liberty", ps.getName());
        assertEquals("Liberty Roundabout", ps.getAddress());
        assertEquals(0.0, ps.distanceFrom(31.51, 74.34), 0.001);
        assertTrue(ps.distanceFrom(31.52, 74.34) > 1000.0);

        // ReceiptData
        ReceiptDataEntity rde = new ReceiptDataEntity();
        rde.receiptId = 5L;
        rde.imagePath = "/tmp/r.jpg";
        rde.extractedText = "PSO 5000";
        rde.merchantText = "PSO";
        rde.amountText = "5000";
        rde.pricePerLitreText = "250";
        rde.litresText = "20";
        rde.dateText = "2026-12-12";
        rde.confidence = 0.9f;
        ReceiptData rd = EntityMapper.toDomain(rde);
        assertEquals(5L, rd.getReceiptId());
        assertEquals("PSO", rd.getMerchantText());
        assertEquals(0.9f, rd.getConfidence(), 0.001f);

        // DiagnosticSession
        DiagnosticSessionEntity dse = new DiagnosticSessionEntity();
        dse.sessionId = 8L;
        dse.vehicleId = 1L;
        dse.question = "Engine knocking?";
        dse.vehicleContextSnapshot = "Civic 2024";
        dse.response = "Check spark plugs.";
        dse.urgencyLabel = "Medium";
        dse.possibleCauses = Arrays.asList("Worn plugs", "Low octane");
        dse.basicInspection = "Inspect coils";
        dse.safetyWarning = "Avoid high RPM";
        dse.createdAt = 1_700_000_000_000L;
        dse.status = "PENDING";
        DiagnosticSession ds = EntityMapper.toDomain(dse);
        assertEquals(8L, ds.getSessionId());
        assertEquals(1L, ds.getVehicleId());
        assertEquals("Engine knocking?", ds.getQuestion());
        assertEquals("Civic 2024", ds.getVehicleContext());
        assertEquals("Check spark plugs.", ds.getResponse());
        assertEquals("Medium", ds.getUrgencyLabel());
        assertEquals(2, ds.getPossibleCauses().size());
        assertEquals("Inspect coils", ds.getBasicInspection());
        assertEquals("Avoid high RPM", ds.getSafetyWarning());
        assertNotNull(ds.getCreatedAt());
        ds.setResponse("Updated answer");
        assertEquals("COMPLETED", ds.getStatus());
        ds.markFailed();
        assertEquals("OFFLINE", ds.getStatus());
    }
}
