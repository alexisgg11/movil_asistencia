package com.example.movil_final.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val repository = "alexisgg11/movil_asistencia"
private const val apkName = "AsistenciaQR.apk"
private val versionPattern = Regex("""v?(\d+)\.(\d+)(?:\.(\d+))?""")
private val assetBuild = Regex("""\bversionCode=(\d+)\b""")
private val releaseBuild = Regex("""\bcompilaci[oó]n\s+(\d+)\b""", RegexOption.IGNORE_CASE)

internal data class AppRelease(
    val version: String,
    val build: Long?,
    val url: String,
    val size: Long
) {
    fun isNewerThan(installedVersion: String, installedBuild: Long): Boolean {
        build?.let { return it > installedBuild }
        val offered = versionParts(version) ?: return false
        val installed = versionParts(installedVersion) ?: return false
        val difference = offered.zip(installed).firstOrNull { (first, second) -> first != second }
        return difference != null && difference.first > difference.second
    }
}

internal class GitHubApkUpdates {
    suspend fun latest(): AppRelease? = withContext(Dispatchers.IO) {
        val url = URI("https://api.github.com/repos/$repository/releases/latest").toURL()
        val request = (url.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 8_000
            readTimeout = 25_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "AsistenciaQR-Android")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            when (request.responseCode) {
                HttpURLConnection.HTTP_OK -> parseRelease(JSONObject(request.inputStream.bufferedReader().use { it.readText() }))
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("No se pudo consultar el último Release.")
            }
        } finally {
            request.disconnect()
        }
    }

    private fun parseRelease(json: JSONObject): AppRelease? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val tag = json.optString("tag_name")
        if (versionParts(tag) == null) return null
        val assets = json.optJSONArray("assets") ?: return null
        val asset = (0 until assets.length()).asSequence().mapNotNull(assets::optJSONObject)
            .firstOrNull { it.optString("name") == apkName && it.optString("state") == "uploaded" } ?: return null
        val url = "https://github.com/$repository/releases/download/$tag/$apkName"
        val size = asset.optLong("size")
        if (asset.optString("browser_download_url") != url || size <= 0) return null
        val build = assetBuild.find(asset.optString("label"))?.groupValues?.get(1)?.toLongOrNull()
            ?: releaseBuild.find(json.optString("body"))?.groupValues?.get(1)?.toLongOrNull()
        return AppRelease(tag.removePrefix("v"), build?.takeIf { it > 0 }, url, size)
    }
}

private fun versionParts(version: String): List<Int>? {
    val match = versionPattern.matchEntire(version) ?: return null
    return match.groupValues.drop(1).map { (it.ifEmpty { "0" }).toIntOrNull() ?: return null }
}
