package com.example.movil_final.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.LimaZone
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val DeepBlue = Color(0xFF102F50)
val MutedBlue = Color(0xFF506880)
val SuccessGreen = Color(0xFF15664F)
private val spanish = Locale.forLanguageTag("es-PE")
private val dateFormat = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", spanish)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", spanish).withZone(LimaZone)

fun LocalDate.displayDate(): String = format(dateFormat).lowercase(spanish)
fun Instant.displayTime(): String = timeFormat.format(this)

@Composable
fun PrimaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                  enabled: Boolean = true, icon: Symbol? = null) {
    Button(onClick, modifier.heightIn(min = 50.dp), enabled, shape = RoundedCornerShape(9.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        icon?.let {
            AppIcon(it)
            Spacer(Modifier.width(9.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                    enabled: Boolean = true, icon: Symbol? = null) {
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled, shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        icon?.let {
            AppIcon(it, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SectionHeading(text: String, refresh: (() -> Unit)? = null, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = DeepBlue)
        refresh?.let {
            IconButton(it, enabled = enabled) {
                AppIcon(Symbol.Refresh, description = "Actualizar")
            }
        }
    }
}

@Composable
fun ContentCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun EmptyCard(message: String) {
    ContentCard { Text(message, color = MutedBlue, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
fun DniField(dni: String, setDni: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(dni, { setDni(it.filter { digit -> digit in '0'..'9' }.take(8)) },
        Modifier.fillMaxWidth(), enabled = enabled, singleLine = true, label = { Text("DNI") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
}

@Composable
fun PasswordField(password: String, setPassword: (String) -> Unit, enabled: Boolean, creating: Boolean = false) {
    OutlinedTextField(password, { if (it.length <= 128) setPassword(it) }, Modifier.fillMaxWidth(), enabled = enabled,
        singleLine = true, label = { Text("Contraseña") },
        supportingText = if (creating) { { Text("Al menos 12 caracteres") } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation())
}
