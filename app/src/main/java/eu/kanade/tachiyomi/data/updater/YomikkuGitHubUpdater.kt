package eu.kanade.tachiyomi.data.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import eu.kanade.tachiyomi.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class YomikkuRelease(
    val version: String,
    val tagName: String,
    val notes: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
)

sealed class YomikkuUpdateState {
    data object Idle : YomikkuUpdateState()
    data class Available(val release: YomikkuRelease) : YomikkuUpdateState()
    data class Downloading(
        val release: YomikkuRelease,
        val progress: Float,
        val bytesRead: Long,
        val totalBytes: Long,
    ) : YomikkuUpdateState()
    data class Error(val message: String) : YomikkuUpdateState()
}

object YomikkuGitHubUpdater {
    private const val RELEASES_URL =
        "https://api.github.com/repos/TemporaryAcount/yomikku/releases/latest"
    private const val PREF_NAME = "yomikku_updater"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

    private val _state = MutableStateFlow<YomikkuUpdateState>(YomikkuUpdateState.Idle)
    val state: StateFlow<YomikkuUpdateState> = _state.asStateFlow()

    private val httpClient = OkHttpClient()

    suspend fun checkForUpdates(
        context: Context,
        force: Boolean = false,
    ): YomikkuRelease? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            return@withContext null
        }
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()

        try {
            val request = Request.Builder()
                .url(RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body.string()
                val json = JSONObject(bodyStr)
                val tagName = json.optString("tag_name").trim()
                val notes = json.optString("body").trim()
                val assets = json.optJSONArray("assets") ?: return@withContext null

                var apkUrl: String? = null
                var apkSize = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }

                if (apkUrl.isNullOrBlank() || tagName.isBlank()) return@withContext null

                val remoteVersion = tagName.removePrefix("v").removePrefix("V")
                val localVersion = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
                if (compareSemver(remoteVersion, localVersion) > 0) {
                    val release = YomikkuRelease(
                        version = remoteVersion,
                        tagName = tagName,
                        notes = notes.ifBlank { "Bug fixes and improvements." },
                        apkUrl = apkUrl,
                        apkSizeBytes = apkSize,
                    )
                    _state.value = YomikkuUpdateState.Available(release)
                    return@withContext release
                }
            }
        } catch (_: Throwable) {
            // Fail silently offline or on rate limits
        }
        null
    }

    suspend fun downloadAndInstall(
        context: Context,
        release: YomikkuRelease,
    ) = withContext(Dispatchers.IO) {
        try {
            _state.value = YomikkuUpdateState.Downloading(release, 0f, 0L, release.apkSizeBytes)
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "yomikku-update.apk")

            val request = Request.Builder().url(release.apkUrl).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    _state.value = YomikkuUpdateState.Error("Download failed (${response.code})")
                    return@withContext
                }
                val body = response.body
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                var bytesRead = 0L

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesRead += read
                            val progress = if (totalBytes > 0L) {
                                (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            _state.value = YomikkuUpdateState.Downloading(
                                release = release,
                                progress = progress,
                                bytesRead = bytesRead,
                                totalBytes = totalBytes,
                            )
                        }
                    }
                }
            }

            _state.value = YomikkuUpdateState.Idle
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(intent)
            }
        } catch (e: Throwable) {
            _state.value = YomikkuUpdateState.Error(e.message ?: "Update failed")
        }
    }

    fun dismiss() {
        _state.value = YomikkuUpdateState.Idle
    }

    private fun compareSemver(a: String, b: String): Int {
        val partsA = a.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = b.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
