package dev.cubewhy.notesapp.data

import dev.cubewhy.notesapp.core.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val htmlUrl: String,
    val body: String,
    val isNewer: Boolean
)

object UpdateChecker {
    suspend fun checkLatest(currentVersion: String): Result<ReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection = (URL(AppInfo.GITHUB_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "NotesApp")
                }
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        error("HTTP $code")
                    }
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(text)
                    val tag = json.optString("tag_name", "").trim()
                    val title = json.optString("name", tag).ifBlank { tag }
                    val url = json.optString("html_url", AppInfo.GITHUB_URL)
                    val body = json.optString("body", "")
                    ReleaseInfo(
                        tagName = tag,
                        title = title,
                        htmlUrl = url,
                        body = body,
                        isNewer = isVersionNewer(remote = tag, local = currentVersion)
                    )
                } finally {
                    connection.disconnect()
                }
            }
        }

    internal fun isVersionNewer(remote: String, local: String): Boolean {
        val rParts = parseVersionParts(remote)
        val lParts = parseVersionParts(local)
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        return cleaned.split('.').mapNotNull { it.trim().toIntOrNull() }
    }
}
