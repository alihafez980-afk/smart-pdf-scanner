package com.alihafezapps.smartpdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class AppUpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val releaseNotes: String = ""
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data object NetworkError : UpdateCheckResult()
}

/**
 * Direct-distribution-only update checker locked to alihafezapps.com and official GitHub releases.
 * Completely disabled (no-op) in Google Play builds (BuildConfig.IS_PLAY_STORE == true).
 */
object AppUpdateChecker {
    private const val REGISTRY_URL = "https://alihafezapps.com/assets/apps-registry.json"
    private const val FALLBACK_PAGE = "https://alihafezapps.com/apps/smart-pdf.html"
    private const val APP_ID = "smartpdf"
    private const val PREFS = "smartpdf_upd"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_DISMISSED = "dismissed_ver"
    private const val CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    fun isTrustedUpdateUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = (uri.host ?: "").lowercase()
        val path = uri.path ?: ""
        return when (host) {
            "alihafezapps.com", "www.alihafezapps.com" -> true
            "github.com" -> path.startsWith("/alihafez980-afk/ali-apps/releases/download/")
            else -> false
        }
    }

    fun isNewerVersion(remote: String, local: String): Boolean {
        val r = remote.trim().removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = local.trim().removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val n = maxOf(r.size, l.size)
        for (i in 0 until n) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    fun dismissVersion(ctx: Context, version: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DISMISSED, version).apply()
    }

    fun openDownloadUrl(ctx: Context, url: String) {
        val safeUrl = if (isTrustedUpdateUrl(url)) url else FALLBACK_PAGE
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    suspend fun checkForUpdateDetailed(ctx: Context, force: Boolean = false): UpdateCheckResult {
        if (BuildConfig.IS_PLAY_STORE) return UpdateCheckResult.UpToDate
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - sp.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            return UpdateCheckResult.UpToDate
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(REGISTRY_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext UpdateCheckResult.NetworkError
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(256_000) }
                    sp.edit().putLong(KEY_LAST_CHECK, now).apply()
                    val root = JsonObj.parse(body) ?: return@withContext UpdateCheckResult.NetworkError
                    val apps = root.optArr("apps") ?: return@withContext UpdateCheckResult.NetworkError
                    for (i in 0 until apps.length()) {
                        val a = apps.optObj(i) ?: continue
                        if (a.optString("id") == APP_ID) {
                            val ver = a.optString("version")
                            val dl = a.optString("downloadUrl")
                            val notes = a.optString("releaseNotesAr")
                            if (ver.isNotBlank() && isNewerVersion(ver, BuildConfig.VERSION_NAME)) {
                                if (!force && sp.getString(KEY_DISMISSED, null) == ver) {
                                    return@withContext UpdateCheckResult.UpToDate
                                }
                                val safeDl = if (isTrustedUpdateUrl(dl)) dl else FALLBACK_PAGE
                                return@withContext UpdateCheckResult.UpdateAvailable(AppUpdateInfo(ver, safeDl, notes))
                            }
                            return@withContext UpdateCheckResult.UpToDate
                        }
                    }
                    UpdateCheckResult.UpToDate
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { UpdateCheckResult.NetworkError }
        }
    }
}
