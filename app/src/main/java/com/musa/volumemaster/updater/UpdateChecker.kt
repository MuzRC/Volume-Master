package com.musa.volumemaster.updater

import com.musa.volumemaster.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {

    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/MuzRC/Volume-Master/main/version.json"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    sealed interface CheckResult {
        data class UpdateFound(val release: UpdateReleaseInfo) : CheckResult
        data class AlreadyLatest(val currentVersion: String, val currentCode: Int) : CheckResult
        data class Failure(val message: String) : CheckResult
    }

    fun checkLatestVersion(): CheckResult {
        var connection: HttpURLConnection? = null
        return try {
            val urlWithBust = "$VERSION_JSON_URL?t=${System.currentTimeMillis()}"
            connection = (URL(urlWithBust).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Accept", "application/json")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return CheckResult.Failure(
                    "Fail version.json belum ditemui di GitHub. Jalankan build release pertama dahulu."
                )
            }
            if (code !in 200..299) {
                return CheckResult.Failure("Pelayan GitHub memulangkan kod ralat HTTP $code.")
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)

            val remoteCode = json.optInt("versionCode", 0)
            val remoteName = json.optString("versionName")
                .ifBlank { json.optString("latestVersion") }
                .trim()
            val apkUrl = json.optString("apkUrl")
                .ifBlank { json.optString("downloadUrl") }
                .trim()
            val fileName = json.optString("fileName")
                .ifBlank { "VolumeMaster-v${remoteName.ifBlank { "latest" }}.apk" }
                .trim()
            val sizeBytes = json.optLong("size", -1L)
            val sha256 = json.optString("sha256", "").trim().lowercase()
            val releaseNotes = json.optString("releaseNotes", "").trim()
            val updatedAt = json.optString("updatedAt", "").trim()

            if (apkUrl.isBlank() || !apkUrl.startsWith("https://")) {
                return CheckResult.Failure("Pautan muat turun APK dalam version.json tidak sah.")
            }

            val release = UpdateReleaseInfo(
                versionCode = remoteCode,
                versionName = remoteName.ifBlank { "1.0.$remoteCode" },
                fileName = fileName,
                apkUrl = apkUrl,
                sizeBytes = sizeBytes,
                sha256 = sha256,
                releaseNotes = releaseNotes,
                updatedAt = updatedAt
            )

            val isNewer = when {
                remoteCode > 0 && remoteCode != BuildConfig.VERSION_CODE ->
                    remoteCode > BuildConfig.VERSION_CODE
                else -> compareVersionNames(release.versionName, BuildConfig.VERSION_NAME) > 0
            }

            if (isNewer) {
                CheckResult.UpdateFound(release)
            } else {
                CheckResult.AlreadyLatest(
                    currentVersion = BuildConfig.VERSION_NAME,
                    currentCode = BuildConfig.VERSION_CODE
                )
            }
        } catch (_: IOException) {
            CheckResult.Failure("Gagal berhubung dengan GitHub. Semak sambungan internet anda.")
        } catch (e: Exception) {
            CheckResult.Failure("Gagal membaca maklumat kemaskini: ${e.localizedMessage ?: "ralat tidak diketahui"}")
        } finally {
            connection?.disconnect()
        }
    }

    private fun compareVersionNames(remote: String, local: String): Int {
        val remoteParts = remote.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val localParts = local.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
