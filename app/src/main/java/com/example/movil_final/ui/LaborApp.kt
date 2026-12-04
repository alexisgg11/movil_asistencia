package com.example.movil_final.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.movil_final.domain.LaborSession
import com.example.movil_final.ui.theme.NavigationSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val PDF = "application/pdf"
internal const val EXCEL = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
internal data class DocumentFile(val name: String, val type: String, val bytes: ByteArray)
internal typealias SaveDocument = (DocumentFile) -> Unit

@Composable
fun LaborApp(model: LaborViewModel, updateNotice: @Composable (Modifier) -> Unit = {}) {
    val state by model.state.collectAsStateWithLifecycle()
    val account = state.session
    val snackbar = remember { SnackbarHostState() }
    val save = documentSaver(model::notify)
    val qrToken = if (account == null || state.tab == LaborTab.QR) state.remembered?.token else null
    LaunchedEffect(qrToken) { qrToken?.let { model.keepQr(it) } }
    LaunchedEffect(state.message, account) {
        val message = state.message ?: return@LaunchedEffect
        if (account != null) {
            snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
            model.clearMessage(message)
        }
    }
    Scaffold(
        topBar = { if (account != null) LaborHeader(account, state.tab, !state.busy, model::logout) },
        bottomBar = { if (account != null) LaborNavigation(account, state.tab, !state.busy, model::select) },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                if (account != null) updateNotice(Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
                if (state.busy && account != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                when {
                    account == null -> LaborLogin(state, model::login, updateNotice)
                    state.tab == LaborTab.SCANNER -> LaborReader(state, model)
                    state.tab == LaborTab.PEOPLE -> LaborPeopleScreen(state, model, save)
                    state.tab == LaborTab.HISTORY -> LaborHistoryScreen(state, model, save, own = !account.canReport)
                    state.tab == LaborTab.PANEL -> LaborHistoryScreen(state, model, save, own = false, dashboard = true)
                    state.tab == LaborTab.PROFILE -> LaborProfileScreen(state, model, save)
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeading("Mi QR")
                        PersonalQrCard(state.qr, state.qrError)
                    }
                }
            }
        }
    }
}

@Composable
private fun LaborHeader(account: LaborSession, tab: LaborTab, enabled: Boolean, logout: () -> Unit) {
    Surface(color = Color.White) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                LaborBrand()
                Column(Modifier.weight(1f)) {
                    Text("Asistencia QR", style = MaterialTheme.typography.titleSmall, color = DeepBlue,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subtitle = when {
                        tab == LaborTab.SCANNER -> "Puesto de asistencia"
                        account.canManage -> "Administración"
                        else -> account.name
                    }
                    Text(subtitle, color = MutedBlue, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = logout, enabled = enabled,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.secondary)) {
                    AppIcon(Symbol.Logout, Modifier.size(20.dp), LocalContentColor.current, "Cerrar sesión")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun LaborNavigation(account: LaborSession, current: LaborTab, enabled: Boolean, select: (LaborTab) -> Unit) {
    val tabs = buildList {
        if (account.canScan) add(LaborTab.SCANNER)
        if (account.personal) add(LaborTab.QR)
        if (account.personal || account.canReport) add(LaborTab.HISTORY)
        if (account.canReport) add(LaborTab.PANEL)
        if (account.canManage) add(LaborTab.PEOPLE)
        if (account.personal || !account.canReport) add(LaborTab.PROFILE)
    }
    Surface(color = Color.White) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
                for (tab in tabs) {
                    val symbol = when (tab) {
                        LaborTab.SCANNER, LaborTab.QR -> Symbol.Qr
                        LaborTab.HISTORY -> Symbol.Clock
                        LaborTab.PANEL -> Symbol.Panel
                        LaborTab.PEOPLE, LaborTab.PROFILE -> Symbol.Group
                    }
                    val selected = tab == current
                    val color = if (selected) MaterialTheme.colorScheme.primary else MutedBlue
                    Column(
                        Modifier.weight(1f).heightIn(min = 66.dp)
                            .selectable(selected, enabled = enabled, role = Role.Tab) { select(tab) }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    ) {
                        Box(
                            Modifier.size(width = 55.dp, height = 27.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) NavigationSelection else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIcon(symbol, Modifier.size(19.dp), color)
                        }
                        Text(tab.label, color = color, style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight(620) else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun LaborLogin(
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

@Composable
private fun LaborBrand() {
    Surface(Modifier.size(36.dp), color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(9.dp)) {
        Box(contentAlignment = Alignment.Center) { AppIcon(Symbol.Qr, Modifier.size(22.dp)) }
    }
}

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

@Composable
private fun documentSaver(message: (String) -> Unit): SaveDocument {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<DocumentFile?>(null) }
    val write: (Uri?) -> Unit = { uri ->
        val item = file
        file = null
        if (uri != null && item != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(item.bytes) }
                    }.isSuccess
                }
                message(if (saved) "Archivo guardado." else "No se pudo guardar el archivo.")
            }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF), write)
    val excel = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(EXCEL), write)
    return { item ->
        if (file == null) {
            file = item
            runCatching { if (item.type == PDF) pdf.launch(item.name) else excel.launch(item.name) }
                .onFailure { file = null; message("No se pudo abrir el selector de archivos.") }
        }
    }
}

internal fun openBrowser(context: Context, url: String) {
    val address = Uri.parse(url)
    if (address.scheme == "https" || (com.example.movil_final.BuildConfig.DEBUG && address.scheme == "http")) {
        context.startActivity(Intent(Intent.ACTION_VIEW, address))
    }
}
