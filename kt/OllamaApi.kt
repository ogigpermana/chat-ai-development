package com.igoy86.ollamachat.data.remote.api

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Streaming

data class OllamaRequest(
    // val model: String = "qwen-manual:latest",
        val model: String = "deepseek-r1:latest",
    val prompt: String,
    val stream: Boolean = true
)

data class OllamaStreamChunk(
    val response: String = "",
    val done: Boolean = false
)

interface OllamaApi {

    @Streaming
    @POST("api/generate")
    suspend fun generate(@Body request: OllamaRequest): Response<ResponseBody>
}
