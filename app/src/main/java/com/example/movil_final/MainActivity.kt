package com.example.movil_final

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
        )
        setContent {
            val model: LaborViewModel = viewModel {
                LaborViewModel(HttpLaborRepository(apiEndpoint()), AndroidRememberedQr(applicationContext))
            }
            val updates: AppUpdateViewModel = viewModel {
                AppUpdateViewModel(GitHubApkUpdates())
            }
            AsistenciaQrTheme {
                AppUpdateHost(updates) { state, download ->
                    LaborApp(model) { modifier -> AppUpdateNotice(state, download, modifier) }
                }
            }
        }
    }
}
