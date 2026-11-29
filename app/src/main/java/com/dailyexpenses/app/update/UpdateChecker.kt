package com.dailyexpenses.app.update

import com.dailyexpenses.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Contents of update.json published with each GitHub Release. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String?,
    val notes: String,
)

object UpdateChecker {

    /** Returns the published update if it is newer than the installed version, else null. */
    suspend fun checkForUpdate(): UpdateInfo? =
        fetchLatest()?.takeIf { it.versionCode > BuildConfig.VERSION_CODE }

    private suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(BuildConfig.UPDATE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Accept", "application/json")
        }
        try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_OK -> parse(conn.inputStream.bufferedReader().use { it.readText() })
                HttpURLConnection.HTTP_NOT_FOUND -> null // nothing released yet
                else -> throw IOException("Update server returned HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: String): UpdateInfo {
        val o = JSONObject(json)
        val url = o.getString("apkUrl")
        // Only accept downloads from GitHub over HTTPS.
        require(url.startsWith("https://github.com/")) { "Unexpected download location" }
        return UpdateInfo(
            versionCode = o.getInt("versionCode"),
            versionName = o.getString("versionName"),
            apkUrl = url,
            sha256 = o.optString("sha256").takeIf { it.length == 64 },
            notes = o.optString("notes").trim(),
        )
    }
}
