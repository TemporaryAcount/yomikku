package eu.kanade.presentation.yomikku

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class YomikkuSyncRecord(
    val mangaKey: String,
    val chapterUrl: String,
    val chapterNumber: Double,
    val lastPageRead: Long,
    val read: Boolean,
    val updatedAt: Long,
)

data class YomikkuSyncState(
    val pin: String? = null,
    val workerUrl: String = YomikkuSyncManager.DEFAULT_WORKER_URL,
    val lastSyncedMs: Long = 0L,
    val isSyncing: Boolean = false,
    val lastError: String? = null,
) {
    val isPaired: Boolean get() = !pin.isNullOrBlank()
}

object YomikkuSyncManager {
    const val DEFAULT_WORKER_URL = "https://yomikku-sync-worker.rashidirogers.workers.dev"

    private const val PREF_NAME = "yomikku_sync"
    private const val KEY_PIN = "sync_pin"
    private const val KEY_WORKER_URL = "worker_base_url"
    private const val KEY_LAST_SYNC_MS = "last_sync_ms"
    private const val KEY_RECORDS_JSON = "local_records_json"
    private const val DEBOUNCE_MS = 1500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val localRecords = ConcurrentHashMap<String, YomikkuSyncRecord>()

    private val _state = MutableStateFlow(YomikkuSyncState())
    val state: StateFlow<YomikkuSyncState> = _state.asStateFlow()

    @Volatile
    private var initialized = false
    private var pushJob: Job? = null

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val pin = prefs.getString(KEY_PIN, null)?.takeIf { it.isNotBlank() }
            val workerUrl = prefs.getString(KEY_WORKER_URL, DEFAULT_WORKER_URL)
                ?.trimEnd('/')
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_WORKER_URL
            val lastSyncedMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
            loadLocalRecords(prefs.getString(KEY_RECORDS_JSON, null))
            _state.value = YomikkuSyncState(
                pin = pin,
                workerUrl = workerUrl,
                lastSyncedMs = lastSyncedMs,
            )
            initialized = true
        }
    }

    fun createPin(context: Context): String {
        ensureInitialized(context)
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val pin = (1..6).map { chars.random() }.joinToString("")
        savePin(context, pin)
        return pin
    }

    fun joinPin(context: Context, rawPin: String) {
        ensureInitialized(context)
        val normalized = rawPin.trim().uppercase().filter { it.isLetterOrDigit() }
        if (normalized.isNotBlank()) {
            savePin(context, normalized)
        }
    }

    fun unpair(context: Context) {
        ensureInitialized(context)
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_PIN).apply()
        _state.value = _state.value.copy(pin = null, lastError = null)
    }

    fun setWorkerUrl(context: Context, url: String) {
        ensureInitialized(context)
        val cleaned = url.trim().trimEnd('/').ifBlank { DEFAULT_WORKER_URL }
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_WORKER_URL, cleaned).apply()
        _state.value = _state.value.copy(workerUrl = cleaned)
    }

    fun scheduleDebouncedPush(
        context: Context,
        record: YomikkuSyncRecord? = null,
    ) {
        ensureInitialized(context)
        if (record != null) {
            upsertLocalRecord(context, record)
        }
        if (!_state.value.isPaired) return
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(DEBOUNCE_MS)
            syncNow(context.applicationContext, silent = true)
        }
    }

    suspend fun syncNow(
        context: Context,
        silent: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val current = _state.value
        val pin = current.pin
        if (pin.isNullOrBlank()) {
            if (!silent) {
                _state.value = current.copy(lastError = "Not paired with a Sync PIN")
            }
            return@withContext false
        }

        _state.value = current.copy(isSyncing = true, lastError = if (silent) current.lastError else null)
        try {
            val endpoint = "${current.workerUrl}/sync/$pin"

            // 1. Pull remote records and merge using last-write-wins by updatedAt
            val getReq = Request.Builder().url(endpoint).get().build()
            httpClient.newCall(getReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body.string()
                    if (body.isNotBlank()) {
                        mergeRemoteJson(body)
                        persistLocalRecords(context)
                    }
                } else if (resp.code != 404 && !silent) {
                    _state.value = _state.value.copy(
                        isSyncing = false,
                        lastError = "Sync pull failed: HTTP ${resp.code}",
                    )
                    return@withContext false
                }
            }

            // 2. Push merged records
            val payload = JSONObject().apply {
                put("pin", pin)
                put("records", serializeLocalRecords())
            }.toString()

            val postReq = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(postReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (!silent) {
                        _state.value = _state.value.copy(
                            isSyncing = false,
                            lastError = "Sync push failed: HTTP ${resp.code}",
                        )
                    } else {
                        _state.value = _state.value.copy(isSyncing = false)
                    }
                    return@withContext false
                }
            }

            val now = System.currentTimeMillis()
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_SYNC_MS, now)
                .apply()

            _state.value = _state.value.copy(
                isSyncing = false,
                lastSyncedMs = now,
                lastError = null,
            )
            true
        } catch (e: Throwable) {
            _state.value = _state.value.copy(
                isSyncing = false,
                lastError = if (silent) _state.value.lastError else (e.message ?: "Sync failed"),
            )
            false
        }
    }

    private fun savePin(context: Context, pin: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PIN, pin).apply()
        _state.value = _state.value.copy(pin = pin, lastError = null)
    }

    private fun recordKey(mangaKey: String, chapterUrl: String): String = "$mangaKey::$chapterUrl"

    private fun upsertLocalRecord(context: Context, record: YomikkuSyncRecord) {
        val key = recordKey(record.mangaKey, record.chapterUrl)
        val existing = localRecords[key]
        if (existing == null || record.updatedAt >= existing.updatedAt) {
            localRecords[key] = record
            persistLocalRecords(context)
        }
    }

    private fun mergeRemoteJson(body: String) {
        val array = if (body.trimStart().startsWith("[")) {
            JSONArray(body)
        } else {
            JSONObject(body).optJSONArray("records") ?: JSONArray()
        }
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val mangaKey = obj.optString("mangaKey")
            val chapterUrl = obj.optString("chapterUrl")
            if (mangaKey.isBlank() || chapterUrl.isBlank()) continue
            val remote = YomikkuSyncRecord(
                mangaKey = mangaKey,
                chapterUrl = chapterUrl,
                chapterNumber = obj.optDouble("chapterNumber", 0.0),
                lastPageRead = obj.optLong("lastPageRead", 0L),
                read = obj.optBoolean("read", false),
                updatedAt = obj.optLong("updatedAt", 0L),
            )
            val key = recordKey(mangaKey, chapterUrl)
            val local = localRecords[key]
            if (local == null || remote.updatedAt > local.updatedAt) {
                localRecords[key] = remote
            }
        }
    }

    private fun serializeLocalRecords(): JSONArray {
        val arr = JSONArray()
        localRecords.values.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("mangaKey", rec.mangaKey)
                    put("chapterUrl", rec.chapterUrl)
                    put("chapterNumber", rec.chapterNumber)
                    put("lastPageRead", rec.lastPageRead)
                    put("read", rec.read)
                    put("updatedAt", rec.updatedAt)
                },
            )
        }
        return arr
    }

    private fun persistLocalRecords(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_RECORDS_JSON, serializeLocalRecords().toString()).apply()
    }

    private fun loadLocalRecords(raw: String?) {
        if (raw.isNullOrBlank()) return
        try {
            mergeRemoteJson(raw)
        } catch (_: Throwable) {
        }
    }
}
