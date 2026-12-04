package com.example.movil_final.ui.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.LaborBrand
import com.example.movil_final.ui.components.LaborField
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.navigation.LaborState
import com.example.movil_final.ui.qr.PersonalQrCard

@Composable
internal fun LaborLogin(
    state: LaborState,
    submit: (String, String) -> Unit,
    updateNotice: @Composable (Modifier) -> Unit
) {
    val remembered = state.remembered
    var dni by rememberSaveable { mutableStateOf("") }
    var usePassword by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    val owner = remembered?.dni ?: dni
    val passwordMode = remembered == null && usePassword
    val focus = LocalFocusManager.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to Color(0xFFF4F7FB), .45f to Color.White)
        ).systemBarsPadding().imePadding()
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(start = 24.dp, end = 24.dp, top = if (remembered != null) 19.dp else 24.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (remembered != null) 9.dp else 12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                LaborBrand()
                Text("Asistencia QR", style = MaterialTheme.typography.titleSmall, color = DeepBlue)
            }
            updateNotice(Modifier)
            if (remembered == null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Inicia sesión", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = DeepBlue)
                    IconButton(
                        onClick = {
                            focus.clearFocus()
                            usePassword = !usePassword
                            password = ""
                        },
                        enabled = !state.busy,
                        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        AppIcon(Symbol.Exchange, description = if (passwordMode) "Usar clave de seis dígitos" else "Acceso del puesto")
                    }
                }
                LaborField("DNI", dni, { dni = it.filter { digit -> digit in '0'..'9' }.take(8) },
                    enabled = !state.busy, keyboard = KeyboardType.Number)
            } else {
                PersonalQrCard(state.qr, state.qrError)
            }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (passwordMode) {
                LaborField("Contraseña", password, { password = it.take(128) }, enabled = !state.busy,
                    keyboard = KeyboardType.Password, transformation = PasswordVisualTransformation())
                PrimaryAction("Ingresar al puesto", { submit(owner, password) }, Modifier.fillMaxWidth(),
                    enabled = owner.length == 8 && password.isNotBlank() && !state.busy)
            } else {
                Spacer(Modifier.weight(1f))
                PinBoard(state.pinAttempt, owner.length == 8 && !state.busy) { submit(owner, it) }
            }
        }
    }
}

@Composable
private fun PinBoard(attempt: Int, enabled: Boolean, submit: (String) -> Unit) {
    val numbers = remember(attempt) { (0..9).shuffled() }
    var pin by remember(attempt) { mutableStateOf("") }
    fun press(value: Int) {
        if (pin.length >= 6) return
        pin += value.toString()
        if (pin.length == 6) submit(pin)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Clave de 6 dígitos", style = MaterialTheme.typography.titleSmall, color = DeepBlue)
        Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            repeat(6) { index ->
                Surface(Modifier.size(13.dp), shape = RoundedCornerShape(100),
                    color = if (index < pin.length) DeepBlue else Color.White,
                    border = BorderStroke(1.5.dp, if (index < pin.length) DeepBlue else Color(0xFF84A1BE))) {}
            }
        }
        numbers.take(9).chunked(3).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { number ->
                    PinKey(number, Modifier.weight(1f), enabled) { press(number) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Spacer(Modifier.weight(1f))
            PinKey(numbers.last(), Modifier.weight(1f), enabled) { press(numbers.last()) }
            TextButton({ pin = pin.dropLast(1) }, Modifier.weight(1f).heightIn(min = 45.dp), enabled = enabled) {
                AppIcon(Symbol.Backspace, description = "Borrar")
            }
        }
    }
}

@Composable
private fun PinKey(number: Int, modifier: Modifier, enabled: Boolean, press: () -> Unit) {
    OutlinedButton(press, modifier.heightIn(min = 45.dp).testTag("clave-$number"), enabled = enabled,
        shape = RoundedCornerShape(9.dp), contentPadding = PaddingValues(0.dp),
        border = BorderStroke(1.dp, Color(0xFFD8E4F0)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFF5F8FD),
            contentColor = DeepBlue, disabledContainerColor = Color(0xFFF5F8FD), disabledContentColor = MutedBlue)) {
        Text(number.toString(), fontSize = 21.sp, fontWeight = FontWeight(630))
    }
}
