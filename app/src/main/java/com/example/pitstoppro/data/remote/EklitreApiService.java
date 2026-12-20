package com.example.pitstoppro.data.remote;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.GET;

/**
 * Retrofit endpoint for ek litre Pakistan fuel price v2 API (https://eklitre.pk/v2/latest).
 */
public interface EklitreApiService {
    @GET("v2/latest")
    Call<ResponseBody> getLatestPrices();
}
