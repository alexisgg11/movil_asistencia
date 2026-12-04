package com.example.movil_final.ui.components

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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.model.LimaZone
import com.example.movil_final.ui.theme.Muted
import com.example.movil_final.ui.theme.Navy
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val DeepBlue = Navy
val MutedBlue = Muted
val SuccessGreen = Color(0xFF16764D)
internal val PagePadding = PaddingValues(horizontal = 18.dp, vertical = 17.dp)
private val spanish = Locale.forLanguageTag("es-PE")
private val dateFormat = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", spanish)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", spanish).withZone(LimaZone)

fun LocalDate.displayDate(): String = format(dateFormat).lowercase(spanish)
fun Instant.displayTime(): String = timeFormat.format(this)

@Composable
fun PrimaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                  enabled: Boolean = true, icon: Symbol? = null) {
    Button(onClick, modifier.heightIn(min = 44.dp), enabled, shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        icon?.let {
            AppIcon(it, Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text)
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                    enabled: Boolean = true, icon: Symbol? = null,
                    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
    OutlinedButton(onClick, modifier.heightIn(min = 44.dp), enabled, shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (icon != null && enabled) Color(0xFFC6D8EB) else MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = if (icon != null) MaterialTheme.colorScheme.secondary else DeepBlue,
            disabledContentColor = MutedBlue.copy(alpha = .6f)
        ),
        contentPadding = contentPadding) {
        icon?.let {
            AppIcon(it, Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text)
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
fun ContentCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp), color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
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
