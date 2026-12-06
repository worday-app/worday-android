package com.wordayapp.worday.network.api

import com.wordayapp.worday.network.model.GeminiRequest
import com.wordayapp.worday.network.model.GeminiResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Header

interface GeminiApiService {

    @POST("v1beta/models/gemini-1.5-flash:generateContent")
    suspend fun generateContent(
        // Anahtar URL'de değil başlıkta: URL'ler proxy/sunucu/crash loglarına düşer.
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GeminiRequest
    ): Response<GeminiResponse>
}