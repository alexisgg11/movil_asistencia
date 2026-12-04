package com.example.movil_final.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal class UpdateApks(context: Context) {
    private val downloads = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    suspend fun download(release: AppRelease, progress: (Int) -> Unit): Unit = withContext(Dispatchers.IO) {
        val request = DownloadManager.Request(Uri.parse(release.url))
            .setTitle("Asistencia QR ${release.version}")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val build = release.build?.let { "-$it" }.orEmpty()
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                "AsistenciaQR-${release.version}$build.apk")
        } else {
            @Suppress("DEPRECATION")
            request.setVisibleInDownloadsUi(true)
        }

        val id = downloads.enqueue(request)
        val query = DownloadManager.Query().setFilterById(id)
        while (true) {
            downloads.query(query).use { cursor ->
                if (cursor == null || !cursor.moveToFirst()) throw IOException("La descarga ya no está disponible.")
                when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> return@withContext
                    DownloadManager.STATUS_FAILED -> {
                        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        if (reason == DownloadManager.ERROR_FILE_ALREADY_EXISTS) return@withContext
                        throw IOException("Android no pudo descargar el APK.")
                    }
                }
                val bytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                progress((100.0 * bytes / release.size).toInt().coerceIn(0, 100))
            }
            delay(700)
        }
    }
}
