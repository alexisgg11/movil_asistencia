package com.example.movil_final.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val fieldShape = RoundedCornerShape(7.dp)

@Composable
internal fun LaborDialog(
    title: String,
    close: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    busy: Boolean = false,
    message: String? = null,
    scrollKey: Any? = Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = androidx.compose.runtime.key(scrollKey) { rememberScrollState() }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = !busy
        )
    ) {
        val focus = LocalFocusManager.current
        BoxWithConstraints(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = maxHeight),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(15.dp)
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 53.dp).padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, Modifier.weight(1f).semantics { heading() }, color = DeepBlue,
                            style = MaterialTheme.typography.titleMedium)
                        IconButton({ focus.clearFocus(); close() }, Modifier.size(40.dp), enabled = !busy) {
                            AppIcon(Symbol.Close, Modifier.size(19.dp), MutedBlue, "Cerrar diálogo")
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll)
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )
                    message?.let {
                        Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    HorizontalDivider(color = Color(0xFFEDF0F4))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 61.dp).padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                }
            }
        }
    }
}

@Composable
internal fun LaborTabs(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val active = selected == index
            Column(
                Modifier.weight(1f)
                    .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.White)
                    .selectable(active, role = Role.Tab) { change(index) }
            ) {
                Box(Modifier.fillMaxWidth().heightIn(min = 41.dp).padding(horizontal = 5.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) MaterialTheme.colorScheme.primary else Color(0xFF1C638F),
                        fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxWidth().height(2.dp), contentAlignment = Alignment.BottomCenter) {
                    HorizontalDivider(thickness = if (active) 2.dp else 1.dp,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
internal fun LaborSegments(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    Surface(color = Color(0xFFE8EFF7), shape = fieldShape) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                Surface(
                    Modifier.weight(1f).clip(fieldShape).selectable(active, role = Role.Tab) { change(index) },
                    color = if (active) Color.White else Color.Transparent,
                    shape = fieldShape,
                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
                ) {
                    Box(Modifier.heightIn(min = 37.dp).padding(horizontal = 6.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) MaterialTheme.colorScheme.primary else MutedBlue,
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun LaborField(
    label: String,
    value: String,
    change: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    hint: String? = null,
    error: String? = null,
    leading: Symbol? = null,
    trailing: Symbol? = null,
    suffix: String? = null,
    help: (() -> Unit)? = null,
    showLabel: Boolean = true,
    transformation: VisualTransformation = VisualTransformation.None
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (showLabel) FieldLabel(label, help)
        BasicTextField(
            value, change, Modifier.fillMaxWidth().semantics { contentDescription = label },
            enabled = enabled, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            visualTransformation = transformation,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = if (enabled) DeepBlue else MutedBlue, fontWeight = FontWeight(530)),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { input ->
                FieldSurface(enabled, error != null, search = leading == Symbol.Search) {
                    leading?.let { AppIcon(it, Modifier.size(18.dp), MaterialTheme.colorScheme.primary) }
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && hint != null) {
                            Text(hint, color = MutedBlue, style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        input()
                    }
                    trailing?.let { AppIcon(it, Modifier.size(16.dp), MutedBlue) }
                    suffix?.let { Text(it, color = MutedBlue, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        )
        FieldError(error)
    }
}

@Composable
internal fun LaborSelect(
    label: String,
    value: String?,
    open: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    hint: String = "Seleccionar",
    symbol: Symbol = Symbol.Down,
    stacked: Boolean = false,
    error: String? = null,
    leadingContent: (@Composable () -> Unit)? = null
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!stacked) FieldLabel(label)
        Box(Modifier.fillMaxWidth().clip(fieldShape).clickable(enabled = enabled, role = Role.Button, onClick = open)
            .semantics { contentDescription = label }) {
            FieldSurface(enabled, error != null) {
                leadingContent?.invoke()
                Column(Modifier.weight(1f)) {
                    if (stacked) Text(label, color = MutedBlue, style = MaterialTheme.typography.bodySmall)
                    Text(value ?: hint, color = if (enabled && value != null) DeepBlue else MutedBlue,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AppIcon(symbol, Modifier.size(16.dp), color = if (enabled) MaterialTheme.colorScheme.primary else MutedBlue)
            }
        }
        FieldError(error)
    }
}

@Composable
private fun FieldSurface(enabled: Boolean, invalid: Boolean, search: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Surface(
        color = if (enabled) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        shape = fieldShape,
        border = BorderStroke(1.dp, when {
            invalid -> MaterialTheme.colorScheme.error
            search -> Color(0xFFCAD7E4)
            else -> Color(0xFFD1DBE6)
        })
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (search) 47.dp else 44.dp)
                .padding(horizontal = if (search) 13.dp else 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (search) 9.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
internal fun FieldLabel(label: String, help: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontWeight = FontWeight(550), style = MaterialTheme.typography.labelMedium, color = Color(0xFF30465D))
        help?.let {
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(13.dp)).clickable(role = Role.Button, onClick = it),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(Symbol.Information, Modifier.size(17.dp), MaterialTheme.colorScheme.primary, "Ayuda de $label")
            }
        }
    }
}

@Composable
private fun FieldError(error: String?) {
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}
