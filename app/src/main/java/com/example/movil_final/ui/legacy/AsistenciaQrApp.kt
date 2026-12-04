package com.example.movil_final.ui.legacy

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.movil_final.domain.model.Role
import com.example.movil_final.domain.model.Session
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.ContentCard
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.DniField
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PasswordField
import com.example.movil_final.ui.components.PrimaryAction
import com.example.movil_final.ui.components.Symbol
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
fun AsistenciaQrApp(model: AppViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val session = state.session
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val stayAwake = when (state.section) {
        Section.JORNADA -> state.active != null
        Section.PERSONAL_QR -> state.personalQr != null
        else -> false
    }
    val view = LocalView.current
    DisposableEffect(view, stayAwake) {
        val previous = view.keepScreenOn
        if (stayAwake) view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
    val controlsEnabled = !state.busy && state.report == null
    val reportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX)) { uri ->
        if (uri == null) {
            model.discardReport()
        } else {
            model.saveReport { bytes ->
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("No se pudo abrir el destino")
                    output.use { it.write(bytes) }
                }
            }
        }
    }

    LaunchedEffect(state.report?.jornadaId) {
        val report = state.report?.takeUnless { it.launched } ?: return@LaunchedEffect
        model.reportLaunched()
        try {
            reportPicker.launch(report.filename)
        } catch (_: ActivityNotFoundException) {
            model.discardReport()
            snackbar.showSnackbar("No hay una aplicación disponible para guardar el Excel.")
        }
    }
    LaunchedEffect(state.message, session) {
        val message = state.message ?: return@LaunchedEffect
        if (session != null) {
            snackbar.showSnackbar(message)
            model.clearMessage(message)
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (session != null) {
                SessionHeader(session, controlsEnabled, model::logOut)
            }
        },
        bottomBar = {
            if (session != null) {
                val sections = if (session.role == Role.ADMINISTRADOR) {
                    listOf(Section.JORNADA, Section.PANEL, Section.PEOPLE)
                } else {
                    listOf(Section.PERSONAL_QR, Section.HISTORY)
                }
                BottomNavigation(sections, state.section, controlsEnabled, model::select)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                if (state.busy && session != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                when {
                    session == null -> LoginScreen(state.busy, state.message, model::logIn)
                    else -> when (state.section) {
                        Section.PANEL -> DashboardScreen(state.dashboard, controlsEnabled, model::selectDate,
                            model::refresh, model::prepareReport)
                        Section.JORNADA -> JornadaScreen(state, model)
                        Section.PEOPLE -> PeopleScreen(state, model)
                        Section.PERSONAL_QR -> PersonalQrScreen(state, model)
                        Section.HISTORY -> HistoryScreen(state.history, controlsEnabled, model::refresh)
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHeader(session: Session, enabled: Boolean, logout: () -> Unit) {
    Surface(color = Color.White) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandMark(42)
                Column(Modifier.weight(1f)) {
                    Text("Asistencia QR", style = MaterialTheme.typography.titleMedium, color = DeepBlue,
                        fontWeight = FontWeight.SemiBold)
                    Text(session.name, style = MaterialTheme.typography.bodySmall, color = MutedBlue,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(logout, enabled = enabled) { AppIcon(Symbol.Logout, description = "Cerrar sesión") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun BottomNavigation(sections: List<Section>, current: Section, enabled: Boolean, select: (Section) -> Unit) {
    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
        sections.forEach { section ->
            NavigationBarItem(selected = current == section, onClick = { select(section) }, enabled = enabled,
                label = { Text(section.title) }, icon = {
                    val symbol = when (section) {
                        Section.PANEL -> Symbol.Panel
                        Section.JORNADA, Section.PERSONAL_QR -> Symbol.Qr
                        Section.PEOPLE -> Symbol.People
                        Section.HISTORY -> Symbol.Clock
                    }
                    AppIcon(symbol)
                }, colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = DeepBlue,
                    unselectedIconColor = MutedBlue, unselectedTextColor = MutedBlue))
        }
    }
}

@Composable
private fun LoginScreen(busy: Boolean, message: String?, submit: (String, String) -> Unit) {
    var dni by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 34.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandMark(58)
            Text("Asistencia QR", fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold, color = DeepBlue)
            Text("Control de jornadas y marcaciones", style = MaterialTheme.typography.bodyLarge, color = MutedBlue)
        }
        ContentCard {
            Text("Iniciar sesión", style = MaterialTheme.typography.titleLarge, color = DeepBlue)
            DniField(dni, { dni = it }, !busy)
            PasswordField(password, { password = it }, !busy)
            message?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
            }
            PrimaryAction(if (busy) "Ingresando…" else "Ingresar", {
                focus.clearFocus()
                submit(dni, password)
            }, Modifier.fillMaxWidth(), enabled = !busy && dni.length == 8 && password.isNotBlank())
        }
    }
}

@Composable
private fun BrandMark(size: Int) {
    Surface(Modifier.size(size.dp), shape = RoundedCornerShape(12.dp), color = DeepBlue, contentColor = Color.White) {
        Box(contentAlignment = Alignment.Center) { AppIcon(Symbol.Qr, Modifier.size((size * 0.55f).dp)) }
    }
}
