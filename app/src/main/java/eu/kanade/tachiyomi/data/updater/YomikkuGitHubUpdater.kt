package eu.kanade.tachiyomi.data.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
    val versionCode: Int = 0,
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
    data class PermissionRequired(
        val release: YomikkuRelease,
        val apkFile: File,
    ) : YomikkuUpdateState()
    data class Error(val message: String) : YomikkuUpdateState()
}

object YomikkuGitHubUpdater {
    private const val VERSION_JSON_URL = "https://yomikku-updates.pages.dev/version.json"
    private const val PREF_NAME = "yomikku_updater"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

    private val _state = MutableStateFlow<YomikkuUpdateState>(YomikkuUpdateState.Idle)
    val state: StateFlow<YomikkuUpdateState> = _state.asStateFlow()

    @Volatile
    var lastCheckMessage: String? = null
        private set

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
                .url("$VERSION_JSON_URL?t=$now")
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "Update check failed: HTTP ${response.code} ${response.message}".trim()
                    lastCheckMessage = msg
                    if (force) _state.value = YomikkuUpdateState.Error(msg)
                    return@withContext null
                }
                val bodyStr = response.body.string()
                val json = JSONObject(bodyStr)
                val remoteVersion = json.optString("versionName").trim().removePrefix("v").removePrefix("V")
                val remoteVersionCode = json.optInt("versionCode", 0)
                val tagName = json.optString("tag").trim().ifBlank { "v$remoteVersion" }
                val apkUrl = json.optString("apkUrl").trim()
                val notes = json.optString("releaseNotes").trim()

                if (apkUrl.isBlank() || remoteVersion.isBlank()) {
                    val msg = "Update check failed: Invalid version.json payload"
                    lastCheckMessage = msg
                    if (force) _state.value = YomikkuUpdateState.Error(msg)
                    return@withContext null
                }

                val localVersion = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
                val isNewer = if (remoteVersionCode > 0) {
                    remoteVersionCode > BuildConfig.VERSION_CODE
                } else {
                    compareSemver(remoteVersion, localVersion) > 0
                }

                if (isNewer) {
                    lastCheckMessage = "Update available: $remoteVersion ($remoteVersionCode)"
                    val release = YomikkuRelease(
                        version = remoteVersion,
                        versionCode = remoteVersionCode,
                        tagName = tagName,
                        notes = notes.ifBlank { "Bug fixes and improvements." },
                        apkUrl = apkUrl,
                        apkSizeBytes = 0L,
                    )
                    _state.value = YomikkuUpdateState.Available(release)
                    return@withContext release
                } else {
                    lastCheckMessage =
                        "Up to date — Local: $localVersion (${BuildConfig.VERSION_CODE}) | Remote: $remoteVersion ($remoteVersionCode)"
                }
            }
        } catch (e: Throwable) {
            val msg = "Update check failed: ${e::class.java.simpleName}: ${e.message ?: "Unknown error"}"
            lastCheckMessage = msg
            if (force) _state.value = YomikkuUpdateState.Error(msg)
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

            if (!apkFile.exists() || apkFile.length() <= 0L || !apkFile.name.endsWith(".apk", ignoreCase = true)) {
                _state.value = YomikkuUpdateState.Error("Downloaded APK is empty or invalid")
                return@withContext
            }

            withContext(Dispatchers.Main) {
                launchInstaller(context, release, apkFile)
            }
        } catch (e: Throwable) {
            _state.value = YomikkuUpdateState.Error(
                "Download/install failed: ${e::class.java.simpleName}: ${e.message ?: "Unknown error"}",
            )
        }
    }

    fun launchInstaller(
        context: Context,
        release: YomikkuRelease,
        apkFile: File,
    ) {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            _state.value = YomikkuUpdateState.Error("APK file is missing or empty. Please download again.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            _state.value = YomikkuUpdateState.PermissionRequired(release, apkFile)
            openUnknownAppSourcesSettings(context)
            return
        }

        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            _state.value = YomikkuUpdateState.Idle
            context.startActivity(intent)
        } catch (e: Throwable) {
            _state.value = YomikkuUpdateState.Error(
                "Failed to launch installer: ${e::class.java.simpleName}: ${e.message ?: "Unknown error"}",
            )
        }
    }

    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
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
