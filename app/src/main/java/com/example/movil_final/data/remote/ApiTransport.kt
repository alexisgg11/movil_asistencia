package com.example.movil_final.data.remote

import com.example.movil_final.domain.repository.AttendanceFailure
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class ApiTransport(private val endpoint: String?) {
    suspend fun request(method: String, path: String, token: String? = null, json: JSONObject? = null,
                        headers: Map<String, String> = emptyMap(), bytes: ByteArray? = null,
                        media: String? = null): ByteArray = withContext(Dispatchers.IO) {
        val base = endpoint ?: throw AttendanceFailure(0, "API_NO_CONFIGURADA", "Configura la URL del backend.")
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 7000
            connection.readTimeout = 25000
            connection.instanceFollowRedirects = false
            token?.let { connection.setRequestProperty("Authorization", "Bearer ${it}") }
            headers.forEach(connection::setRequestProperty)
            if (json != null || bytes != null || method == "POST") {
                connection.doOutput = true
                val payload = bytes ?: json?.toString()?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
                (media ?: if (json != null) "application/json; charset=utf-8" else null)
                    ?.let { connection.setRequestProperty("Content-Type", it) }
                connection.setFixedLengthStreamingMode(payload.size)
                connection.outputStream.use { it.write(payload) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val error = connection.errorStream?.use { it.readBytes() }
                val details = error?.let { runCatching { JSONObject(it.toString(Charsets.UTF_8)) }.getOrNull() }
                throw AttendanceFailure(status, details?.optString("codigo").orEmpty(),
                    details?.optString("mensaje")?.takeIf(String::isNotBlank) ?: "El servidor respondió con un error ($status).")
            }
            if (status == 204) ByteArray(0) else connection.inputStream.use { it.readBytes() }
        } catch (_: IOException) {
            throw AttendanceFailure(0, "CONEXION", "No se pudo conectar con el servidor. Revisa la conexión.")
        } finally {
            connection.disconnect()
        }
    }
}
