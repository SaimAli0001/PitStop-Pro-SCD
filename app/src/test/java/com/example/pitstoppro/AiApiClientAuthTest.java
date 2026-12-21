package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.pitstoppro.data.remote.AiApiClient;
import com.example.pitstoppro.data.remote.AiApiService;
import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.data.remote.AiDiagnoseResponseDto;

import org.junit.Test;

import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Verifies debug HTTPS backend configuration and Bearer authorization interceptor on AiApiClient. */
public class AiApiClientAuthTest {

    @Test
    public void debugBuildConfigUsesHttpsUrlAndNonBlankToken() {
        assertNotNull(BuildConfig.AI_BACKEND_BASE_URL);
        assertTrue(BuildConfig.AI_BACKEND_BASE_URL.startsWith("https://"));
        assertTrue(BuildConfig.AI_BACKEND_BASE_URL.endsWith("/"));
        URI uri = URI.create(BuildConfig.AI_BACKEND_BASE_URL);
        assertNotNull(uri.getHost());
        assertFalse(uri.getHost().trim().isEmpty());
        assertFalse(BuildConfig.AI_BACKEND_BASE_URL.contains("192.168.1.6"));
        assertNotNull(BuildConfig.AI_BACKEND_ACCESS_TOKEN);
        assertFalse(BuildConfig.AI_BACKEND_ACCESS_TOKEN.trim().isEmpty());
    }

    @Test
    public void createServiceWithTokenAttachesBearerHeaderAndPreservesEndpoints() throws Exception {
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();

        OkHttpClient client = AiApiClient.createHttpClient("sample-dev-token").newBuilder()
                .addInterceptor(chain -> {
                    Request req = chain.request();
                    capturedAuth.set(req.header("Authorization"));
                    capturedPath.set(req.url().encodedPath());
                    String json = req.url().encodedPath().endsWith("/health")
                            ? "{\"status\":\"ok\",\"provider\":\"cohere\",\"configured\":true}"
                            : "{\"urgencyLabel\":\"Low\",\"possibleCauses\":[\"Test\"],"
                              + "\"basicInspection\":\"Inspect\",\"safetyWarning\":\"Note\","
                              + "\"response\":\"OK\",\"providerName\":\"cohere\",\"status\":\"COMPLETED\"}";
                    return new Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(json, MediaType.get("application/json")))
                            .build();
                })
                .build();

        AiApiService service = AiApiClient.createService("https://ci.example.invalid/", client);

        retrofit2.Response<AiDiagnoseResponseDto.HealthResponseDto> health = service.getHealth().execute();
        assertTrue(health.isSuccessful());
        assertEquals("Bearer sample-dev-token", capturedAuth.get());
        assertEquals("/health", capturedPath.get());

        AiDiagnoseRequestDto.VehicleContextDto ctx = new AiDiagnoseRequestDto.VehicleContextDto();
        ctx.make = "Honda";
        ctx.model = "Civic";
        ctx.modelYear = 2022;
        ctx.fuelType = "Petrol";
        ctx.bodyStyle = "Sedan";
        ctx.engineCapacity = "1500cc";
        ctx.estimatedOdometerKm = 45000.0;
        ctx.averageFuelEconomyKmL = 14.5;
        ctx.fuelCyclesCount = 5;
        ctx.maintenanceSummary = "None";
        ctx.recentFuelSummary = "Recent fills ok";
        retrofit2.Response<AiDiagnoseResponseDto> diag = service.diagnose(
                new AiDiagnoseRequestDto("Idle check", ctx)).execute();
        assertTrue(diag.isSuccessful());
        assertEquals("Bearer sample-dev-token", capturedAuth.get());
        assertEquals("/api/v1/assistant/diagnose", capturedPath.get());
        assertEquals("COMPLETED", diag.body().status);
    }

    @Test
    public void createServiceWithoutTokenOmitsAuthorizationHeader() throws Exception {
        AtomicReference<String> capturedAuth = new AtomicReference<>("UNSET");

        OkHttpClient client = AiApiClient.createHttpClient("").newBuilder()
                .addInterceptor(chain -> {
                    Request req = chain.request();
                    capturedAuth.set(req.header("Authorization"));
                    return new Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(
                                    "{\"status\":\"ok\",\"provider\":\"cohere\",\"configured\":true}",
                                    MediaType.get("application/json")))
                            .build();
                })
                .build();

        AiApiService service = AiApiClient.createService("https://ci.example.invalid/", client);
        retrofit2.Response<AiDiagnoseResponseDto.HealthResponseDto> health = service.getHealth().execute();
        assertTrue(health.isSuccessful());
        assertNull(capturedAuth.get());
    }
}
