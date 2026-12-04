package com.example.movil_final.data

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val repository = "alexisgg11/movil_asistencia"
private const val apkName = "AsistenciaQR.apk"
private val versionPattern = Regex("""v?(\d+)\.(\d+)(?:\.(\d+))?""")
private val assetBuild = Regex("""\bversionCode=(\d+)\b""")
private val releaseBuild = Regex("""\bcompilaci[oó]n\s+(\d+)\b""", RegexOption.IGNORE_CASE)
private val sha256Pattern = Regex("""sha256:([a-fA-F0-9]{64})""")

internal data class AppRelease(
    val version: String,
    val build: Long?,
    val url: String,
    val size: Long,
    val sha256: String?
) {
    fun isNewerThan(installedVersion: String, installedBuild: Long): Boolean {
        build?.let { return it > installedBuild }
        val offered = versionParts(version) ?: return false
        val installed = versionParts(installedVersion) ?: return false
        val difference = offered.zip(installed).firstOrNull { (first, second) -> first != second }
        return difference != null && difference.first > difference.second
    }
}

internal class InvalidUpdate : IOException()

internal class GitHubApkUpdates {
    suspend fun latest(): AppRelease? = withContext(Dispatchers.IO) {
        val request = connection(URI("https://api.github.com/repos/$repository/releases/latest"))
        try {
            request.setRequestProperty("Accept", "application/vnd.github+json")
            request.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            request.setRequestProperty("Cache-Control", "no-cache")
            when (request.responseCode) {
                HttpURLConnection.HTTP_OK -> parseRelease(JSONObject(request.inputStream.bufferedReader().use { it.readText() }))
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("No se pudo consultar el último Release.")
            }
        } finally {
            request.disconnect()
        }
    }

    suspend fun download(release: AppRelease, target: File, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val response = openAsset(URI(release.url))
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var written = 0L
            var previous = 0
            response.inputStream.buffered().use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        if (written > release.size) throw InvalidUpdate()
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        val percent = (100.0 * written / release.size).toInt()
                        if (percent != previous) {
                            progress(percent)
                            previous = percent
                        }
                    }
                }
            }
            if (written != release.size) throw InvalidUpdate()
            release.sha256?.let { expected ->
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expected, ignoreCase = true)) throw InvalidUpdate()
            }
        } finally {
            response.disconnect()
        }
    }

    private fun openAsset(first: URI): HttpURLConnection {
        var uri = first
        repeat(5) {
            if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443)
                || uri.host !in listOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")) {
                throw InvalidUpdate()
            }
            val request = connection(uri)
            val status = try {
                request.responseCode
            } catch (failure: Exception) {
                request.disconnect()
                throw failure
            }
            if (status == HttpURLConnection.HTTP_OK) return request
            val location = request.getHeaderField("Location")
            request.disconnect()
            if (status !in listOf(301, 302, 303, 307, 308) || location.isNullOrBlank()) {
                throw IOException("GitHub no entregó el archivo de actualización.")
            }
            uri = uri.resolve(location)
        }
        throw IOException("GitHub redirigió la descarga demasiadas veces.")
    }

    private fun connection(uri: URI): HttpURLConnection = (uri.toURL().openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
        connectTimeout = 8_000
        readTimeout = 25_000
        setRequestProperty("User-Agent", "AsistenciaQR-Android")
    }

    companion object {
        internal fun parseRelease(json: JSONObject): AppRelease? {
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
            val digest = sha256Pattern.matchEntire(asset.optString("digest"))?.groupValues?.get(1)
            return AppRelease(tag.removePrefix("v"), build?.takeIf { it > 0 }, url, size, digest)
        }
    }
}

private fun versionParts(version: String): List<Int>? {
    val match = versionPattern.matchEntire(version) ?: return null
    return match.groupValues.drop(1).map { (it.ifEmpty { "0" }).toIntOrNull() ?: return null }
}
