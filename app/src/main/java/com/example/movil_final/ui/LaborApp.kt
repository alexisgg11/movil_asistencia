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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.movil_final.domain.LaborSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val PDF = "application/pdf"
internal const val EXCEL = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
internal data class DocumentFile(val name: String, val type: String, val bytes: ByteArray)
internal typealias SaveDocument = (DocumentFile) -> Unit

@Composable
fun LaborApp(model: LaborViewModel) {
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
                if (state.busy && account != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                when {
                    account == null -> LaborLogin(state, model::login)
                    state.tab == LaborTab.SCANNER -> LaborReader(state, model)
                    state.tab == LaborTab.PEOPLE -> LaborPeopleScreen(state, model, save)
                    state.tab == LaborTab.HISTORY -> LaborHistoryScreen(state, model, save, own = !account.canReport)
                    state.tab == LaborTab.PANEL -> LaborHistoryScreen(state, model, save, own = false, dashboard = true)
                    state.tab == LaborTab.PROFILE -> LaborProfileScreen(state, model, save)
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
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
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LaborBrand()
            Column(Modifier.weight(1f)) {
                Text("Asistencia QR", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = DeepBlue)
                Text(account.name, color = MutedBlue, maxLines = 1, style = MaterialTheme.typography.bodySmall)
            }
            if (tab == LaborTab.PANEL || tab == LaborTab.PROFILE) {
                IconButton(logout, enabled = enabled) { AppIcon(Symbol.Logout, description = "Cerrar sesión") }
            }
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
    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            val symbol = when (tab) {
                LaborTab.SCANNER, LaborTab.QR -> Symbol.Qr
                LaborTab.HISTORY -> Symbol.Clock
                LaborTab.PANEL -> Symbol.Panel
                LaborTab.PEOPLE, LaborTab.PROFILE -> Symbol.People
            }
            val label = if (tab == LaborTab.HISTORY && !account.canReport && !account.canScan) "Mis asistencias" else tab.label
            NavigationBarItem(current == tab, { select(tab) }, enabled = enabled,
                colors = NavigationBarItemDefaults.colors(selectedIconColor = DeepBlue, selectedTextColor = DeepBlue,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MutedBlue, unselectedTextColor = MutedBlue),
                icon = { AppIcon(symbol) }, label = { Text(label, maxLines = 1) })
        }
    }
}

@Composable
private fun LaborLogin(state: LaborState, submit: (String, String) -> Unit) {
    val remembered = state.remembered
    var dni by rememberSaveable { mutableStateOf("") }
    var legacy by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    val owner = remembered?.dni ?: dni
    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            LaborBrand()
            Text("Asistencia QR", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (remembered == null) {
            Text("Inicia sesión", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = DeepBlue)
            DniField(dni, { dni = it }, !state.busy)
        } else {
            PersonalQrCard(state.qr, state.qrError)
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (legacy && remembered == null) {
            PasswordField(password, { password = it }, !state.busy)
            PrimaryAction("Ingresar al puesto", { submit(owner, password) }, Modifier.fillMaxWidth(),
                enabled = owner.length == 8 && password.isNotBlank() && !state.busy)
        } else {
            PinBoard(state.pinAttempt, owner.length == 8 && !state.busy) { submit(owner, it) }
        }
        if (remembered == null) {
            TextButton(onClick = { legacy = !legacy; password = "" }, enabled = !state.busy) {
                Text(if (legacy) "Usar clave de seis dígitos" else "Acceso del puesto")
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Clave de 6 dígitos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(List(6) { if (it < pin.length) "●" else "○" }.joinToString("  "),
            color = DeepBlue, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 5.dp))
        numbers.take(9).chunked(3).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { number ->
                    OutlinedButton({ press(number) }, Modifier.weight(1f).heightIn(min = 45.dp).testTag("clave-$number"),
                        enabled = enabled, shape = RoundedCornerShape(9.dp), contentPadding = PaddingValues(0.dp)) {
                        Text(number.toString(), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Spacer(Modifier.weight(1f))
            OutlinedButton({ press(numbers.last()) }, Modifier.weight(1f).heightIn(min = 45.dp)
                .testTag("clave-${numbers.last()}"), enabled = enabled, shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(0.dp)) {
                Text(numbers.last().toString(), style = MaterialTheme.typography.titleLarge)
            }
            TextButton({ pin = pin.dropLast(1) }, Modifier.weight(1f).heightIn(min = 45.dp), enabled = enabled) {
                Text("Borrar")
            }
        }
    }
}

@Composable
private fun LaborBrand() {
    Surface(Modifier.size(39.dp), color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(9.dp)) {
        Box(contentAlignment = Alignment.Center) { AppIcon(Symbol.Qr, Modifier.size(23.dp)) }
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
    Surface(color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (code == null) {
                Text(error ?: "Preparando tu código…", Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center)
            } else {
                val artwork = remember(code.content) { qrImage(code.content) }
                Box(Modifier.size(190.dp).background(Color.White, shape = RoundedCornerShape(11.dp)).padding(6.dp)) {
                    Image(artwork, "Código QR personal", Modifier.fillMaxSize())
                }
                val seconds = ((code.deadline - now + 999) / 1000).coerceAtLeast(1)
                Text("Se renueva en $seconds s", fontWeight = FontWeight.SemiBold)
                Text("Muestra el código en el lector del puesto.", style = MaterialTheme.typography.bodySmall)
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
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(item.bytes) }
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
