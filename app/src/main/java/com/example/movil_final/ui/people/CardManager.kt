package com.example.movil_final.ui.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.DeliveryStatus
import com.example.movil_final.domain.model.WorkerRecord
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.LaborAvatar
import com.example.movil_final.ui.components.LaborDialog
import com.example.movil_final.ui.components.LaborField
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.SecondaryAction
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.openBrowser
import com.example.movil_final.ui.components.workerPhoto
import com.example.movil_final.ui.export.DocumentFile
import com.example.movil_final.ui.export.PDF
import com.example.movil_final.ui.export.SaveDocument
import com.example.movil_final.ui.navigation.LaborState
import com.example.movil_final.ui.navigation.LaborViewModel

private enum class CardChange(val label: String, val warning: String) {
    Revoke("Revocar", "El QR de este carné dejará de funcionar para marcar asistencia."),
    Replace("Reemitir", "El QR anterior dejará de funcionar para marcar asistencia. Se generará un carné con un QR nuevo.")
}

private data class CardPhotoReview(val photo: String, val download: Boolean)

@Composable
internal fun CardManager(worker: WorkerRecord, state: LaborState, model: LaborViewModel, save: SaveDocument,
                        close: () -> Unit, update: (WorkerRecord) -> Unit) {
    val context = LocalContext.current
    var delivery by remember { mutableStateOf<DeliveryStatus?>(null) }
    var pendingChange by remember(worker.form.dni) { mutableStateOf<CardChange?>(null) }
    var photoReview by remember(worker.form.dni) { mutableStateOf<CardPhotoReview?>(null) }
    val profilePhoto = worker.photo?.takeIf { it != worker.officialPhoto }
    val picture = workerPhoto(worker, model)

    fun downloadPdf() {
        model.withAccount({ cardPdf(it, worker.form.dni) }) {
            save(DocumentFile("carne-${worker.form.dni}.pdf", PDF, it))
        }
    }

    LaborDialog("Acceso y carné", close, busy = state.busy, message = state.message, actions = {
        SecondaryAction("Cancelar", close, enabled = !state.busy)
        PrimaryAction(if (worker.activated) "Restablecer clave" else "Emitir y enviar", {
            model.withAccount({ invite(it, worker, worker.activated) }) {
                delivery = it
                if (!worker.activated) update(worker.copy(card = true))
            }
        }, enabled = !state.busy && worker.active && worker.form.email.isNotBlank() &&
            (worker.activated || worker.officialPhoto != null), icon = Symbol.Mail)
    }) {
        Surface(shape = RoundedCornerShape(9.dp), color = Color(0xFFF3F7FC),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LaborAvatar(picture, worker.name, 43)
                Column(Modifier.weight(1f)) {
                    Text(worker.name, color = DeepBlue, fontWeight = FontWeight.Bold)
                    worker.job?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        AccessStatus("Acceso a la app", if (worker.activated) "Activo" else "Sin activar")
        LaborField("Enviar a", worker.form.email, {}, enabled = false, trailing = Symbol.Mail)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AccessStatus("Carné QR", if (worker.card) "Vigente" else "Por emitir")
        if (profilePhoto != null) {
            SecondaryAction("Usar foto de perfil", { photoReview = CardPhotoReview(profilePhoto, download = false) },
                enabled = !state.busy && picture != null, icon = Symbol.Camera)
        } else if (worker.officialPhoto == null) {
            Text("Carga una foto oficial tocando el avatar de la ficha.", color = MutedBlue)
        } else if (!worker.activated) {
            Text("Se adjuntará el carné en PDF junto con el enlace de activación.", color = MutedBlue,
                style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val padding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            val hasCard = worker.card && !state.busy
            SecondaryAction("PDF", {
                if (profilePhoto == null) downloadPdf()
                else photoReview = CardPhotoReview(profilePhoto, download = true)
            }, Modifier.weight(.8f).semantics { contentDescription = "Descargar PDF" },
                enabled = hasCard && (profilePhoto == null || picture != null), icon = Symbol.Download,
                contentPadding = padding)
            SecondaryAction("Revocar", { pendingChange = CardChange.Revoke }, Modifier.weight(1.1f),
                enabled = hasCard, icon = Symbol.Lock, contentPadding = padding)
            SecondaryAction(if (worker.card) "Reemitir" else "Emitir", {
                if (worker.card) pendingChange = CardChange.Replace
                else model.withAccount({ card(it, worker, false) }, update)
            }, Modifier.weight(1.1f), enabled = !state.busy && worker.active && worker.officialPhoto != null,
                icon = Symbol.Exchange, contentPadding = padding)
        }
        delivery?.let { result ->
            Text(when (result.status) {
                "ENVIADO" -> "Correo enviado"
                "VISTA_PREVIA" -> "Invitación de prueba creada"
                else -> "Error de envío"
            }, fontWeight = FontWeight.SemiBold)
            result.previewUrl?.let { url ->
                TextButton(onClick = { openBrowser(context, url) }) { Text("Abrir enlace de prueba") }
            }
            if (result.status == "ERROR") {
                result.message?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodyMedium) }
                TextButton(onClick = { model.withAccount({ retryMail(it, worker) }) { delivery = it } }, enabled = !state.busy) {
                    Text("Reintentar envío")
                }
            }
        }
    }
    photoReview?.let { review ->
        val dismiss = { if (!state.busy) photoReview = null }
        LaborDialog("Validar foto del carné", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction(if (review.download) "Validar y descargar" else "Validar foto", {
                model.withAccount({ approvePhoto(it, worker.form.dni, review.photo) }) { result ->
                    update(result)
                    photoReview = null
                    if (review.download) downloadPdf()
                }
            }, enabled = !state.busy && review.photo == profilePhoto && picture != null)
        }) {
            LaborAvatar(picture, worker.name, 72)
            Text("Esta foto se usará en el carné. El QR vigente se conserva.", color = MutedBlue)
        }
    }
    pendingChange?.let { change ->
        val dismiss = { if (!state.busy) pendingChange = null }
        LaborDialog("¿${change.label} el carné?", dismiss, busy = state.busy, message = state.message, actions = {
            SecondaryAction("Cancelar", dismiss, enabled = !state.busy)
            PrimaryAction("${change.label} carné", {
                model.withAccount({
                    when (change) {
                        CardChange.Revoke -> revokeCard(it, worker)
                        CardChange.Replace -> card(it, worker, true)
                    }
                }) { result ->
                    update(result)
                    pendingChange = null
                }
            }, enabled = !state.busy)
        }) {
            Text(change.warning, color = MutedBlue, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AccessStatus(label: String, status: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = DeepBlue, fontWeight = FontWeight.Bold)
        Text(status, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
    }
}
