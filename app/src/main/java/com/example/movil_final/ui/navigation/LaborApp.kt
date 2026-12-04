package com.example.movil_final.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.movil_final.domain.model.LaborSession
import com.example.movil_final.ui.attendance.LaborReader
import com.example.movil_final.ui.components.AppIcon
import com.example.movil_final.ui.components.DeepBlue
import com.example.movil_final.ui.components.LaborBrand
import com.example.movil_final.ui.components.MutedBlue
import com.example.movil_final.ui.components.PagePadding
import com.example.movil_final.ui.components.SectionHeading
import com.example.movil_final.ui.components.Symbol
import com.example.movil_final.ui.export.documentSaver
import com.example.movil_final.ui.history.LaborHistoryScreen
import com.example.movil_final.ui.login.LaborLogin
import com.example.movil_final.ui.people.LaborPeopleScreen
import com.example.movil_final.ui.profile.LaborProfileScreen
import com.example.movil_final.ui.qr.PersonalQrCard
import com.example.movil_final.ui.theme.NavigationSelection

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
