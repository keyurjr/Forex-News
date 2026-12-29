package com.forexnews.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

data class GitHubRelease(
    val tagName: String,
    val htmlUrl: String,
    val body: String,
    val assets: List<String>
)

class GitHubApi(private val client: OkHttpClient) {

    suspend fun latestRelease(repo: String): GitHubRelease? = withContext(Dispatchers.IO) {
        val clean = repo.trim().trimEnd('/')
        if (clean.isEmpty()) return@withContext null
        val url = "https://api.github.com/repos/$clean/releases/latest"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ForexNews")
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val obj = Json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.content ?: return@use null
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content.orEmpty()
                val notes = obj["body"]?.jsonPrimitive?.content.orEmpty()
                val assets = obj["assets"]?.jsonArray?.mapNotNull { asset ->
                    (asset as? kotlinx.serialization.json.JsonObject)
                        ?.get("browser_download_url")?.jsonPrimitive?.content
                }.orEmpty()
                GitHubRelease(tag, htmlUrl, notes, assets)
            }
        }.getOrNull()
    }
}
