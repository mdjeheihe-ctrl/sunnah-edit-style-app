package com.example.media

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.model.StockMediaResult
import com.example.model.StockSearchState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class StockMediaClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun cleanKey(value: String): String =
        value.trim().trim('"').trim('\'').trim()

    private fun isKeyConfigured(value: String): Boolean {
        val cleaned = cleanKey(value)
        return cleaned.isNotBlank() && !cleaned.startsWith("YOUR_", ignoreCase = true)
    }

    val hasPexelsKey: Boolean get() = isKeyConfigured(BuildConfig.PEXELS_API_KEY)
    val hasPixabayKey: Boolean get() = isKeyConfigured(BuildConfig.PIXABAY_API_KEY)
    val isAnyProviderConfigured: Boolean get() = hasPexelsKey || hasPixabayKey
    val activeProvidersLabel: String
        get() = listOfNotNull(
            "Pexels".takeIf { hasPexelsKey },
            "Pixabay".takeIf { hasPixabayKey }
        ).joinToString(" & ")

    suspend fun searchMedia(query: String, videosOnly: Boolean = false): StockSearchState =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) {
                return@withContext StockSearchState.Error("Enter search keywords first.")
            }
            if (!isAnyProviderConfigured) {
                return@withContext StockSearchState.NotConfigured(
                    "Stock APIs are not configured. Add PEXELS_API_KEY or PIXABAY_API_KEY in the AI Studio Secrets panel, or use AI Image Gen / Upload My Own Asset."
                )
            }

            val encoded = URLEncoder.encode(cleanQuery.take(100), "UTF-8")
            val combined = mutableListOf<StockMediaResult>()
            var lastError: String? = null

            if (hasPexelsKey) {
                try {
                    combined.addAll(searchPexelsVideos(encoded))
                    if (!videosOnly) {
                        combined.addAll(searchPexelsPhotos(encoded))
                    }
                } catch (e: Exception) {
                    lastError = "Pexels search failed: ${e.localizedMessage}"
                }
            }

            if (hasPixabayKey && combined.size < 8) {
                try {
                    combined.addAll(searchPixabay(encoded, videosOnly))
                } catch (e: Exception) {
                    lastError = listOfNotNull(lastError, "Pixabay search failed: ${e.localizedMessage}").joinToString(" | ")
                }
            }

            if (combined.isEmpty() && lastError != null) {
                StockSearchState.Error(lastError)
            } else {
                StockSearchState.Results(combined)
            }
        }

    suspend fun downloadToCache(context: Context, result: StockMediaResult): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "stock_cache").apply { mkdirs() }
                val ext = if (result.isVideo) "mp4" else "jpg"
                val safeId = result.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val outFile = File(dir, "${result.source.lowercase()}_$safeId.$ext")
                if (outFile.exists() && outFile.length() > 8_192L) {
                    return@withContext Result.success(Uri.fromFile(outFile))
                }
                val request = Request.Builder().url(result.downloadUrl).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Download failed with HTTP ${response.code}.")
                        )
                    }
                    val body = response.body ?: return@withContext Result.failure(
                        IllegalStateException("Empty download response.")
                    )
                    FileOutputStream(outFile).use { fos ->
                        body.byteStream().copyTo(fos, bufferSize = 32_768)
                    }
                }
                Result.success(Uri.fromFile(outFile))
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to download stock asset."))
            }
        }

    private fun searchPexelsVideos(encodedQuery: String): List<StockMediaResult> {
        val req = Request.Builder()
            .url("https://api.pexels.com/videos/search?query=$encodedQuery&per_page=8")
            .header("Authorization", cleanKey(BuildConfig.PEXELS_API_KEY))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val arr = json.optJSONArray("videos") ?: return emptyList()
            val out = mutableListOf<StockMediaResult>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val files = item.optJSONArray("video_files") ?: continue
                var bestUrl = ""
                var bestW = 0
                var bestH = 0
                for (j in 0 until files.length()) {
                    val f = files.optJSONObject(j) ?: continue
                    val w = f.optInt("width", 0)
                    val h = f.optInt("height", 0)
                    val link = f.optString("link", "")
                    if (f.optString("file_type") == "video/mp4" && link.isNotBlank()) {
                        // Prefer ~720p-1080p for fast mobile download & decoding
                        if (bestUrl.isBlank() || (w in 640..1920 && w >= bestW)) {
                            bestUrl = link
                            bestW = w
                            bestH = h
                        }
                    }
                }
                if (bestUrl.isNotBlank()) {
                    val user = item.optJSONObject("user")
                    out.add(
                        StockMediaResult(
                            id = "pxv_${item.optLong("id")}",
                            title = "Pexels Video #${item.optLong("id")}",
                            isVideo = true,
                            previewUrl = item.optString("image", ""),
                            downloadUrl = bestUrl,
                            width = bestW,
                            height = bestH,
                            durationSec = item.optInt("duration", 0),
                            author = user?.optString("name", "Pexels Creator") ?: "Pexels Creator",
                            source = "Pexels",
                            license = "Pexels License (Free commercial use)"
                        )
                    )
                }
            }
            return out
        }
    }

    private fun searchPexelsPhotos(encodedQuery: String): List<StockMediaResult> {
        val req = Request.Builder()
            .url("https://api.pexels.com/v1/search?query=$encodedQuery&per_page=8")
            .header("Authorization", cleanKey(BuildConfig.PEXELS_API_KEY))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val arr = json.optJSONArray("photos") ?: return emptyList()
            val out = mutableListOf<StockMediaResult>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val src = item.optJSONObject("src") ?: continue
                val downloadUrl = src.optString("large2x").ifBlank { src.optString("large") }
                if (downloadUrl.isBlank()) continue
                out.add(
                    StockMediaResult(
                        id = "pxp_${item.optLong("id")}",
                        title = item.optString("alt", "").ifBlank { "Pexels Photo #${item.optLong("id")}" },
                        isVideo = false,
                        previewUrl = src.optString("medium", downloadUrl),
                        downloadUrl = downloadUrl,
                        width = item.optInt("width", 0),
                        height = item.optInt("height", 0),
                        durationSec = 0,
                        author = item.optString("photographer", "Pexels Creator"),
                        source = "Pexels",
                        license = "Pexels License (Free commercial use)"
                    )
                )
            }
            return out
        }
    }

    private fun searchPixabay(encodedQuery: String, videosOnly: Boolean): List<StockMediaResult> {
        val out = mutableListOf<StockMediaResult>()
        val encodedKey = URLEncoder.encode(cleanKey(BuildConfig.PIXABAY_API_KEY), "UTF-8")
        val videoReq = Request.Builder()
            .url("https://pixabay.com/api/videos/?key=$encodedKey&q=$encodedQuery&per_page=8")
            .build()
        client.newCall(videoReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                when (resp.code) {
                    429 -> throw IllegalStateException("Pixabay API rate limit exceeded. Please wait and retry.")
                    400, 401, 403 -> throw IllegalStateException("Pixabay API rejected the key (HTTP ${resp.code}). Verify PIXABAY_API_KEY in AI Studio Secrets.")
                    else -> throw IllegalStateException("Pixabay video search returned HTTP ${resp.code}.")
                }
            }
            val hits = JSONObject(resp.body?.string().orEmpty()).optJSONArray("hits")
            if (hits != null) {
                for (i in 0 until hits.length()) {
                    val h = hits.optJSONObject(i) ?: continue
                    val videosObj = h.optJSONObject("videos") ?: continue
                    val chosen = videosObj.optJSONObject("medium")?.takeIf { it.optString("url").isNotBlank() }
                        ?: videosObj.optJSONObject("small")?.takeIf { it.optString("url").isNotBlank() }
                        ?: videosObj.optJSONObject("large")?.takeIf { it.optString("url").isNotBlank() }
                        ?: continue
                    val url = chosen.optString("url", "")
                    if (url.isBlank()) continue
                    val thumb = chosen.optString("thumbnail")
                        .ifBlank { videosObj.optJSONObject("tiny")?.optString("thumbnail").orEmpty() }
                    out.add(
                        StockMediaResult(
                            id = "pbv_${h.optLong("id")}",
                            title = h.optString("tags", "Pixabay Video"),
                            isVideo = true,
                            previewUrl = thumb,
                            downloadUrl = url,
                            width = chosen.optInt("width", 0),
                            height = chosen.optInt("height", 0),
                            durationSec = h.optInt("duration", 0),
                            author = h.optString("user", "Pixabay Creator"),
                            source = "Pixabay",
                            license = "Pixabay Content License"
                        )
                    )
                }
            }
        }
        if (!videosOnly) {
            val photoReq = Request.Builder()
                .url("https://pixabay.com/api/?key=$encodedKey&q=$encodedQuery&image_type=photo&per_page=8")
                .build()
            client.newCall(photoReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    when (resp.code) {
                        429 -> throw IllegalStateException("Pixabay API rate limit exceeded. Please wait and retry.")
                        400, 401, 403 -> throw IllegalStateException("Pixabay API rejected the key (HTTP ${resp.code}). Verify PIXABAY_API_KEY in AI Studio Secrets.")
                        else -> throw IllegalStateException("Pixabay image search returned HTTP ${resp.code}.")
                    }
                }
                val hits = JSONObject(resp.body?.string().orEmpty()).optJSONArray("hits")
                if (hits != null) {
                    for (i in 0 until hits.length()) {
                        val h = hits.optJSONObject(i) ?: continue
                        val url = h.optString("largeImageURL", "")
                        if (url.isBlank()) continue
                        out.add(
                            StockMediaResult(
                                id = "pbp_${h.optLong("id")}",
                                title = h.optString("tags", "Pixabay Photo"),
                                isVideo = false,
                                previewUrl = h.optString("webformatURL", url),
                                downloadUrl = url,
                                width = h.optInt("imageWidth", 0),
                                height = h.optInt("imageHeight", 0),
                                durationSec = 0,
                                author = h.optString("user", "Pixabay Creator"),
                                source = "Pixabay",
                                license = "Pixabay Content License"
                            )
                        )
                    }
                }
            }
        }
        return out
    }
}
