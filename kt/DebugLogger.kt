package com.igoy86.ollamachat.utils

import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DebugLogger {

    private const val FILE_NAME = "ollama_debug.txt"

    private fun getLogFile(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS
        )
        return File(downloads, FILE_NAME)
    }

    fun log(tag: String, message: String) {
        try {
            val timestamp = SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss",
                Locale.getDefault()
            ).format(Date())

            val logLine = "[$timestamp] $tag: $message\n"

            Log.d(tag, message)

            FileWriter(getLogFile(), true).use { writer ->
                writer.write(logLine)
            }
        } catch (e: Exception) {
            Log.e("DebugLogger", "Failed to write log: ${e.message}")
        }
    }

    fun clear() {
        try {
            getLogFile().writeText("")
        } catch (e: Exception) {
            Log.e("DebugLogger", "Failed to clear log: ${e.message}")
        }
    }
}
