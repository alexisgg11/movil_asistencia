package com.example.movil_final.ui.dashboard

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
import androidx.compose.ui.unit.sp
import com.example.movil_final.domain.*
import com.example.movil_final.domain.model.LaborSummary
import com.example.movil_final.ui.components.DeepBlue

@Composable
internal fun PanelSummary(data: LaborSummary, singleDay: Boolean) {
    val present = data.onTime + data.late
    val fraction = if (data.scheduled == 0) 0f else (present.toFloat() / data.scheduled).coerceIn(0f, 1f)
    Surface(color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(if (singleDay) "Asistencia del día" else "Asistencia del período",
                color = Color(0xFFBAD8F5), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${(fraction * 100).toInt()}%", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge)
                Text(if (singleDay) "$present de ${data.scheduled} trabajadores" else "$present de ${data.scheduled} asistencias",
                    Modifier.weight(1f).alignByBaseline(), color = Color(0xFFECF5FF),
                    textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator(progress = { fraction }, Modifier.fillMaxWidth().height(4.dp),
                color = Color(0xFF8BCBF7), trackColor = Color(0xFF355776), gapSize = 0.dp, drawStopIndicator = {})
            HorizontalDivider(color = Color(0xFF345471))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, count) in listOf("A tiempo" to data.onTime, "Tardanzas" to data.late, "Inasistencias" to data.absent)) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(label, textAlign = TextAlign.Center, color = Color(0xFFC0D9F2),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
