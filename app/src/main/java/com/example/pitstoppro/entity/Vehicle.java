package com.example.pitstoppro.entity;

/** Domain entity representing a user-managed vehicle and its session summary baseline. */
public class Vehicle {
    private long vehicleId;
    private String make;
    private String model;
    private int modelYear;
    private String registrationNo;
    private String fuelType;
    private String engineCapacity;
    private String bodyStyle;
    private double startingOdometerKm;
    private double currentOdometerKm;
    private double trackedDistanceKm;
    private double fuelEconomyKmL;
    private int fuelCyclesCount;
    private double monthlyFuelSpendPkr;
    private double monthlyFuelLitres;
    private double totalFuelLitres;
    private double totalFuelSpendPkr;
    private String trackedSinceLabel;
    private String garageStatusSummary;
    private MaintenanceStatus garageStatusType;
    private String photoPath;
    private boolean active;
    private boolean archived;

    public Vehicle(long vehicleId, String make, String model, int modelYear, String registrationNo,
                   String fuelType, String engineCapacity, String bodyStyle,
                   double startingOdometerKm, double currentOdometerKm, String photoPath, boolean active) {
        this.vehicleId = vehicleId;
        this.make = make;
        this.model = model;
        this.modelYear = modelYear;
        this.registrationNo = registrationNo == null ? "" : registrationNo.trim();
        this.fuelType = fuelType;
        this.engineCapacity = engineCapacity == null ? "" : engineCapacity.trim();
        this.bodyStyle = bodyStyle;
        this.startingOdometerKm = startingOdometerKm;
        this.currentOdometerKm = currentOdometerKm;
        this.trackedDistanceKm = 0.0;
        this.fuelEconomyKmL = 0.0;
        this.fuelCyclesCount = 0;
        this.monthlyFuelSpendPkr = 0.0;
        this.monthlyFuelLitres = 0.0;
        this.totalFuelLitres = 0.0;
        this.totalFuelSpendPkr = 0.0;
        this.trackedSinceLabel = "No trips recorded yet";
        this.garageStatusSummary = "No schedule configured";
        this.garageStatusType = MaintenanceStatus.NOT_CONFIGURED;
        this.photoPath = photoPath;
        this.active = active;
        this.archived = false;
    }

    /**
     * Updates the estimated current odometer when {@code km} is finite and non-negative.
     *
     * @param km candidate odometer reading in kilometres
     * @return {@code true} if the odometer was updated; {@code false} for negative or non-finite values
     */
    public boolean updateOdometer(double km) {
        if (!Double.isFinite(km) || km < 0) return false;
        this.currentOdometerKm = km;
        return true;
    }

    /** Returns non-negative distance travelled since the starting odometer baseline (km). */
    public double totalDistanceKm() {
        return Math.max(0.0, currentOdometerKm - startingOdometerKm);
    }

    public String getDisplayName() {
        return make + " " + model;
    }

    public String getDisplayNameWithYear() {
        return make + " " + model + " (" + modelYear + ")";
    }

    public long getVehicleId() { return vehicleId; }
    public String getMake() { return make; }
    public void setMake(String make) { this.make = make; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getModelYear() { return modelYear; }
    public void setModelYear(int modelYear) { this.modelYear = modelYear; }
    public String getRegistrationNo() { return registrationNo; }
    public void setRegistrationNo(String registrationNo) { this.registrationNo = registrationNo == null ? "" : registrationNo.trim(); }
    public String getFuelType() { return fuelType; }
    public void setFuelType(String fuelType) { this.fuelType = fuelType; }
    public String getEngineCapacity() { return engineCapacity; }
    public void setEngineCapacity(String engineCapacity) { this.engineCapacity = engineCapacity == null ? "" : engineCapacity.trim(); }
    public String getBodyStyle() { return bodyStyle; }
    public void setBodyStyle(String bodyStyle) { this.bodyStyle = bodyStyle; }
    public double getStartingOdometerKm() { return startingOdometerKm; }
    public double getCurrentOdometerKm() { return currentOdometerKm; }
    public double getTrackedDistanceKm() { return trackedDistanceKm; }
    public void setTrackedDistanceKm(double trackedDistanceKm) { this.trackedDistanceKm = trackedDistanceKm; }
    public double getFuelEconomyKmL() { return fuelEconomyKmL; }
    public void setFuelEconomyKmL(double fuelEconomyKmL) { this.fuelEconomyKmL = fuelEconomyKmL; }
    public int getFuelCyclesCount() { return fuelCyclesCount; }
    public void setFuelCyclesCount(int fuelCyclesCount) { this.fuelCyclesCount = fuelCyclesCount; }
    public double getMonthlyFuelSpendPkr() { return monthlyFuelSpendPkr; }
    public void setMonthlyFuelSpendPkr(double monthlyFuelSpendPkr) { this.monthlyFuelSpendPkr = monthlyFuelSpendPkr; }
    public double getMonthlyFuelLitres() { return monthlyFuelLitres; }
    public void setMonthlyFuelLitres(double monthlyFuelLitres) { this.monthlyFuelLitres = monthlyFuelLitres; }
    public double getTotalFuelLitres() { return totalFuelLitres; }
    public void setTotalFuelLitres(double totalFuelLitres) { this.totalFuelLitres = totalFuelLitres; }
    public double getTotalFuelSpendPkr() { return totalFuelSpendPkr; }
    public void setTotalFuelSpendPkr(double totalFuelSpendPkr) { this.totalFuelSpendPkr = totalFuelSpendPkr; }
    public String getTrackedSinceLabel() { return trackedSinceLabel; }
    public String getGarageStatusSummary() { return garageStatusSummary; }
    public void setGarageStatusSummary(String garageStatusSummary) { this.garageStatusSummary = garageStatusSummary; }
    public MaintenanceStatus getGarageStatusType() { return garageStatusType; }
    public void setGarageStatusType(MaintenanceStatus garageStatusType) { this.garageStatusType = garageStatusType; }
    public String getPhotoPath() { return photoPath; }
    public void setPhotoPath(String photoPath) { this.photoPath = photoPath; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isArchived() { return archived; }
    public void setArchived(boolean archived) { this.archived = archived; }
}
