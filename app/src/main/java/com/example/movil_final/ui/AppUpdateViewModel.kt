package com.example.movil_final.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.movil_final.BuildConfig
import com.example.movil_final.data.AppRelease
import com.example.movil_final.data.GitHubApkUpdates
import com.example.movil_final.data.InvalidUpdate
import com.example.movil_final.data.UpdateApks
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class AppUpdateState(
    val release: AppRelease? = null,
    val progress: Int? = null,
    val apk: File? = null,
    val message: String? = null
)

internal class AppUpdateViewModel(
    private val releases: GitHubApkUpdates,
    private val apks: UpdateApks
) : ViewModel() {
    private val mutable = MutableStateFlow(AppUpdateState())
    val state = mutable.asStateFlow()
    private var checking: Job? = null

    fun check() {
        if (checking?.isActive == true || mutable.value.progress != null) return
        checking = viewModelScope.launch {
            val latest = try {
                latestUpdate()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@launch
            }
            mutable.update { if (it.release == latest) it else AppUpdateState(release = latest) }
        }
    }

    fun download() {
        val offer = mutable.value.release ?: return
        if (mutable.value.progress != null) return
        checking?.cancel()
        mutable.value = AppUpdateState(release = offer, progress = 0)
        viewModelScope.launch {
            try {
                val latest = latestUpdate()
                if (latest == null) {
                    mutable.value = AppUpdateState()
                    return@launch
                }
                mutable.update { it.copy(release = latest) }
                val file = apks.download(latest) { percent -> mutable.update { it.copy(progress = percent) } }
                mutable.value = AppUpdateState(release = latest, apk = file)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val message = if (failure is InvalidUpdate) {
                    "El APK descargado no coincide con la versión o la firma esperada."
                } else {
                    "No se pudo descargar la actualización. Inténtalo de nuevo."
                }
                mutable.update { it.copy(progress = null, message = message) }
            }
        }
    }

    fun consumeApk() {
        mutable.update { it.copy(apk = null) }
    }

    fun showMessage(message: String) {
        mutable.update { it.copy(message = message) }
    }

    private suspend fun latestUpdate() = releases.latest()?.takeIf {
        it.isNewerThan(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
    }
}
