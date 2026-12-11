package com.example.movil_final.app

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.movil_final.data.device.AndroidRememberedQr
import com.example.movil_final.data.remote.HttpLaborRepository
import com.example.movil_final.data.remote.apiEndpoint
import com.example.movil_final.data.update.GitHubApkUpdates
import com.example.movil_final.ui.navigation.LaborApp
import com.example.movil_final.ui.navigation.LaborViewModel
import com.example.movil_final.ui.theme.AsistenciaQrTheme
import com.example.movil_final.ui.update.AppUpdateHost
import com.example.movil_final.ui.update.AppUpdateNotice
import com.example.movil_final.ui.update.AppUpdateViewModel

internal fun ComponentActivity.showAsistenciaApp() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
    )
    setContent { AsistenciaApp() }
}

@Composable
private fun AsistenciaApp() {
    val applicationContext = LocalContext.current.applicationContext
    val labor: LaborViewModel = viewModel {
        LaborViewModel(
            repository = HttpLaborRepository(apiEndpoint()),
            storage = AndroidRememberedQr(applicationContext)
        )
    }
    val updates: AppUpdateViewModel = viewModel {
        AppUpdateViewModel(GitHubApkUpdates())
    }

    AsistenciaQrTheme {
        AppUpdateHost(updates) { state, download ->
            LaborApp(labor) { modifier -> AppUpdateNotice(state, download, modifier) }
        }
    }
}
