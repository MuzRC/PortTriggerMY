package com.muzrc.porttriggermy.core.updater

import com.muzrc.porttriggermy.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class UpdateAvailable(
        val latestVersion: String,
        val versionCode: Int,
        val releaseNotes: String,
        val downloadUrl: String
    ) : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Menyemak fail version.json secara ringan terus dari repositori GitHub MuzRC/PortTriggerMY.
 */
object UpdateChecker {

    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/MuzRC/PortTriggerMY/main/version.json"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(VERSION_JSON_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("HTTP $code")
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)

            val latestVersion = json.optString("latestVersion", "").trim()
            val remoteCode = json.optInt("versionCode", 0)
            val releaseNotes = json.optString("releaseNotes", "").trim()
            val downloadUrl = json.optString("downloadUrl", "").trim()

            if (latestVersion.isEmpty() || remoteCode <= 0) {
                return@withContext UpdateCheckResult.Error("Format version.json tidak sah.")
            }

            if (remoteCode > BuildConfig.VERSION_CODE) {
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = latestVersion,
                    versionCode = remoteCode,
                    releaseNotes = releaseNotes,
                    downloadUrl = downloadUrl
                )
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }
}
