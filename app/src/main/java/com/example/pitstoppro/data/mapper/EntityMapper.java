package com.example.pitstoppro.data.mapper;

import com.example.pitstoppro.data.database.PitStopTypeConverters;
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
import com.example.pitstoppro.entity.DiagnosticSession;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.GeneralExpense;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.PetrolStation;
import com.example.pitstoppro.entity.ReceiptData;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.ServiceRecord;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Bidirectional mapper converting between Room persistence entities and clean domain entities.
 */
public final class EntityMapper {
    private static final DateTimeFormatter DATE_LABEL_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US);
    private static final DateTimeFormatter TIME_RANGE_FMT =
            DateTimeFormatter.ofPattern("HH:mm", Locale.US);

    private EntityMapper() {}

    /** Maps a {@link VehicleEntity} row to a domain {@link Vehicle}, or returns {@code null}. */
    public static Vehicle toDomain(VehicleEntity e) {
        if (e == null) return null;
        Vehicle v = new Vehicle(
                e.vehicleId,
                e.make,
                e.model,
                e.modelYear,
                e.registrationNo,
                e.fuelType,
                e.engineCapacity,
                e.bodyStyle,
                e.startingOdometerKm,
                e.currentOdometerKm,
                e.photoPath,
                e.active);
        v.setArchived(e.archived);
        return v;
    }

    /** Maps a domain {@link Vehicle} to a {@link VehicleEntity} row with caller-supplied timestamps. */
    public static VehicleEntity toEntity(Vehicle v, long createdAt, long updatedAt, Long archivedAt) {
        VehicleEntity e = new VehicleEntity();
        e.vehicleId = v.getVehicleId();
        e.make = v.getMake();
        e.model = v.getModel();
        e.modelYear = v.getModelYear();
        e.registrationNo = v.getRegistrationNo();
        e.fuelType = v.getFuelType();
        e.engineCapacity = v.getEngineCapacity();
        e.bodyStyle = v.getBodyStyle();
        e.startingOdometerKm = v.getStartingOdometerKm();
        e.currentOdometerKm = v.getCurrentOdometerKm();
        e.photoPath = v.getPhotoPath();
        e.active = v.isActive();
        e.archived = v.isArchived();
        e.archivedAt = archivedAt;
        e.createdAt = createdAt;
        e.updatedAt = updatedAt;
        return e;
    }

    /** Maps a joined {@link FuelRecordWithExpense} relation to a domain {@link FuelRecord}, or {@code null}. */
    public static FuelRecord toDomain(FuelRecordWithExpense joined) {
        if (joined == null || joined.expense == null || joined.fuelRecord == null) return null;
        ExpenseEntity ex = joined.expense;
        FuelRecordEntity f = joined.fuelRecord;
        LocalDateTime dt = PitStopTypeConverters.toLocalDateTime(ex.incurredAt);
        String label = (ex.dateLabel != null && !ex.dateLabel.trim().isEmpty())
                ? ex.dateLabel
                : (dt != null ? dt.format(DATE_LABEL_FMT) : "Today");
        return new FuelRecord(
                ex.expenseId,
                ex.vehicleId,
                dt,
                ex.amountPkr == null ? BigDecimal.ZERO : ex.amountPkr,
                f.stationName,
                label,
                f.odometerKm,
                f.litres,
                f.pricePerLitre == null ? BigDecimal.ZERO : f.pricePerLitre,
                f.fullTank,
                f.fuelGrade,
                f.cycleEconomyKmL);
    }

    /** Maps an {@link ExpenseEntity} row to its matching {@link Expense} subtype, or {@code null}. */
    public static Expense toDomain(ExpenseEntity ex) {
        if (ex == null) return null;
        LocalDateTime dt = PitStopTypeConverters.toLocalDateTime(ex.incurredAt);
        String label = (ex.dateLabel != null && !ex.dateLabel.trim().isEmpty())
                ? ex.dateLabel
                : (dt != null ? dt.format(DATE_LABEL_FMT) : "Today");
        if (ExpenseEntity.TYPE_FUEL.equals(ex.expenseType)) {
            return new FuelRecord(
                    ex.expenseId,
                    ex.vehicleId,
                    dt,
                    ex.amountPkr == null ? BigDecimal.ZERO : ex.amountPkr,
                    ex.description != null ? ex.description.replace("Fuel • ", "") : "Fuel",
                    label,
                    0.0,
                    0.0,
                    BigDecimal.ONE,
                    false,
                    "Fuel",
                    0.0);
        } else if (ExpenseEntity.TYPE_SERVICE.equals(ex.expenseType)) {
            return new ServiceRecord(
                    ex.expenseId,
                    ex.vehicleId,
                    dt,
                    ex.amountPkr == null ? BigDecimal.ZERO : ex.amountPkr,
                    ex.description,
                    label,
                    0L,
                    0.0,
                    "Maintenance",
                    ex.description,
                    "Workshop");
        }
        return new GeneralExpense(
                ex.expenseId,
                ex.vehicleId,
                dt,
                ex.amountPkr == null ? BigDecimal.ZERO : ex.amountPkr,
                ex.description,
                label,
                ex.category,
                ex.receiptUri);
    }

    /** Maps a {@link MaintenanceItemEntity} row to a domain {@link MaintenanceItem}, or {@code null}. */
    public static MaintenanceItem toDomain(MaintenanceItemEntity e) {
        if (e == null) return null;
        MaintenanceItem item = new MaintenanceItem(
                e.itemId,
                e.vehicleId,
                e.componentName,
                e.dashboardTitle != null ? e.dashboardTitle : e.componentName,
                e.intervalKm,
                e.earlyAlertKm,
                e.lastServiceOdometerKm,
                e.lastServiceDateLabel != null ? e.lastServiceDateLabel : "Initial baseline",
                e.dueAtOdometerKm,
                e.status);
        item.setIntervalDays(e.intervalDays);
        item.setEarlyAlertDays(e.earlyAlertDays);
        item.setLastServiceAt(e.lastServiceAt);
        item.setDueAtDate(e.dueAtDate);
        item.setEnabled(e.enabled);
        return item;
    }

    /** Maps a domain {@link MaintenanceItem} to a persistable {@link MaintenanceItemEntity}. */
    public static MaintenanceItemEntity toEntity(MaintenanceItem item) {
        MaintenanceItemEntity e = new MaintenanceItemEntity();
        e.itemId = item.getItemId();
        e.vehicleId = item.getVehicleId();
        e.componentName = item.getComponentName();
        e.dashboardTitle = item.getDashboardTitle();
        e.intervalKm = item.getIntervalKm();
        e.earlyAlertKm = item.getEarlyAlertKm();
        e.intervalDays = item.getIntervalDays();
        e.earlyAlertDays = item.getEarlyAlertDays();
        e.lastServiceOdometerKm = item.getLastServiceOdometerKm();
        e.lastServiceAt = item.getLastServiceAt();
        e.lastServiceDateLabel = item.getLastServiceDateLabel();
        e.dueAtOdometerKm = item.getDueAtOdometerKm();
        e.dueAtDate = item.getDueAtDate();
        e.status = item.getStatus();
        e.enabled = item.isEnabled();
        return e;
    }

    /** Maps a {@link ServiceRecordEntity} row to a domain {@link ServiceRecord}, or {@code null}. */
    public static ServiceRecord toDomain(ServiceRecordEntity e) {
        if (e == null) return null;
        LocalDateTime dt = PitStopTypeConverters.toLocalDateTime(e.servicedAt);
        String label = e.dateLabel != null ? e.dateLabel : (dt != null ? dt.format(DATE_LABEL_FMT) : "Today");
        return new ServiceRecord(
                e.expenseId != null && e.expenseId > 0 ? e.expenseId : e.serviceId,
                e.vehicleId,
                dt,
                e.amountPkr == null ? BigDecimal.ZERO : e.amountPkr,
                e.serviceType + " Service",
                label,
                e.maintenanceItemId == null ? 0L : e.maintenanceItemId,
                e.odometerKm,
                e.serviceType,
                e.notes,
                e.workshopName);
    }

    /** Maps a {@link TripEntity} row to a domain {@link Trip} with derived display labels, or {@code null}. */
    public static Trip toDomain(TripEntity e) {
        if (e == null) return null;
        LocalDateTime start = PitStopTypeConverters.toLocalDateTime(e.startedAt);
        LocalDateTime end = e.endedAt != null ? PitStopTypeConverters.toLocalDateTime(e.endedAt) : null;
        String dateLabel = start != null ? start.format(DATE_LABEL_FMT) : "Today";
        String rangeLabel = start != null
                ? start.format(TIME_RANGE_FMT) + " – " + (end != null ? end.format(TIME_RANGE_FMT) : "Active")
                : "";
        long mins = (e.endedAt != null && e.endedAt > e.startedAt)
                ? Math.max(1L, Math.round((e.endedAt - e.startedAt) / 60000.0))
                : 0L;
        String durLabel = mins >= 60 ? (mins / 60) + "h " + (mins % 60) + "m" : mins + " min";
        Trip trip = new Trip(
                e.tripId,
                e.vehicleId,
                start,
                end,
                e.distanceKm,
                e.status != null ? e.status : TripStatus.COMPLETED,
                dateLabel,
                rangeLabel,
                e.startLocationLabel != null ? e.startLocationLabel : "Start",
                e.endLocationLabel != null ? e.endLocationLabel : "Destination",
                durLabel,
                e.trackingSource != null ? e.trackingSource : "GPS Est.",
                e.avgSpeedKmh,
                e.beforeOdometerKm,
                e.afterOdometerKm,
                deriveBucket(e.startedAt));
        trip.setOdometerApplied(e.odometerApplied);
        return trip;
    }

    private static String deriveBucket(long startedAtMillis) {
        LocalDateTime dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(startedAtMillis), ZoneId.systemDefault());
        LocalDateTime todayStart = LocalDateTime.now().toLocalDate().atStartOfDay();
        if (!dt.isBefore(todayStart)) return "Today";
        if (!dt.isBefore(todayStart.minusDays(7))) return "This Week";
        return "This Month";
    }

    /** Maps a {@link LocationSampleEntity} row to a domain {@link LocationSample}, or {@code null}. */
    public static LocationSample toDomain(LocationSampleEntity e) {
        if (e == null) return null;
        return new LocationSample(
                e.sampleId,
                e.tripId,
                e.latitude,
                e.longitude,
                e.speedKmh,
                e.accuracyM,
                PitStopTypeConverters.toLocalDateTime(e.recordedAt),
                e.accepted);
    }

    /** Maps a {@link ReminderEntity} row to a domain {@link Reminder}, or {@code null}. */
    public static Reminder toDomain(ReminderEntity e) {
        if (e == null) return null;
        return new Reminder(
                e.reminderId,
                e.vehicleId,
                e.maintenanceItemId,
                e.title,
                e.message,
                e.triggerOdometerKm,
                e.triggerAt,
                e.status,
                e.snoozedUntil,
                e.createdAt);
    }

    /** Maps a {@link PetrolStationEntity} row to a domain {@link PetrolStation}, or {@code null}. */
    public static PetrolStation toDomain(PetrolStationEntity e) {
        if (e == null) return null;
        return new PetrolStation(e.placeId, e.name, e.latitude, e.longitude, e.address);
    }

    /** Maps a {@link ReceiptDataEntity} row to a domain {@link ReceiptData}, or {@code null}. */
    public static ReceiptData toDomain(ReceiptDataEntity e) {
        if (e == null) return null;
        return new ReceiptData(
                e.receiptId,
                e.imagePath,
                e.extractedText,
                e.merchantText,
                e.amountText,
                e.pricePerLitreText,
                e.litresText,
                e.dateText,
                e.confidence);
    }

    /** Maps a {@link DiagnosticSessionEntity} row to a domain {@link DiagnosticSession}, or {@code null}. */
    public static DiagnosticSession toDomain(DiagnosticSessionEntity e) {
        if (e == null) return null;
        return new DiagnosticSession(
                e.sessionId,
                e.vehicleId,
                e.question,
                e.vehicleContextSnapshot,
                e.response,
                e.urgencyLabel,
                e.possibleCauses,
                e.basicInspection,
                e.safetyWarning,
                PitStopTypeConverters.toLocalDateTime(e.createdAt),
                e.status);
    }
}
