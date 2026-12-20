package com.example.pitstoppro.data.remote;

import androidx.annotation.VisibleForTesting;

import com.example.pitstoppro.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Singleton Retrofit client configured from BuildConfig.AI_BACKEND_BASE_URL and BuildConfig.AI_BACKEND_ACCESS_TOKEN. */
public final class AiApiClient {
    private static volatile AiApiService service;

    private AiApiClient() {}

    public static AiApiService getService() {
        if (service == null) {
            synchronized (AiApiClient.class) {
                if (service == null) {
                    service = createService(
                            BuildConfig.AI_BACKEND_BASE_URL,
                            BuildConfig.AI_BACKEND_ACCESS_TOKEN);
                }
            }
        }
        return service;
    }

    @VisibleForTesting
    public static void setServiceForTesting(AiApiService testService) {
        synchronized (AiApiClient.class) {
            service = testService;
        }
    }

    public static AiApiService createService(String baseUrl) {
        return createService(baseUrl, "");
    }

    public static AiApiService createService(String baseUrl, String accessToken) {
        return createService(baseUrl, createHttpClient(accessToken));
    }

    @VisibleForTesting
    public static OkHttpClient createHttpClient(String accessToken) {
        final String trimmedToken = accessToken == null ? "" : accessToken.trim();
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS);

        if (!trimmedToken.isEmpty()) {
            builder.addInterceptor(chain -> {
                Request original = chain.request();
                Request authed = original.newBuilder()
                        .header("Authorization", "Bearer " + trimmedToken)
                        .build();
                return chain.proceed(authed);
            });
        }
        return builder.build();
    }

    @VisibleForTesting
    public static AiApiService createService(String baseUrl, OkHttpClient client) {
        String normalized = (baseUrl == null || baseUrl.trim().isEmpty())
                ? "http://10.0.2.2:8000/"
                : (baseUrl.endsWith("/") ? baseUrl : baseUrl + "/");
        return new Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(AiApiService.class);
    }
}
