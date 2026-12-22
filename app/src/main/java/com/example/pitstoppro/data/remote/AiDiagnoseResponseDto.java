package com.example.pitstoppro.data.remote;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;

/** Response DTOs matching FastAPI backend DiagnoseResponse and HealthResponse schemas. */
public class AiDiagnoseResponseDto {
    @SerializedName("urgencyLabel")
    public String urgencyLabel;

    @SerializedName("possibleCauses")
    public List<String> possibleCauses = Collections.emptyList();

    @SerializedName("basicInspection")
    public String basicInspection;

    @SerializedName("safetyWarning")
    public String safetyWarning;

    @SerializedName("response")
    public String response;

    @SerializedName("providerName")
    public String providerName;

    @SerializedName("status")
    public String status;

    /** Health-check response DTO returned by the FastAPI backend {@code /health} endpoint. */
    public static class HealthResponseDto {
        @SerializedName("status")
        public String status;

        @SerializedName("provider")
        public String provider;

        @SerializedName("configured")
        public boolean configured;
    }
}
