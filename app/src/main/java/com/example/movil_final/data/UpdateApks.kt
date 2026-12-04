package com.example.movil_final.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class UpdateFileProvider : FileProvider()

internal class UpdateApks(private val context: Context, private val releases: GitHubApkUpdates) {
    suspend fun download(release: AppRelease, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "app-updates")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("No hay espacio para la actualización.")
        val file = File.createTempFile("update-", ".apk", directory)
        try {
            releases.download(release, file, progress)
            verify(file, release)
            directory.listFiles()?.filter { it != file && it.name.startsWith("update-") }?.forEach { it.delete() }
            file
        } catch (failure: Exception) {
            file.delete()
            throw failure
        }
    }

    @Suppress("DEPRECATION")
    private fun verify(file: File, release: AppRelease) {
        val manager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val installed = manager.getPackageInfo(context.packageName, flags)
        val downloaded = manager.getPackageArchiveInfo(file.absolutePath, flags) ?: throw InvalidUpdate()
        val installedBuild = PackageInfoCompat.getLongVersionCode(installed)
        val downloadedBuild = PackageInfoCompat.getLongVersionCode(downloaded)
        if (downloaded.packageName != installed.packageName || downloadedBuild <= installedBuild
            || (release.build != null && release.build != downloadedBuild)
            || downloaded.versionName != release.version
            || downloaded.signers().isEmpty() || downloaded.signers() != installed.signers()) {
            throw InvalidUpdate()
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        signingInfo?.apkContentsSigners.orEmpty().toSet()
    } else {
        signatures.orEmpty().toSet()
    }
}

internal fun installPermission(context: Context): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) return null
    return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
}

internal fun installerIntent(context: Context, apk: File): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
