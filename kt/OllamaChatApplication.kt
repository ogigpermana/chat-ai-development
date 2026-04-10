package com.igoy86.ollamachat

import android.app.Application
import com.igoy86.ollamachat.data.local.ChatDatabase
import com.igoy86.ollamachat.data.remote.api.OllamaApi
import com.igoy86.ollamachat.repository.ChatRepository
import com.igoy86.ollamachat.utils.DebugLogger
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class OllamaChatApplication : Application() {

    lateinit var chatRepository: ChatRepository
        private set

    override fun onCreate() {
        super.onCreate()
        DebugLogger.log("App", "Application started")

        try {
            val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)  // 5 menit
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

            val retrofit = Retrofit.Builder()
                .baseUrl("http://localhost:11434/")
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()

            val ollamaApi = retrofit.create(OllamaApi::class.java)
            val database = ChatDatabase.getInstance(this)

            chatRepository = ChatRepository(
                chatDao = database.chatDao(),
                ollamaApi = ollamaApi
            )

            DebugLogger.log("App", "Init success")
        } catch (e: Exception) {
            DebugLogger.log("App", "Init FAILED: ${e.message}\n${e.stackTraceToString()}")
        }
    }
}
