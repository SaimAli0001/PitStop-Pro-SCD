package com.example.pitstoppro.data.remote;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

/** Retrofit contract for PitStop Pro's Python FastAPI AI Care Assistant service. */
public interface AiApiService {
    @GET("health")
    Call<AiDiagnoseResponseDto.HealthResponseDto> getHealth();

    @POST("api/v1/assistant/diagnose")
    Call<AiDiagnoseResponseDto> diagnose(@Body AiDiagnoseRequestDto request);
}
