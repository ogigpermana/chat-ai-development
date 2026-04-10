package com.igoy86.ollamachat.repository

import com.google.gson.Gson
import com.igoy86.ollamachat.data.local.dao.ChatDao
import com.igoy86.ollamachat.data.local.entity.ChatMessage
import com.igoy86.ollamachat.data.remote.api.OllamaApi
import com.igoy86.ollamachat.data.remote.api.OllamaRequest
import com.igoy86.ollamachat.data.remote.api.OllamaStreamChunk
import com.igoy86.ollamachat.domain.model.Message
import com.igoy86.ollamachat.utils.DebugLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ChatRepository(
    private val chatDao: ChatDao,
    private val ollamaApi: OllamaApi
) {

    private val gson = Gson()

    val messages: Flow<List<Message>> = chatDao.getAllMessages().map { list ->
        list.map { entity ->
            Message(
                id = entity.id,
                content = entity.content,
                isUser = entity.isUser,
                timestamp = entity.timestamp
            )
        }
    }

    suspend fun sendMessage(userInput: String): Result<Unit> {
        DebugLogger.log("Repository", "Sending: $userInput")

        chatDao.insertMessage(ChatMessage(content = userInput, isUser = true))

        val aiMessageId = chatDao.insertMessage(
            ChatMessage(content = "", isUser = false)
        )

        return try {
            val response = ollamaApi.generate(OllamaRequest(prompt = userInput))
            val body = response.body() ?: return Result.failure(Exception("Empty response"))

            val accumulated = StringBuilder()
            var chunkCount = 0

            withContext(Dispatchers.IO) {
                body.byteStream().bufferedReader().use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (trimmed.isEmpty()) continue

                        try {
                            val chunk = gson.fromJson(trimmed, OllamaStreamChunk::class.java)
                            if (chunk.response.isNotEmpty()) {
                                accumulated.append(chunk.response)
                                chunkCount++
                                // Update DB setiap 5 chunk atau kalau done
                                if (chunkCount % 5 == 0 || chunk.done) {
                                    chatDao.updateContent(aiMessageId, accumulated.toString())
                                }
                            }
                            if (chunk.done) {
                                // Pastikan final content tersimpan
                                chatDao.updateContent(aiMessageId, accumulated.toString())
                                break
                            }
                        } catch (e: Exception) {
                            DebugLogger.log("Repository", "Chunk parse error: ${e.message}")
                        }
                    }
                }
            }

            DebugLogger.log("Repository", "Streaming done: ${accumulated.length} chars")
            Result.success(Unit)

        } catch (e: Exception) {
           DebugLogger.log("Repository", "ERROR: ${e.message}\n${e.stackTraceToString()}")
           val friendlyMessage = when {
                    e.message?.contains("unexpected end of stream") == true -> "Koneksi ke Ollama terputus. Pastikan Ollama sedang berjalan."
                    e.message?.contains("failed to connect") == true -> "Tidak bisa terhubung ke Ollama. Cek apakah server sudah aktif."
                    e.message?.contains("timeout") == true -> "Waktu habis. Ollama terlalu lama merespons."
                    e.message?.contains("refused") == true -> "Koneksi ditolak. Pastikan Ollama berjalan di port 11434."
                    else -> "Terjadi kesalahan. Coba lagi beberapa saat."
            }
            chatDao.updateContent(aiMessageId, "⚠️ $friendlyMessage")
            Result.failure(e)
        }
    }

    suspend fun clearHistory() {
        chatDao.clearAll()
    }
}
