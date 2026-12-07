package `in`.indiapost.misdaily.data.remote

import `in`.indiapost.misdaily.data.model.DailyFeedBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Fetches the daily open-source JSON snapshot published to GitHub (`data/latest.json`).
 */
class GitHubFeedClient(
    client: OkHttpClient? = null
) {
    private val httpClient = client ?: OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchFeed(feedUrl: String): DailyFeedBundle? = withContext(Dispatchers.IO) {
        if (feedUrl.isBlank()) return@withContext null
        val req = Request.Builder().url(feedUrl).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string()?.trim().orEmpty()
            if (body.isEmpty()) return@withContext null
            json.decodeFromString(DailyFeedBundle.serializer(), body)
        }
    }
}
