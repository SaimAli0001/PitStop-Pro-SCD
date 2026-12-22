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

    /**
     * Creates a non-archived vehicle initialized with zeroed fuel/trip aggregates and
     * {@link MaintenanceStatus#NOT_CONFIGURED} status.
     *
     * @param vehicleId vehicle identifier
     * @param make manufacturer name
     * @param model model name
     * @param modelYear model year
     * @param registrationNo registration plate text; trimmed or defaulted to {@code ""} if {@code null}
     * @param fuelType vehicle fuel type label
     * @param engineCapacity engine capacity text; trimmed or defaulted to {@code ""} if {@code null}
     * @param bodyStyle body style description
     * @param startingOdometerKm initial baseline odometer reading (km)
     * @param currentOdometerKm current estimated odometer reading (km)
     * @param photoPath optional local vehicle photo path
     * @param active whether this vehicle is currently selected as active
     */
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

    /** Returns the display name formatted as {@code "<make> <model>"}. */
    public String getDisplayName() {
        return make + " " + model;
    }

    /** Returns the display name formatted as {@code "<make> <model> (<modelYear>)"}. */
    public String getDisplayNameWithYear() {
        return make + " " + model + " (" + modelYear + ")";
    }

    /** Returns the vehicle identifier. */
    public long getVehicleId() { return vehicleId; }
    /** Returns the manufacturer name. */
    public String getMake() { return make; }
    /** Sets the manufacturer name. */
    public void setMake(String make) { this.make = make; }
    /** Returns the model name. */
    public String getModel() { return model; }
    /** Sets the model name. */
    public void setModel(String model) { this.model = model; }
    /** Returns the model year. */
    public int getModelYear() { return modelYear; }
    /** Sets the model year. */
    public void setModelYear(int modelYear) { this.modelYear = modelYear; }
    /** Returns the registration number. */
    public String getRegistrationNo() { return registrationNo; }
    /** Sets the registration number, trimming whitespace or defaulting {@code null} to {@code ""}. */
    public void setRegistrationNo(String registrationNo) { this.registrationNo = registrationNo == null ? "" : registrationNo.trim(); }
    /** Returns the fuel type label. */
    public String getFuelType() { return fuelType; }
    /** Sets the fuel type label. */
    public void setFuelType(String fuelType) { this.fuelType = fuelType; }
    /** Returns the engine capacity label. */
    public String getEngineCapacity() { return engineCapacity; }
    /** Sets the engine capacity label, trimming whitespace or defaulting {@code null} to {@code ""}. */
    public void setEngineCapacity(String engineCapacity) { this.engineCapacity = engineCapacity == null ? "" : engineCapacity.trim(); }
    /** Returns the body style label. */
    public String getBodyStyle() { return bodyStyle; }
    /** Sets the body style label. */
    public void setBodyStyle(String bodyStyle) { this.bodyStyle = bodyStyle; }
    /** Returns the starting odometer baseline in kilometres. */
    public double getStartingOdometerKm() { return startingOdometerKm; }
    /** Returns the current estimated odometer reading in kilometres. */
    public double getCurrentOdometerKm() { return currentOdometerKm; }
    /** Returns the accumulated tracked trip distance in kilometres. */
    public double getTrackedDistanceKm() { return trackedDistanceKm; }
    /** Sets the accumulated tracked trip distance in kilometres. */
    public void setTrackedDistanceKm(double trackedDistanceKm) { this.trackedDistanceKm = trackedDistanceKm; }
    /** Returns the calculated average fuel economy in km/L. */
    public double getFuelEconomyKmL() { return fuelEconomyKmL; }
    /** Sets the calculated average fuel economy in km/L. */
    public void setFuelEconomyKmL(double fuelEconomyKmL) { this.fuelEconomyKmL = fuelEconomyKmL; }
    /** Returns the number of completed full-tank fuel cycles. */
    public int getFuelCyclesCount() { return fuelCyclesCount; }
    /** Sets the number of completed full-tank fuel cycles. */
    public void setFuelCyclesCount(int fuelCyclesCount) { this.fuelCyclesCount = fuelCyclesCount; }
    /** Returns the monthly fuel expenditure summary in PKR. */
    public double getMonthlyFuelSpendPkr() { return monthlyFuelSpendPkr; }
    /** Sets the monthly fuel expenditure summary in PKR. */
    public void setMonthlyFuelSpendPkr(double monthlyFuelSpendPkr) { this.monthlyFuelSpendPkr = monthlyFuelSpendPkr; }
    /** Returns the monthly fuel volume summary in litres. */
    public double getMonthlyFuelLitres() { return monthlyFuelLitres; }
    /** Sets the monthly fuel volume summary in litres. */
    public void setMonthlyFuelLitres(double monthlyFuelLitres) { this.monthlyFuelLitres = monthlyFuelLitres; }
    /** Returns the cumulative fuel volume in litres. */
    public double getTotalFuelLitres() { return totalFuelLitres; }
    /** Sets the cumulative fuel volume in litres. */
    public void setTotalFuelLitres(double totalFuelLitres) { this.totalFuelLitres = totalFuelLitres; }
    /** Returns the cumulative fuel expenditure in PKR. */
    public double getTotalFuelSpendPkr() { return totalFuelSpendPkr; }
    /** Sets the cumulative fuel expenditure in PKR. */
    public void setTotalFuelSpendPkr(double totalFuelSpendPkr) { this.totalFuelSpendPkr = totalFuelSpendPkr; }
    /** Returns the display label indicating when tracking started. */
    public String getTrackedSinceLabel() { return trackedSinceLabel; }
    /** Returns the garage maintenance summary text. */
    public String getGarageStatusSummary() { return garageStatusSummary; }
    /** Sets the garage maintenance summary text. */
    public void setGarageStatusSummary(String garageStatusSummary) { this.garageStatusSummary = garageStatusSummary; }
    /** Returns the aggregate {@link MaintenanceStatus} displayed in the garage. */
    public MaintenanceStatus getGarageStatusType() { return garageStatusType; }
    /** Sets the aggregate {@link MaintenanceStatus} displayed in the garage. */
    public void setGarageStatusType(MaintenanceStatus garageStatusType) { this.garageStatusType = garageStatusType; }
    /** Returns the optional local vehicle photo path. */
    public String getPhotoPath() { return photoPath; }
    /** Sets the optional local vehicle photo path. */
    public void setPhotoPath(String photoPath) { this.photoPath = photoPath; }
    /** Returns whether this vehicle is currently selected as active. */
    public boolean isActive() { return active; }
    /** Sets whether this vehicle is currently selected as active. */
    public void setActive(boolean active) { this.active = active; }
    /** Returns whether this vehicle has been archived. */
    public boolean isArchived() { return archived; }
    /** Sets whether this vehicle has been archived. */
    public void setArchived(boolean archived) { this.archived = archived; }
}
