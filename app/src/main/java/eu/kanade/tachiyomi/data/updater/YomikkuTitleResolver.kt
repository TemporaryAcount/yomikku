package eu.kanade.tachiyomi.data.updater

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

object YomikkuTitleResolver {
    private const val ANILIST_URL = "https://graphql.anilist.co"
    private const val PREF_NAME = "yomikku_title_cache"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient()
    private val memoryCache = ConcurrentHashMap<String, String>()

    suspend fun resolveEnglishTitle(
        context: Context,
        sourceTitle: String,
    ): String = withContext(Dispatchers.IO) {
        val trimmed = sourceTitle.trim()
        if (trimmed.isEmpty()) return@withContext sourceTitle

        memoryCache[trimmed]?.let { return@withContext it }

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.getString(trimmed, null)?.let { cached ->
            memoryCache[trimmed] = cached
            return@withContext cached
        }

        try {
            val query = """
                query (${'$'}search: String) {
                  Media(search: ${'$'}search, type: MANGA) {
                    title {
                      english
                      romaji
                    }
                  }
                }
            """.trimIndent()
            val payload = JSONObject()
                .put("query", query)
                .put("variables", JSONObject().put("search", trimmed))
                .toString()

            val request = Request.Builder()
                .url(ANILIST_URL)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext sourceTitle
                val json = JSONObject(response.body.string())
                val titleObj = json.optJSONObject("data")
                    ?.optJSONObject("Media")
                    ?.optJSONObject("title")
                val english = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                val romaji = titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                val resolved = english ?: romaji ?: sourceTitle
                memoryCache[trimmed] = resolved
                prefs.edit().putString(trimmed, resolved).apply()
                return@withContext resolved
            }
        } catch (_: Throwable) {
            return@withContext sourceTitle
        }
    }
}
