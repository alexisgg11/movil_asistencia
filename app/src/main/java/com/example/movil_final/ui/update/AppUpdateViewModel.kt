package com.example.movil_final.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.movil_final.BuildConfig
import com.example.movil_final.data.update.AppRelease
import com.example.movil_final.data.update.GitHubApkUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class AppUpdateState(
    val release: AppRelease? = null,
    val openingDownload: Boolean = false,
    val message: String? = null
)

internal class AppUpdateViewModel(private val releases: GitHubApkUpdates) : ViewModel() {
    private val mutable = MutableStateFlow(AppUpdateState())
    val state = mutable.asStateFlow()
    private var checking: Job? = null

    fun check() {
        if (checking?.isActive == true || mutable.value.openingDownload) return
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

    fun openLatestDownload(open: (String) -> Unit) {
        if (mutable.value.release == null || mutable.value.openingDownload) return
        checking?.cancel()
        mutable.update { it.copy(openingDownload = true, message = null) }
        viewModelScope.launch {
            try {
                val latest = latestUpdate()
                mutable.value = AppUpdateState(release = latest)
                latest?.let { open(it.url) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update { it.copy(openingDownload = false, message = "No se pudo abrir la descarga. Inténtalo de nuevo.") }
            }
        }
    }

    private suspend fun latestUpdate(): AppRelease? = releases.latest()?.takeIf {
        it.isNewerThan(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
    }
}
