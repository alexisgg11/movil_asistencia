package com.example.movil_final.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.movil_final.data.installPermission
import com.example.movil_final.data.installerIntent
import java.io.File
import kotlinx.coroutines.delay

@Composable
internal fun AppUpdateHost(
    model: AppUpdateViewModel,
    content: @Composable (AppUpdateState, () -> Unit) -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun install(file: File) {
        try {
            context.startActivity(installerIntent(context, file))
        } catch (_: RuntimeException) {
            model.showMessage("Android no pudo abrir el instalador de la actualización.")
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val path = pendingPath
        pendingPath = null
        if (path != null) {
            if (installPermission(context) == null) install(File(path))
            else model.showMessage("Permite instalar desde Asistencia QR para continuar.")
        }
    }

    LaunchedEffect(model, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                model.check()
                delay(20 * 60_000L)
            }
        }
    }

    LaunchedEffect(state.apk) {
        val apk = state.apk ?: return@LaunchedEffect
        model.consumeApk()
        val settings = installPermission(context)
        if (settings == null) {
            install(apk)
        } else {
            pendingPath = apk.absolutePath
            try {
                permission.launch(settings)
            } catch (_: RuntimeException) {
                pendingPath = null
                model.showMessage("Android no pudo abrir el permiso de instalación.")
            }
        }
    }

    content(state, model::download)
}

@Composable
internal fun AppUpdateNotice(state: AppUpdateState, update: () -> Unit, modifier: Modifier = Modifier) {
    val release = state.release ?: return
    val progress = state.progress
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (progress == null) "Versión ${release.version} disponible" else "Descargando actualización…",
                    Modifier.weight(1f), color = DeepBlue, style = MaterialTheme.typography.titleSmall
                )
                SecondaryAction("Actualizar", update, enabled = progress == null, icon = Symbol.Download)
            }
            if (progress != null) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            state.message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
