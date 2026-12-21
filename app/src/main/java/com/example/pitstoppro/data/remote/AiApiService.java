package com.example.pitstoppro.data.remote;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

/** Retrofit contract for PitStop Pro's Python FastAPI AI Care Assistant service. */
public interface AiApiService {
    /** Calls {@code GET /health} to check AI backend availability. */
    @GET("health")
    Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth();

    /**
     * Calls {@code POST /api/v1/assistant/diagnose} with a diagnostic question and vehicle context.
     *
     * @param request sanitized diagnostic request payload
     * @return Retrofit call yielding the backend diagnostic response
     */
    @POST("api/v1/assistant/diagnose")
    Call<AiDiagnoseResponseDto> diagnose(@Body AiDiagnoseRequestDto request);
}
