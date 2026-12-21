package com.example.pitstoppro.data.repository;

import android.os.Handler;
import android.os.Looper;

import com.example.pitstoppro.control.OdometerRecalculationEngine;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.dao.TripDao;
import com.example.pitstoppro.data.dao.VehicleDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.database.PitStopTypeConverters;
import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.utils.PitStopLogger;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Room-backed repository managing trip lifecycle, GPS LocationSample records,
 * and idempotent odometer updates (via trips.odometer_applied guard).
 */
public class TripRepository {
    public static final String SOURCE_AUTO_GPS = "AUTO_GPS";
    public static final String SOURCE_MANUAL_GPS = "MANUAL_GPS";
    public static final String SOURCE_MANUAL_ENTRY = "MANUAL_ENTRY";
    private static final String TAG = "TripRepository";
    private static final String CUSTOM_FILTER_PREFIX = "custom:";

    private final PitStopDatabase db;
    private final TripDao tripDao;
    private final VehicleDao vehicleDao;
    private final MaintenanceRepository maintenanceRepository;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public TripRepository(PitStopDatabase db, MaintenanceRepository maintenanceRepository) {
        this.db = db;
        this.tripDao = db.tripDao();
        this.vehicleDao = db.vehicleDao();
        this.maintenanceRepository = maintenanceRepository;
    }

    public Trip startCandidateTripSync(long vehicleId, String startLabel) {
        return startCandidateTripSync(vehicleId, startLabel, System.currentTimeMillis());
    }

    public Trip startCandidateTripSync(long vehicleId, String startLabel, long startedAtMs) {
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (v == null) return null;

        TripEntity entity = new TripEntity();
        entity.vehicleId = vehicleId;
        entity.startedAt = startedAtMs > 0 ? startedAtMs : System.currentTimeMillis();
        entity.endedAt = null;
        entity.distanceKm = 0.0;
        entity.status = TripStatus.CANDIDATE;
        entity.trackingSource = SOURCE_AUTO_GPS;
        entity.startLocationLabel = startLabel == null || startLabel.isEmpty() ? "GPS Origin" : startLabel;
        entity.endLocationLabel = "Awaiting Confirmation";
        entity.avgSpeedKmh = 0.0;
        entity.beforeOdometerKm = v.currentOdometerKm;
        entity.afterOdometerKm = v.currentOdometerKm;
        entity.odometerApplied = false;
        entity.tripId = tripDao.insertTrip(entity);
        return EntityMapper.toDomain(entity);
    }

    public void updateProvisionalTripProgressSync(long tripId, double distanceKm, double avgSpeedKmh) {
        TripEntity entity = tripDao.getTripByIdSync(tripId);
        if (entity == null) return;
        if (entity.status != TripStatus.CANDIDATE && entity.status != TripStatus.ACTIVE) return;
        entity.distanceKm = Math.max(0.0, distanceKm);
        entity.avgSpeedKmh = Math.max(0.0, avgSpeedKmh);
        tripDao.updateTrip(entity);
    }

    /** Result of confirming a pending or candidate trip and applying its distance to the vehicle odometer. */
    public static final class TripConfirmationResult {
        public final boolean success;
        public final String errorMessage;
        public final VehicleAssociationPolicy.VehicleValidationStatus vehicleStatus;
        public final Trip trip;

        public TripConfirmationResult(boolean success, String errorMessage,
                                      VehicleAssociationPolicy.VehicleValidationStatus vehicleStatus,
                                      Trip trip) {
            this.success = success;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
            this.vehicleStatus = vehicleStatus;
            this.trip = trip;
        }
    }

    /** Result of reassigning a candidate trip to a different vehicle and promoting it to active tracking. */
    public static final class TripReassignmentResult {
        public final boolean success;
        public final String errorMessage;
        public final Trip updatedTrip;

        public TripReassignmentResult(boolean success, String errorMessage, Trip updatedTrip) {
            this.success = success;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
            this.updatedTrip = updatedTrip;
        }
    }

    public Trip promoteCandidateToActiveSync(long tripId) {
        TripEntity entity = tripDao.getTripByIdSync(tripId);
        if (entity == null) return null;
        if (entity.status == TripStatus.CANDIDATE) {
            entity.status = TripStatus.ACTIVE;
            entity.endLocationLabel = "In Progress";
            tripDao.updateTrip(entity);
        }
        return EntityMapper.toDomain(entity);
    }

    /**
     * Reassigns an unconfirmed candidate/pending trip to the user-selected non-archived vehicle
     * and confirms it (promoting CANDIDATE -> ACTIVE, or completing PENDING_CONFIRMATION -> COMPLETED
     * with idempotent odometer application). Never modifies the old suggested vehicle's odometer.
     */
    public TripConfirmationResult reassignAndPromoteCandidateToActiveSync(long tripId, long selectedVehicleId) {
        final TripConfirmationResult[] holder = new TripConfirmationResult[1];
        final boolean[] needsMaintEval = {false};
        db.runInTransaction(() -> {
            TripEntity entity = tripDao.getTripByIdSync(tripId);
            if (entity == null) {
                holder[0] = new TripConfirmationResult(false, "Trip record not found.",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null);
                return;
            }
            if (entity.status == TripStatus.DISCARDED || entity.status == TripStatus.CANCELLED) {
                holder[0] = new TripConfirmationResult(false, "Trip was already discarded.",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null);
                return;
            }
            if (entity.status == TripStatus.COMPLETED) {
                holder[0] = new TripConfirmationResult(true, "",
                        VehicleAssociationPolicy.VehicleValidationStatus.VALID, EntityMapper.toDomain(entity));
                return;
            }
            if (entity.status == TripStatus.ACTIVE) {
                holder[0] = new TripConfirmationResult(true, "",
                        VehicleAssociationPolicy.VehicleValidationStatus.VALID, EntityMapper.toDomain(entity));
                return;
            }

            if (selectedVehicleId <= 0) {
                holder[0] = new TripConfirmationResult(false, "Please select a vehicle.",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null);
                return;
            }
            VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(selectedVehicleId);
            if (v == null) {
                holder[0] = new TripConfirmationResult(false, "Selected vehicle no longer exists.",
                        VehicleAssociationPolicy.VehicleValidationStatus.NOT_FOUND, null);
                return;
            }
            if (v.archived) {
                holder[0] = new TripConfirmationResult(false, "Selected vehicle is archived. Please pick an active vehicle.",
                        VehicleAssociationPolicy.VehicleValidationStatus.ARCHIVED, null);
                return;
            }

            if (entity.status == TripStatus.CANDIDATE) {
                entity.vehicleId = selectedVehicleId;
                entity.beforeOdometerKm = v.currentOdometerKm;
                entity.afterOdometerKm = v.currentOdometerKm;
                entity.odometerApplied = false;
                entity.status = TripStatus.ACTIVE;
                entity.endLocationLabel = "In Progress";
                tripDao.updateTrip(entity);
                holder[0] = new TripConfirmationResult(true, "",
                        VehicleAssociationPolicy.VehicleValidationStatus.VALID, EntityMapper.toDomain(entity));
                return;
            }

            if (entity.status == TripStatus.PENDING_CONFIRMATION) {
                holder[0] = confirmPendingEntityForVehicleInTransaction(entity, v);
                needsMaintEval[0] = holder[0].success;
            }
        });
        if (needsMaintEval[0]) {
            maintenanceRepository.evaluateDueAlertsSync();
        }
        return holder[0];
    }

    public Trip finalizeAsPendingConfirmationSync(long tripId, double totalDistanceKm,
                                                    String endLabel, double avgSpeedKmh) {
        TripEntity entity = tripDao.getTripByIdSync(tripId);
        if (entity == null) return null;
        if (entity.status == TripStatus.COMPLETED) {
            return EntityMapper.toDomain(entity);
        }
        long now = System.currentTimeMillis();
        entity.endedAt = now;
        entity.distanceKm = Math.max(0.0, totalDistanceKm);
        entity.avgSpeedKmh = Math.max(0.0, avgSpeedKmh);
        entity.endLocationLabel = (endLabel == null || endLabel.trim().isEmpty()) ? "Destination" : endLabel.trim();
        entity.status = TripStatus.PENDING_CONFIRMATION;
        entity.afterOdometerKm = entity.beforeOdometerKm;
        entity.odometerApplied = false;
        tripDao.updateTrip(entity);
        return EntityMapper.toDomain(entity);
    }

    public Trip confirmPendingTripSync(long tripId) {
        TripEntity pre = tripDao.getTripByIdSync(tripId);
        if (pre == null) return null;
        TripConfirmationResult res = confirmPendingTripForVehicleSync(tripId, pre.vehicleId);
        return res != null && res.success ? res.trip : null;
    }

    public TripConfirmationResult confirmPendingTripForVehicleSync(long tripId, long selectedVehicleId) {
        final TripConfirmationResult[] holder = new TripConfirmationResult[1];
        final boolean[] needsMaintEval = {false};
        db.runInTransaction(() -> {
            TripEntity entity = tripDao.getTripByIdSync(tripId);
            if (entity == null) {
                holder[0] = new TripConfirmationResult(false, "Trip record not found.",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null);
                return;
            }
            if (entity.status == TripStatus.DISCARDED || entity.status == TripStatus.CANCELLED) {
                holder[0] = new TripConfirmationResult(false, "Trip was already discarded.",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null);
                return;
            }
            if (entity.status == TripStatus.COMPLETED && entity.odometerApplied) {
                holder[0] = new TripConfirmationResult(true, "",
                        VehicleAssociationPolicy.VehicleValidationStatus.VALID, EntityMapper.toDomain(entity));
                return;
            }
            if (selectedVehicleId <= 0) {
                holder[0] = new TripConfirmationResult(false, "Please select a vehicle.",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null);
                return;
            }
            VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(selectedVehicleId);
            if (v == null) {
                holder[0] = new TripConfirmationResult(false, "Selected vehicle no longer exists.",
                        VehicleAssociationPolicy.VehicleValidationStatus.NOT_FOUND, null);
                return;
            }
            if (v.archived) {
                holder[0] = new TripConfirmationResult(false, "Selected vehicle is archived. Please pick an active vehicle.",
                        VehicleAssociationPolicy.VehicleValidationStatus.ARCHIVED, null);
                return;
            }
            holder[0] = confirmPendingEntityForVehicleInTransaction(entity, v);
            needsMaintEval[0] = holder[0].success;
        });
        if (needsMaintEval[0]) {
            maintenanceRepository.evaluateDueAlertsSync();
        }
        return holder[0];
    }

    private TripConfirmationResult confirmPendingEntityForVehicleInTransaction(TripEntity entity, VehicleEntity v) {
        long now = System.currentTimeMillis();
        if (entity.endedAt == null) {
            entity.endedAt = now;
        }
        double safeDistance = Math.max(0.0, entity.distanceKm);
        entity.vehicleId = v.vehicleId;
        if (!entity.odometerApplied) {
            entity.beforeOdometerKm = v.currentOdometerKm;
            entity.afterOdometerKm = v.currentOdometerKm + safeDistance;
            if (safeDistance > 0) {
                vehicleDao.updateOdometer(v.vehicleId, v.currentOdometerKm + safeDistance, now);
            }
            entity.odometerApplied = true;
        }
        entity.status = TripStatus.COMPLETED;
        if ("Awaiting Confirmation".equals(entity.endLocationLabel)) {
            entity.endLocationLabel = "Trip Destination";
        }
        tripDao.updateTrip(entity);
        return new TripConfirmationResult(true, "",
                VehicleAssociationPolicy.VehicleValidationStatus.VALID, EntityMapper.toDomain(entity));
    }

    public boolean discardCandidateTripSync(long tripId) {
        final boolean[] discarded = {false};
        db.runInTransaction(() -> {
            TripEntity entity = tripDao.getTripByIdSync(tripId);
            if (entity == null || entity.odometerApplied) return;
            if (entity.status != TripStatus.CANDIDATE
                    && entity.status != TripStatus.PENDING_CONFIRMATION
                    && entity.status != TripStatus.DISCARDED) {
                return;
            }
            tripDao.deleteSamplesForTrip(tripId);
            tripDao.deleteTripById(tripId);
            discarded[0] = true;
        });
        return discarded[0];
    }

    public boolean deleteTripSync(long tripId) {
        final boolean[] deleted = {false};
        final boolean[] needsMaintEval = {false};
        db.runInTransaction(() -> {
            TripEntity target = tripDao.getTripByIdSync(tripId);
            if (target == null) return;

            long vehicleId = target.vehicleId;
            boolean wasAppliedCompleted = target.odometerApplied && target.status == TripStatus.COMPLETED;

            tripDao.deleteSamplesForTrip(tripId);
            int removedRows = tripDao.deleteTripById(tripId);
            if (removedRows <= 0) return;
            deleted[0] = true;

            if (!wasAppliedCompleted) {
                return;
            }

            recalculateVehicleOdometerInTransaction(vehicleId, System.currentTimeMillis());
            needsMaintEval[0] = true;
        });

        if (needsMaintEval[0]) {
            maintenanceRepository.evaluateDueAlertsSync();
        }
        return deleted[0];
    }

    /**
     * Atomically reassigns a COMPLETED trip to another non-archived vehicle, recalculating both
     * the original and destination vehicles' odometers chronologically via OdometerRecalculationEngine
     * while preserving GPS route samples and manual odometer adjustment anchors.
     */
    public TripReassignmentResult reassignTripVehicleSync(long tripId, long newVehicleId) {
        final TripReassignmentResult[] holder = new TripReassignmentResult[1];
        final boolean[] needsMaintEval = {false};
        try {
            db.runInTransaction(() -> {
                TripEntity target = tripDao.getTripByIdSync(tripId);
                if (target == null) {
                    holder[0] = new TripReassignmentResult(false, "Trip record not found.", null);
                    return;
                }
                if (target.status == TripStatus.ACTIVE || target.status == TripStatus.CANDIDATE) {
                    holder[0] = new TripReassignmentResult(false, "Cannot reassign an active trip.", null);
                    return;
                }
                if (target.status != TripStatus.COMPLETED) {
                    holder[0] = new TripReassignmentResult(false, "Only completed trips can be reassigned.", null);
                    return;
                }
                VehicleEntity dest = vehicleDao.getVehicleByIdIncludingArchivedSync(newVehicleId);
                if (dest == null) {
                    holder[0] = new TripReassignmentResult(false, "Destination vehicle not found.", null);
                    return;
                }
                if (dest.archived) {
                    holder[0] = new TripReassignmentResult(false, "Cannot reassign a trip to an archived vehicle.", null);
                    return;
                }
                if (target.vehicleId == newVehicleId) {
                    holder[0] = new TripReassignmentResult(true, "", EntityMapper.toDomain(target));
                    return;
                }

                long oldVehicleId = target.vehicleId;
                long now = System.currentTimeMillis();
                target.vehicleId = newVehicleId;
                target.odometerApplied = true;
                tripDao.updateTrip(target);

                recalculateVehicleOdometerInTransaction(oldVehicleId, now);
                recalculateVehicleOdometerInTransaction(newVehicleId, now);

                TripEntity updated = tripDao.getTripByIdSync(tripId);
                holder[0] = new TripReassignmentResult(true, "", EntityMapper.toDomain(updated));
                needsMaintEval[0] = true;
            });
        } catch (IllegalStateException ex) {
            return new TripReassignmentResult(false, ex.getMessage(), null);
        }
        if (needsMaintEval[0]) {
            maintenanceRepository.evaluateDueAlertsSync();
        }
        return holder[0] != null ? holder[0]
                : new TripReassignmentResult(false, "Reassignment failed.", null);
    }

    private void recalculateVehicleOdometerInTransaction(long vehicleId, long nowMs) {
        VehicleEntity veh = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (veh == null) return;

        List<TripEntity> remaining = tripDao.getAppliedCompletedTripsChronologicalSync(vehicleId);
        List<OdometerAdjustmentEntity> adjustments = vehicleDao.getAdjustmentsForVehicleSync(vehicleId);

        List<OdometerRecalculationEngine.AppliedTripRecord> tripRecords = new ArrayList<>();
        for (TripEntity t : remaining) {
            long eventTime = t.endedAt != null ? t.endedAt : t.startedAt;
            tripRecords.add(new OdometerRecalculationEngine.AppliedTripRecord(
                    t.tripId, t.distanceKm, eventTime, t.beforeOdometerKm, t.afterOdometerKm));
        }
        List<OdometerRecalculationEngine.AdjustmentRecord> adjRecords = new ArrayList<>();
        for (OdometerAdjustmentEntity adj : adjustments) {
            adjRecords.add(new OdometerRecalculationEngine.AdjustmentRecord(
                    adj.adjustmentId, adj.newOdometerKm, adj.reason, adj.recordedAt));
        }

        OdometerRecalculationEngine.RecalculationResult res = OdometerRecalculationEngine.recalculate(
                veh.startingOdometerKm, tripRecords, adjRecords);
        if (!res.safe) {
            throw new IllegalStateException("Unsafe odometer recalculation: " + res.errorMessage);
        }

        for (OdometerRecalculationEngine.UpdatedTripBounds bounds : res.updatedTrips) {
            tripDao.updateTripOdometerBounds(bounds.tripId, bounds.beforeOdometerKm, bounds.afterOdometerKm);
        }
        vehicleDao.updateOdometer(vehicleId, res.newCurrentOdometerKm, nowMs);
    }

    public List<Trip> getPendingTripsForVehicleSync(long vehicleId) {
        List<Trip> list = new ArrayList<>();
        for (TripEntity e : tripDao.getPendingTripsForVehicleSync(vehicleId)) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    public List<Trip> getAllPendingTripsSync() {
        List<Trip> list = new ArrayList<>();
        for (TripEntity e : tripDao.getAllPendingTripsSync()) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    public Trip startTripSync(long vehicleId, String trackingSource, String startLabel) {
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (v == null) return null;

        TripEntity entity = new TripEntity();
        entity.vehicleId = vehicleId;
        entity.startedAt = System.currentTimeMillis();
        entity.endedAt = null;
        entity.distanceKm = 0.0;
        entity.status = TripStatus.ACTIVE;
        entity.trackingSource = trackingSource;
        entity.startLocationLabel = startLabel == null || startLabel.isEmpty() ? "Trip Start" : startLabel;
        entity.endLocationLabel = "In Progress";
        entity.avgSpeedKmh = 0.0;
        entity.beforeOdometerKm = v.currentOdometerKm;
        entity.afterOdometerKm = v.currentOdometerKm;
        entity.odometerApplied = false;
        entity.tripId = tripDao.insertTrip(entity);
        return EntityMapper.toDomain(entity);
    }

    public long appendSampleSync(long tripId, double lat, double lng, double speedKmh,
                                 float accuracyM, long recordedAtMillis, boolean accepted) {
        LocationSampleEntity s = new LocationSampleEntity();
        s.tripId = tripId;
        s.latitude = lat;
        s.longitude = lng;
        s.speedKmh = speedKmh;
        s.accuracyM = accuracyM;
        s.recordedAt = recordedAtMillis;
        s.accepted = accepted;
        return tripDao.insertSample(s);
    }

    /**
     * Completes a trip and adds its distance to Vehicle.currentOdometerKm AT MOST ONCE
     * using the persistent `odometer_applied` flag as an idempotency guard.
     */
    public Trip completeTripSync(long tripId, double totalDistanceKm, String endLabel, double avgSpeedKmh) {
        TripEntity entity = tripDao.getTripByIdSync(tripId);
        if (entity == null) return null;
        long now = System.currentTimeMillis();

        if (entity.status == TripStatus.COMPLETED && entity.odometerApplied) {
            return EntityMapper.toDomain(entity);
        }

        double safeDistance = Math.max(0.0, totalDistanceKm);
        entity.endedAt = now;
        entity.distanceKm = safeDistance;
        entity.status = TripStatus.COMPLETED;
        entity.endLocationLabel = (endLabel == null || endLabel.trim().isEmpty()) ? "Destination" : endLabel.trim();
        entity.avgSpeedKmh = Math.max(0.0, avgSpeedKmh);
        entity.afterOdometerKm = entity.beforeOdometerKm + safeDistance;

        if (!entity.odometerApplied) {
            VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(entity.vehicleId);
            if (v != null && safeDistance > 0) {
                vehicleDao.updateOdometer(v.vehicleId, v.currentOdometerKm + safeDistance, now);
            }
            entity.odometerApplied = true;
        }
        tripDao.updateTrip(entity);
        maintenanceRepository.evaluateDueAlertsSync();
        return EntityMapper.toDomain(entity);
    }

    public Trip addManualTripSync(long vehicleId, double distanceKm, String startLabel,
                                  String endLabel, long durationMinutes) {
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (v == null || distanceKm < 0) return null;
        long now = System.currentTimeMillis();
        long durMs = Math.max(1L, durationMinutes) * 60_000L;

        TripEntity e = new TripEntity();
        e.vehicleId = vehicleId;
        e.startedAt = now - durMs;
        e.endedAt = now;
        e.distanceKm = distanceKm;
        e.status = TripStatus.COMPLETED;
        e.trackingSource = SOURCE_MANUAL_ENTRY;
        e.startLocationLabel = (startLabel == null || startLabel.trim().isEmpty()) ? "Origin" : startLabel.trim();
        e.endLocationLabel = (endLabel == null || endLabel.trim().isEmpty()) ? "Destination" : endLabel.trim();
        e.avgSpeedKmh = durationMinutes > 0 ? (distanceKm / (durationMinutes / 60.0)) : 0.0;
        e.beforeOdometerKm = v.currentOdometerKm;
        e.afterOdometerKm = v.currentOdometerKm + distanceKm;
        e.odometerApplied = true;
        e.tripId = tripDao.insertTrip(e);

        if (distanceKm > 0) {
            vehicleDao.updateOdometer(vehicleId, v.currentOdometerKm + distanceKm, now);
            maintenanceRepository.evaluateDueAlertsSync();
        }
        return EntityMapper.toDomain(e);
    }

    public Trip correctTripDistanceSync(long tripId, double newDistanceKm) {
        if (newDistanceKm < 0) return null;
        TripEntity entity = tripDao.getTripByIdSync(tripId);
        if (entity == null) return null;
        long now = System.currentTimeMillis();

        double delta = newDistanceKm - entity.distanceKm;
        entity.distanceKm = newDistanceKm;
        entity.afterOdometerKm = entity.beforeOdometerKm + newDistanceKm;
        entity.trackingSource = "Manually Corrected";
        tripDao.updateTrip(entity);

        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(entity.vehicleId);
        if (v != null && entity.odometerApplied) {
            double updatedOdo = Math.max(0.0, v.currentOdometerKm + delta);
            OdometerAdjustmentEntity adj = new OdometerAdjustmentEntity();
            adj.vehicleId = v.vehicleId;
            adj.previousOdometerKm = v.currentOdometerKm;
            adj.newOdometerKm = updatedOdo;
            adj.reason = "Trip #" + tripId + " distance correction";
            adj.recordedAt = now;
            vehicleDao.insertOdometerAdjustment(adj);
            vehicleDao.updateOdometer(v.vehicleId, updatedOdo, now);
            maintenanceRepository.evaluateDueAlertsSync();
        }
        return EntityMapper.toDomain(entity);
    }

    /**
     * Resolves inclusive {@code [startMs, endMs]} bounds for named preset periods or
     * {@code "Custom: YYYY-MM-DD..YYYY-MM-DD"} filters, or {@code null} for all trips / invalid input.
     */
    public static long[] resolveFilterRangeMillis(String filterPeriod, LocalDateTime referenceNow) {
        String trimmed = filterPeriod == null ? "" : filterPeriod.trim();
        if (trimmed.isEmpty() || "All".equalsIgnoreCase(trimmed)) {
            return null;
        }
        if (trimmed.toLowerCase(Locale.US).startsWith(CUSTOM_FILTER_PREFIX)) {
            String customSpec = trimmed.substring(CUSTOM_FILTER_PREFIX.length()).trim();
            return parseCustomRangeMillis(customSpec);
        }
        TripFilterPreset preset = TripFilterPreset.fromLabel(trimmed);
        if (preset == null) {
            return null;
        }
        LocalDateTime now = referenceNow != null ? referenceNow : LocalDateTime.now();
        long startMs = PitStopTypeConverters.fromLocalDateTime(
                preset.computeStartDate(now.toLocalDate()).atStartOfDay());
        long endMs = PitStopTypeConverters.fromLocalDateTime(now);
        return new long[]{startMs, endMs};
    }

    private static long[] parseCustomRangeMillis(String spec) {
        String[] parts = spec.split("\\.\\.");
        if (parts.length != 2) {
            PitStopLogger.warn(TAG, "Ignoring malformed custom trip filter range: " + spec);
            return null;
        }
        try {
            LocalDate start = LocalDate.parse(parts[0].trim());
            LocalDate end = LocalDate.parse(parts[1].trim());
            if (end.isBefore(start)) {
                LocalDate tmp = start;
                start = end;
                end = tmp;
            }
            long startMs = PitStopTypeConverters.fromLocalDateTime(start.atStartOfDay());
            long rangeEndMs = PitStopTypeConverters.fromLocalDateTime(end.plusDays(1).atStartOfDay()) - 1L;
            return new long[]{startMs, rangeEndMs};
        } catch (DateTimeException ex) {
            PitStopLogger.warn(TAG, "Ignoring malformed custom trip filter range: " + spec, ex);
            return null;
        }
    }

    private enum TripFilterPreset {
        TODAY("Today") {
            @Override
            LocalDate computeStartDate(LocalDate today) {
                return today;
            }
        },
        LAST_3_DAYS("Last 3 Days") {
            @Override
            LocalDate computeStartDate(LocalDate today) {
                return today.minusDays(3);
            }
        },
        THIS_WEEK("This Week", "Last 7 Days") {
            @Override
            LocalDate computeStartDate(LocalDate today) {
                return today.minusDays(7);
            }
        },
        THIS_MONTH("This Month") {
            @Override
            LocalDate computeStartDate(LocalDate today) {
                return today.withDayOfMonth(1);
            }
        },
        LAST_30_DAYS("Last 30 Days") {
            @Override
            LocalDate computeStartDate(LocalDate today) {
                return today.minusDays(30);
            }
        },
        LAST_90_DAYS("Last 90 Days") {
            @Override
            LocalDate computeStartDate(LocalDate today) {
                return today.minusDays(90);
            }
        };

        private final String[] labels;

        TripFilterPreset(String... labels) {
            this.labels = labels.clone();
        }

        abstract LocalDate computeStartDate(LocalDate today);

        static TripFilterPreset fromLabel(String trimmedLabel) {
            for (TripFilterPreset preset : values()) {
                for (String alias : preset.labels) {
                    if (alias.equalsIgnoreCase(trimmedLabel)) {
                        return preset;
                    }
                }
            }
            return null;
        }
    }

    public List<Trip> getTripsForVehicleSync(long vehicleId, String filterPeriod) {
        long[] range = resolveFilterRangeMillis(filterPeriod, LocalDateTime.now());
        List<TripEntity> rows = range != null
                ? tripDao.getTripsForVehicleInRangeSync(vehicleId, range[0], range[1])
                : tripDao.getTripsForVehicleSync(vehicleId);
        List<Trip> trips = new ArrayList<>();
        for (TripEntity r : rows) {
            trips.add(EntityMapper.toDomain(r));
        }
        return trips;
    }

    public Trip getTripByIdSync(long tripId) {
        return EntityMapper.toDomain(tripDao.getTripByIdSync(tripId));
    }

    public Trip getActiveTripSync() {
        return EntityMapper.toDomain(tripDao.getActiveTripSync());
    }

    public List<LocationSample> getAcceptedSamplesForTripSync(long tripId) {
        List<LocationSample> list = new ArrayList<>();
        for (LocationSampleEntity e : tripDao.getAcceptedSamplesForTripSync(tripId)) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    public void getTripsAsync(long vehicleId, String filterPeriod, ResultCallback<List<Trip>> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<Trip> list = getTripsForVehicleSync(vehicleId, filterPeriod);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(list));
            }
        });
    }
}
