package com.example.movil_final.ui.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.SecondaryAction
import com.example.movil_final.ui.components.Symbol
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
        model.openLatestDownload { url ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            context.startActivity(intent)
        }
    }
}

@Composable
internal fun AppUpdateNotice(state: AppUpdateState, update: () -> Unit, modifier: Modifier = Modifier) {
    val release = state.release ?: return
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Versión ${release.version} disponible", Modifier.weight(1f),
                    color = DeepBlue, style = MaterialTheme.typography.titleSmall)
                SecondaryAction("Actualizar", update, enabled = !state.openingDownload, icon = Symbol.Download)
            }
            state.message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
