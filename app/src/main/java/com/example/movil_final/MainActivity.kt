package com.example.movil_final

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.movil_final.data.AndroidRememberedQr
import com.example.movil_final.data.GitHubApkUpdates
import com.example.movil_final.data.HttpLaborRepository
import com.example.movil_final.data.UpdateApks
import com.example.movil_final.data.apiEndpoint
import com.example.movil_final.ui.AppUpdateHost
import com.example.movil_final.ui.AppUpdateNotice
import com.example.movil_final.ui.AppUpdateViewModel
import com.example.movil_final.ui.LaborViewModel
import com.example.movil_final.ui.LaborApp
import com.example.movil_final.ui.theme.AsistenciaQrTheme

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
                val releases = GitHubApkUpdates()
                AppUpdateViewModel(releases, UpdateApks(applicationContext, releases))
            }
            AsistenciaQrTheme {
                AppUpdateHost(updates) { state, download ->
                    LaborApp(model) { modifier -> AppUpdateNotice(state, download, modifier) }
                }
            }
        }
    }
}
