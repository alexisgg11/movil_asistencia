package com.example.movil_final.ui

import android.app.DownloadManager
import android.content.Intent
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

@Composable
internal fun AppUpdateHost(
    model: AppUpdateViewModel,
    content: @Composable (AppUpdateState, () -> Unit) -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current

    LaunchedEffect(model, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                model.check()
                delay(20 * 60_000L)
            }
        }
    }

    content(state) {
        if (state.downloaded) {
            try {
                context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (_: RuntimeException) {
                model.showMessage("Abre la carpeta Descargas de Android y selecciona el APK.")
            }
        } else {
            model.download()
        }
    }
}

@Composable
internal fun AppUpdateNotice(state: AppUpdateState, update: () -> Unit, modifier: Modifier = Modifier) {
    val release = state.release ?: return
    val progress = state.progress
    val title = when {
        progress != null -> "Descargando actualización…"
        state.downloaded -> "APK ${release.version} descargado"
        else -> "Versión ${release.version} disponible"
    }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = DeepBlue, style = MaterialTheme.typography.titleSmall)
                SecondaryAction(if (state.downloaded) "Descargas" else "Actualizar", update,
                    enabled = progress == null, icon = Symbol.Download)
            }
            if (progress != null) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            state.message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
