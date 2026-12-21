package com.example.pitstoppro.data.remote;

import com.google.gson.annotations.SerializedName;

/** Request DTO matching FastAPI backend DiagnoseRequest schema (vehicle context excludes PII &amp; GPS). */
public class AiDiagnoseRequestDto {
    @SerializedName("question")
    public String question;

    @SerializedName("vehicle_context")
    public VehicleContextDto vehicleContext;

    /** Creates an empty request DTO for deserialization or field-by-field population. */
    public AiDiagnoseRequestDto() {}

    /**
     * Creates a diagnostic request DTO with the user's question and sanitized vehicle context.
     *
     * @param question diagnostic question text
     * @param vehicleContext non-PII active vehicle summary sent to the backend
     */
    public AiDiagnoseRequestDto(String question, VehicleContextDto vehicleContext) {
        this.question = question;
        this.vehicleContext = vehicleContext;
    }

    /** Sanitized active-vehicle context sent to the FastAPI AI backend (excludes PII and GPS coordinates). */
    public static class VehicleContextDto {
        @SerializedName("make")
        public String make;

        @SerializedName("model")
        public String model;

        @SerializedName("model_year")
        public int modelYear;

        @SerializedName("fuel_type")
        public String fuelType;

        @SerializedName("body_style")
        public String bodyStyle;

        @SerializedName("engine_capacity")
        public String engineCapacity;

        @SerializedName("estimated_odometer_km")
        public Double estimatedOdometerKm;

        @SerializedName("average_fuel_economy_km_l")
        public Double averageFuelEconomyKmL;

        @SerializedName("fuel_cycles_count")
        public Integer fuelCyclesCount;

        @SerializedName("maintenance_summary")
        public String maintenanceSummary;

        @SerializedName("recent_fuel_summary")
        public String recentFuelSummary;
    }
}
