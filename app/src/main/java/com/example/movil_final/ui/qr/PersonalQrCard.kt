package com.example.movil_final.ui.qr

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.components.qrImage
import kotlinx.coroutines.delay

data class DisplayQr(val content: String, val deadline: Long)

@Composable
internal fun PersonalQrCard(qr: DisplayQr?, error: String?) {
    var now by remember(qr) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(qr) {
        while (qr != null && now < qr.deadline) {
            delay(230)
            now = SystemClock.elapsedRealtime()
        }
    }
    val code = qr?.takeIf { now < it.deadline }
    Surface(color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (code == null) {
                Text(error ?: "Preparando tu código…", Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center)
            } else {
                val artwork = remember(code.content) { qrImage(code.content) }
                Box(Modifier.size(197.dp).background(Color.White, shape = RoundedCornerShape(11.dp)).padding(2.dp)) {
                    Image(artwork, "Código QR personal", Modifier.fillMaxSize())
                }
                val seconds = ((code.deadline - now + 999) / 1000).coerceAtLeast(1)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(Symbol.Clock, Modifier.size(15.dp), color = Color(0xFF91CCF6))
                    Text("Se renueva en $seconds s", fontWeight = FontWeight.SemiBold)
                }
                LinearProgressIndicator(progress = { seconds / 30f }, Modifier.width(139.dp).height(4.dp),
                    color = Color(0xFF92CFF8), trackColor = Color(0xFF355776), gapSize = 0.dp, drawStopIndicator = {})
                Text("Muestra este código al lector del puesto.", color = Color(0xFFE3EEFB),
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}
