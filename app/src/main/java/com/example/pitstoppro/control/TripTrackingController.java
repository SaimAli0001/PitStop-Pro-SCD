package com.example.pitstoppro.control;

import android.content.Context;

import com.example.pitstoppro.utils.MainThreadHelper;

import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Orchestrates trip history filtering, manual trip logging, GPS sample retrieval, and distance correction. */
public class TripTrackingController {
    public static final String SOURCE_MANUAL_GPS = TripRepository.SOURCE_MANUAL_GPS;

    private final MockDataProvider fallbackRepo = MockDataProvider.getInstance();

    public void ensureInitialized(Context context) {
        if (context != null) {
            RepositoryProvider.init(context.getApplicationContext());
        }
    }

    public List<Trip> getTrips(long vehicleId, String filterPeriod) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getTrips().getTripsForVehicleSync(vehicleId, filterPeriod);
        }
        List<Trip> all = fallbackRepo.getTripsForVehicle(vehicleId);
        long[] range = TripRepository.resolveFilterRangeMillis(filterPeriod, LocalDateTime.now());
        if (range == null) {
            return all;
        }
        List<Trip> filtered = new ArrayList<>();
        for (Trip t : all) {
            if (t.getStartedAt() != null) {
                long ms = t.getStartedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                if (ms >= range[0] && ms <= range[1]) {
                    filtered.add(t);
                }
            } else if ("Today".equalsIgnoreCase(filterPeriod) && "Today".equals(t.getFilterBucket())) {
                filtered.add(t);
            }
        }
        return filtered;
    }

    public void getTripHistoryBundleAsync(String filterPeriod, ResultCallback<TripHistoryBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle active = fallbackRepo.getActiveVehicle();
            List<Trip> list = active == null ? Collections.emptyList()
                    : getTrips(active.getVehicleId(), filterPeriod);
            if (callback != null) callback.onResult(new TripHistoryBundle(active, list));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle active = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            List<Trip> list = active == null ? Collections.emptyList()
                    : RepositoryProvider.get().getTrips().getTripsForVehicleSync(active.getVehicleId(), filterPeriod);
            Map<Long, List<LocationSample>> samplesMap = new HashMap<>();
            for (Trip t : list) {
                samplesMap.put(t.getTripId(),
                        RepositoryProvider.get().getTrips().getAcceptedSamplesForTripSync(t.getTripId()));
            }
            TripHistoryBundle bundle = new TripHistoryBundle(active, list, samplesMap);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void getTripDetailBundleAsync(long tripId, ResultCallback<TripDetailBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Trip t = fallbackRepo.getTripById(tripId);
            if (callback != null) callback.onResult(new TripDetailBundle(t, Collections.emptyList()));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Trip t = RepositoryProvider.get().getTrips().getTripByIdSync(tripId);
            List<LocationSample> samples = t == null ? Collections.emptyList()
                    : RepositoryProvider.get().getTrips().getAcceptedSamplesForTripSync(tripId);
            Vehicle tripVehicle = null;
            List<Vehicle> otherNonArchived = new ArrayList<>();
            if (t != null) {
                Map<Long, Vehicle> byId = RepositoryProvider.get().getVehicles().getAllVehiclesIncludingArchivedMapSync();
                tripVehicle = byId.get(t.getVehicleId());
                for (Vehicle candidate : RepositoryProvider.get().getVehicles().getGarageVehiclesSync()) {
                    if (candidate.getVehicleId() != t.getVehicleId()) {
                        otherNonArchived.add(candidate);
                    }
                }
            }
            TripDetailBundle bundle = new TripDetailBundle(t, samples, tripVehicle, otherNonArchived);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void getTripConfirmationBundleAsync(long tripId, ResultCallback<TripConfirmationBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) {
                callback.onResult(new TripConfirmationBundle(
                        null, Collections.emptyList(), VehicleAssociationPolicy.VehicleResolutionResult.notFound(-1L)));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Trip trip = RepositoryProvider.get().getTrips().getTripByIdSync(tripId);
            List<Vehicle> nonArchived = RepositoryProvider.get().getVehicles().getGarageVehiclesSync();
            VehicleAssociationPolicy.VehicleResolutionResult suggestedRes = trip != null
                    ? RepositoryProvider.get().getVehicles().resolveVehicleExplicitlySync(trip.getVehicleId())
                    : VehicleAssociationPolicy.VehicleResolutionResult.notFound(-1L);
            TripConfirmationBundle bundle = new TripConfirmationBundle(trip, nonArchived, suggestedRes);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void getPendingTripsAsync(ResultCallback<List<Trip>> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(Collections.emptyList());
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            List<Trip> list = RepositoryProvider.get().getTrips().getAllPendingTripsSync();
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(list));
        });
    }

    public void getPendingTripsBundleAsync(ResultCallback<PendingTripsBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) {
                callback.onResult(new PendingTripsBundle(
                        Collections.emptyList(), Collections.emptyList(), Collections.emptyMap()));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            List<Trip> pending = RepositoryProvider.get().getTrips().getAllPendingTripsSync();
            List<Vehicle> nonArchived = RepositoryProvider.get().getVehicles().getGarageVehiclesSync();
            Map<Long, Vehicle> allById = RepositoryProvider.get().getVehicles().getAllVehiclesIncludingArchivedMapSync();
            PendingTripsBundle bundle = new PendingTripsBundle(pending, nonArchived, allById);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void confirmPendingTripAsync(long tripId, ResultCallback<Trip> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(null);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Trip confirmed = RepositoryProvider.get().getTrips().confirmPendingTripSync(tripId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(confirmed));
        });
    }

    public void confirmPendingTripForVehicleAsync(long tripId, long selectedVehicleId,
                                                  ResultCallback<TripRepository.TripConfirmationResult> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) {
                callback.onResult(new TripRepository.TripConfirmationResult(
                        false, "Database not initialized",
                        VehicleAssociationPolicy.VehicleValidationStatus.USER_SELECTION_REQUIRED, null));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            TripRepository.TripConfirmationResult res =
                    RepositoryProvider.get().getTrips().confirmPendingTripForVehicleSync(tripId, selectedVehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(res));
        });
    }

    public void reassignTripVehicleAsync(long tripId, long newVehicleId,
                                         ResultCallback<TripRepository.TripReassignmentResult> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) {
                callback.onResult(new TripRepository.TripReassignmentResult(false, "Database not initialized", null));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            TripRepository.TripReassignmentResult res =
                    RepositoryProvider.get().getTrips().reassignTripVehicleSync(tripId, newVehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(res));
        });
    }

    public void discardPendingTripAsync(long tripId, ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(false);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getTrips().discardCandidateTripSync(tripId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    public void deleteTripAsync(long tripId, ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(false);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getTrips().deleteTripSync(tripId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    public void addManualTripAsync(long vehicleId, double distanceKm, String startLabel,
                                   String endLabel, long durationMinutes,
                                   ResultCallback<Trip> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(null);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Trip created = RepositoryProvider.get().getTrips().addManualTripSync(
                    vehicleId, distanceKm, startLabel, endLabel, durationMinutes);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(created));
        });
    }

    public void correctTripDistanceAsync(long tripId, double newDistanceKm, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) {
            Trip t = fallbackRepo.getTripById(tripId);
            correctTripDistance(t, newDistanceKm);
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getTrips().correctTripDistanceSync(tripId, newDistanceKm);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public Trip getTripById(long tripId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getTrips().getTripByIdSync(tripId)
                : fallbackRepo.getTripById(tripId);
    }

    public double computeTotalDistance(List<Trip> list) {
        double total = 0.0;
        for (Trip t : list) total += t.getDistanceKm();
        return total;
    }

    public void correctTripDistance(Trip trip, double newDistanceKm) {
        if (trip == null || newDistanceKm < 0) return;
        double delta = newDistanceKm - trip.getDistanceKm();
        trip.setDistanceKm(newDistanceKm);
        trip.setSourceLabel("Manually Corrected");
        Vehicle v = fallbackRepo.getVehicleById(trip.getVehicleId());
        if (v != null) {
            v.updateOdometer(Math.max(0, v.getCurrentOdometerKm() + delta));
            v.setTrackedDistanceKm(Math.max(0, v.getTrackedDistanceKm() + delta));
            fallbackRepo.refreshMaintenanceStatuses(v);
        }
    }

    public static class TripHistoryBundle {
        public final Vehicle activeVehicle;
        public final List<Trip> trips;
        public final Map<Long, List<LocationSample>> samplesByTripId;

        public TripHistoryBundle(Vehicle activeVehicle, List<Trip> trips) {
            this(activeVehicle, trips, Collections.emptyMap());
        }

        public TripHistoryBundle(Vehicle activeVehicle, List<Trip> trips,
                                 Map<Long, List<LocationSample>> samplesByTripId) {
            this.activeVehicle = activeVehicle;
            this.trips = trips;
            this.samplesByTripId = samplesByTripId != null ? samplesByTripId : Collections.emptyMap();
        }
    }

    public static class TripDetailBundle {
        public final Trip trip;
        public final List<LocationSample> samples;
        public final Vehicle tripVehicle;
        public final List<Vehicle> otherNonArchivedVehicles;

        public TripDetailBundle(Trip trip, List<LocationSample> samples) {
            this(trip, samples, null, Collections.emptyList());
        }

        public TripDetailBundle(Trip trip, List<LocationSample> samples,
                                Vehicle tripVehicle, List<Vehicle> otherNonArchivedVehicles) {
            this.trip = trip;
            this.samples = samples;
            this.tripVehicle = tripVehicle;
            this.otherNonArchivedVehicles = otherNonArchivedVehicles != null
                    ? otherNonArchivedVehicles : Collections.emptyList();
        }
    }

    public static class PendingTripsBundle {
        public final List<Trip> pendingTrips;
        public final List<Vehicle> nonArchivedVehicles;
        public final Map<Long, Vehicle> allVehiclesById;

        public PendingTripsBundle(List<Trip> pendingTrips, List<Vehicle> nonArchivedVehicles,
                                  Map<Long, Vehicle> allVehiclesById) {
            this.pendingTrips = pendingTrips != null ? pendingTrips : Collections.emptyList();
            this.nonArchivedVehicles = nonArchivedVehicles != null ? nonArchivedVehicles : Collections.emptyList();
            this.allVehiclesById = allVehiclesById != null ? allVehiclesById : Collections.emptyMap();
        }
    }

    public static class TripConfirmationBundle {
        public final Trip trip;
        public final List<Vehicle> nonArchivedVehicles;
        public final VehicleAssociationPolicy.VehicleResolutionResult suggestedResolution;

        public TripConfirmationBundle(Trip trip,
                                      List<Vehicle> nonArchivedVehicles,
                                      VehicleAssociationPolicy.VehicleResolutionResult suggestedResolution) {
            this.trip = trip;
            this.nonArchivedVehicles = nonArchivedVehicles != null ? nonArchivedVehicles : Collections.emptyList();
            this.suggestedResolution = suggestedResolution;
        }
    }
}
