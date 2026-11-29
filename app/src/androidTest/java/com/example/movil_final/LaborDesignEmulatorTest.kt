package com.example.movil_final

import android.app.Instrumentation
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.movil_final.data.HttpLaborRepository
import com.example.movil_final.domain.RangeFilter
import com.example.movil_final.ui.compactDate
import com.example.movil_final.ui.displayDate
import com.example.movil_final.ui.localToday
import com.example.movil_final.ui.periodText
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaborDesignEmulatorTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val dialog = hasAnyAncestor(isDialog())
    private val dropdown = hasAnyAncestor(isPopup())

    @Test
    fun followsApprovedAttendanceAndPeopleDesign() {
        assumeTrue("Ejecutar con una base local de demostración.", args.getString("runDesign") == "true")
        val dni = requireNotNull(args.getString("adminDni"))
        val password = requireNotNull(args.getString("adminPassword"))
        val api = HttpLaborRepository(requireNotNull(args.getString("api")))
        val workerName = requireNotNull(args.getString("workerName"))
        val newDni = requireNotNull(args.getString("newDni"))
        val admin = runBlocking { api.login(dni, password, null) }
        val originalPolicy = requireNotNull(runBlocking { api.policy(admin) })
        val today = localToday()
        val firstDay = today.minusDays(4)

        ActivityScenario.launch(MainActivity::class.java).use {
            try {
                waitText("Inicia sesión")
                screenshot("01-inicio")
                ui.onNodeWithContentDescription("Acceso del puesto").performClick()
                setField("DNI", dni)
                ui.onAllNodes(hasSetTextAction())[1].performTextInput(password)
                click("Ingresar al puesto")
                waitText("Marcar asistencia")
                description("Cámara de asistencia").assertIsDisplayed()
                screenshot("02-puesto")

                click("Historial")
                waitText(workerName)
                assertAbove(hasText("Descargar Excel"), hasText(today.compactDate()))
                ui.onAllNodesWithText("Operaciones").assertCountEquals(0)
                screenshot("03-asistencias")
                click(today.compactDate())
                waitText("Seleccionar fechas")
                click("Rango")
                if (firstDay.month != today.month) {
                    description("Mes anterior", dialog).performClick()
                    description(firstDay.displayDate(), dialog).performClick()
                    description("Mes siguiente", dialog).performClick()
                } else {
                    description(firstDay.displayDate(), dialog).performClick()
                }
                description(today.displayDate(), dialog).performClick()
                ui.onNode(hasText(periodText(firstDay, today)) and dialog).assertIsDisplayed()
                screenshot("04-selector-periodo")
                click("Aplicar", dialog)
                waitText(periodText(firstDay, today))
                click(workerName, hasText("Tardanza") or hasText("Asistencia"))
                waitText("Detalle de asistencia")
                val entry = ui.onNode(hasText("Entrada") and dialog).getUnclippedBoundsInRoot()
                val exit = ui.onNode(hasText("Salida") and dialog).getUnclippedBoundsInRoot()
                assertEquals(entry.top.value, exit.top.value, 2f)
                assertTrue(entry.left < exit.left)
                screenshot("05-detalle-asistencia")
                click("Cerrar", dialog)

                click("Panel")
                ui.onNode(hasContentDescription("Cerrar sesión") and hasClickAction()).assertIsDisplayed()
                ui.onAllNodesWithText("Cerrar sesión").assertCountEquals(0)
                waitText("Asistencia del día")
                waitText(workerName)
                assertSelectedNavigation("Panel")
                screenshot("06-panel")
                click("Semana")
                waitText("Asistencias en 7 días")
                val trend = hasContentDescription("A tiempo ", substring = true) and
                    hasContentDescription("Tardanza ", substring = true) and
                    hasContentDescription("Inasistencia ", substring = true)
                waitNode(trend)
                ui.onNode(trend).performScrollTo()
                screenshot("06-panel-semana")
                ui.onNode(trend).performTouchInput { click(center) }
                waitText(periodText(today.minusDays(3), today.minusDays(3)))
                screenshot("06-panel-semana-detalle")
                click("Mes")
                waitText("Asistencias del mes")
                waitNode(trend and hasContentDescription("Sem. 1", substring = true))
                ui.onNode(trend).performScrollTo()
                screenshot("06-panel-mes")
                click("Día")
                waitText("Asistencias del día")
                click("Exportar")
                waitText("Exportar asistencias")
                screenshot("07-exportar")
                click("Cancelar", dialog)

                click("Personas")
                waitText(workerName)
                description("Foto de $workerName").assertIsDisplayed()
                screenshot("08-personas")
                click(workerName)
                waitText("Ficha del trabajador")
                description("Foto de $workerName", dialog).assertIsDisplayed()
                waitNode(hasText("Editar") and dialog and isEnabled())
                ui.onAllNodes(hasText("Permiso de portería", substring = true) and dialog).assertCountEquals(0)
                ui.onAllNodes(hasText("Código de trabajador", substring = true) and dialog).assertCountEquals(0)
                screenshot("09-ficha")
                click("Historial", dialog)
                waitText("Descargar Excel")
                assertAbove(hasText("Descargar Excel") and dialog, hasText(today.compactDate()) and dialog)
                screenshot("10-historial-ficha")
                click("Horario", dialog)
                waitText("Horario semanal")
                waitText("Lun", dialog)
                description("Descargar PDF", dialog and isEnabled()).assertIsDisplayed()
                screenshot("11-horario")
                description("Editar horario", dialog).performClick()
                waitText("Editar horario", dialog)
                click("Horario fijo", dialog)
                screenshot("12-editar-horario")
                click("Personalizado", dialog)
                screenshot("13-horario-personalizado")
                click("Cancelar", dialog)
                click("Cerrar", dialog)

                click("Nueva persona")
                waitText("Nueva persona", dialog)
                screenshot("14-nueva-persona")
                click("Siguiente", dialog)
                waitText("Ingresa los ocho dígitos del DNI.")
                setField("DNI", newDni)
                setField("Nombres", "Elena3")
                waitText("Usa letras, espacios, guiones o apóstrofos.")
                setField("Nombres", "Elena")
                setField("Apellidos", "Prueba Visual")
                click("Siguiente", dialog)
                screenshot("15-nueva-persona-laboral")
                description("Cargo", dialog).assertIsNotEnabled()
                description("Área", dialog).performClick()
                click("Operaciones", dropdown)
                description("Cargo", dialog and isEnabled()).performClick()
                click("Analista de operaciones", dropdown)
                click("Siguiente", dialog)
                ui.onNode(hasText("+51") and dialog).assertExists()
                ui.onNode(hasText("🇵🇪") and dialog, useUnmergedTree = true).assertIsDisplayed()
                screenshot("16-nueva-persona-contacto")
                setField("Teléfono", "123")
                waitNode(hasText("9 dígitos para un móvil o 8 para un fijo", substring = true))
                setField("Teléfono", "9900001670")
                waitText("Máximo 9 dígitos.")
                setField("Teléfono", "990000167")
                setField("Correo electrónico", "sin-arroba")
                waitText("Ingresa un correo válido.")
                setField("Correo electrónico", "prueba.visual@example.com")
                description("Código", dialog).performScrollTo().performClick()
                waitText("Código de país")
                setField("Buscar país o código", "Perú")
                waitText("Perú", dialog)
                screenshot("17-prefijo-telefonico")
                click("Perú", dialog)
                description("Distrito", dialog).performScrollTo().performClick()
                waitText("Seleccionar distrito")
                setField("Buscar distrito", "Pueblo Libre")
                val district = hasText("Pueblo Libre") and hasText("Lima") and hasClickAction()
                screenshotWhen(district, "18-selector-distrito")
                ui.onNode(district).performScrollTo().performClick()
                setField("Dirección", "Av. De la Prueba 120")
                click("Guardar", dialog)
                waitText("Guardar nueva persona")
                assertEquals(0L, runBlocking { api.workers(admin, newDni, 1).total })
                screenshot("19-confirmar-alta")
                click("Cancelar", inDialog("Guardar nueva persona"))
                click("Guardar", dialog)
                waitText("Guardar nueva persona")
                click("Guardar", inDialog("Guardar nueva persona"))
                waitText("Ficha del trabajador")
                val created = runBlocking { api.workers(admin, newDni, 1).rows.single() }
                assertEquals("Pueblo Libre", created.form.district)
                assertEquals("Lima", runBlocking { api.districts(admin, "Pueblo Libre") }
                    .single { it.id == created.form.districtId }.province)

                click("Editar", dialog)
                waitText("Editar datos")
                screenshot("20-editar-persona")
                ui.onNode(hasContentDescription("DNI") and dialog).assertIsNotEnabled()
                click("Cancelar", dialog)
                click("Desactivar", dialog)
                waitText("Desactivar trabajador")
                click("Desactivar", inDialog("Desactivar trabajador"))
                waitText("Activar", dialog)
                assertTrue(!runBlocking { api.workers(admin, newDni, 1).rows.single().active })
                click("Activar", dialog)
                waitText("Activar trabajador")
                click("Activar", inDialog("Activar trabajador"))
                waitText("Desactivar", dialog)
                assertTrue(runBlocking { api.workers(admin, newDni, 1).rows.single().active })
                click("Cerrar", dialog)

                description("Configuración de asistencias").performClick()
                waitText("Configuración de asistencias", dialog)
                val mapAvailable = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Mapa disponible")
                description("Mapa de la sede", dialog and mapAvailable).assertIsDisplayed()
                screenshot("21-configuracion")
                description("Ayuda de Abrir asistencia", dialog).performClick()
                waitText("Entendido", dialog)
                screenshot("22-ayuda-asistencia")
                click("Entendido", dialog)
                click("Cambiar ubicación", dialog)
                waitText("Nombre de la sede", dialog)
                setField("Nombre de la sede", "Sede central de prueba")
                setField("Radio permitido", "125")
                description("Mapa de la sede", inDialog("Nombre de la sede") and mapAvailable)
                    .performTouchInput { click(Offset(width * .73f, height * .39f)) }
                screenshot("23-ubicacion")
                click("Confirmar ubicación", dialog)
                click("Guardar", dialog)
                ui.waitUntil(20_000) { ui.onAllNodesWithText("Configuración de asistencias").fetchSemanticsNodes().isEmpty() }
                val policy = requireNotNull(runBlocking { api.policy(admin) })
                assertEquals("Sede central de prueba", policy.location)
                assertEquals(125, policy.radius)
                assertTrue(abs(policy.latitude - originalPolicy.latitude) +
                    abs(policy.longitude - originalPolicy.longitude) > 0.00001)
                click("Panel")
                description("Cerrar sesión", isEnabled()).performClick()
                waitText("Inicia sesión")
            } catch (error: Throwable) {
                screenshot("fallo")
                throw error
            }
        }
    }

    @Test
    fun opensQrAndKeepsPersonalHistoryScoped() {
        assumeTrue(args.getString("runDesignWorker") == "true")
        val dni = requireNotNull(args.getString("employeeDni"))
        val pin = requireNotNull(args.getString("employeePin"))
        fun enterPin() = pin.forEach { ui.onNodeWithTag("clave-$it").performClick() }

        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("Inicia sesión")
            setField("DNI", dni)
            enterPin()
            description("Código QR personal").assertIsDisplayed()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            description("Código QR personal").assertIsDisplayed()
            ui.onAllNodesWithText("Mi QR").assertCountEquals(0)
            screenshot("24-qr-con-sesion")
            enterPin()
            click("Mi perfil")
            waitText("Información laboral")
            assertAbove(hasText("Datos personales"), hasText("Información laboral"))
            screenshot("25-perfil")
            description("Horario semanal", isEnabled()).performClick()
            waitText("Horario semanal", dialog)
            screenshot("27-horario-perfil")
            click("Cerrar", dialog)
            click("Historial")
            waitText("Tardanza")
            assertAbove(hasText("Descargar Excel"), hasText(localToday().compactDate()))
            ui.onAllNodesWithText("Rosa Prueba Carné").assertCountEquals(0)
            screenshot("26-mis-asistencias")
            click("Mi perfil")
            description("Cerrar sesión", isEnabled()).performClick()
            waitText("Inicia sesión")
        }
    }

    @Test
    fun readsPublishedRailwayDataFromAndroid() {
        assumeTrue(args.getString("runRailway") == "true")
        val origin = requireNotNull(args.getString("api"))
        assertEquals(origin, BuildConfig.API_BASE_URL)
        val dni = requireNotNull(args.getString("adminDni"))
        val password = requireNotNull(args.getString("adminPassword"))
        val api = HttpLaborRepository(origin)
        val admin = runBlocking { api.login(dni, password, null) }
        try {
            assertTrue(admin.canManage && admin.canReport)
            val today = localToday()
            val filter = RangeFilter(today)
            val data = runBlocking { api.history(admin, filter) }
            assertTrue(runBlocking { api.districts(admin, "Pueblo Libre") }.any { it.province == "Lima" })
            val document = runBlocking { api.export(admin, filter, pdf = false) }
            assertEquals("PK", document.take(2).toByteArray().decodeToString())

            ActivityScenario.launch(MainActivity::class.java).use {
                waitText("Inicia sesión")
                ui.onNodeWithContentDescription("Acceso del puesto").performClick()
                setField("DNI", dni)
                ui.onAllNodes(hasSetTextAction())[1].performTextInput(password)
                click("Ingresar al puesto")
                waitText("Marcar asistencia")
                click("Panel")
                waitText("Asistencia del día")
                val fraction = if (data.scheduled == 0) 0f else (data.onTime + data.late).toFloat() / data.scheduled
                waitText("${(fraction * 100).toInt()}%")
                assertSelectedNavigation("Panel")
                click("Historial")
                waitText("Asistencias")
                assertAbove(hasText("Descargar Excel"), hasText(today.compactDate()))
                click(today.compactDate())
                waitText("Seleccionar fechas")
                click("Cancelar", dialog)
                click("Personas")
                waitText("Nueva persona")
                description("Configuración de asistencias", isEnabled()).assertIsDisplayed()
                val total = runBlocking { api.workers(admin, "", 1) }.total
                waitText("${if (total == 0L) 0 else 1}–${minOf(5L, total)} de $total")
                click("Panel")
                description("Cerrar sesión", isEnabled()).performClick()
                waitText("Inicia sesión")
            }
        } finally {
            runBlocking { api.logout(admin) }
        }
    }

    private fun assertAbove(first: SemanticsMatcher, second: SemanticsMatcher) {
        assertTrue(ui.onNode(first).getUnclippedBoundsInRoot().bottom <
            ui.onNode(second).getUnclippedBoundsInRoot().top)
    }

    private fun assertSelectedNavigation(label: String) {
        val selected = ui.onNode(hasText(label) and isSelected())
        val bounds = selected.getUnclippedBoundsInRoot()
        assertEquals(66f, (bounds.bottom - bounds.top).value, 1f)
        val pixels = selected.captureToImage().toPixelMap()
        val reference = Color(0xFF1474D4)
        assertTrue("La pestaña activa usa el azul de la referencia.", (0 until pixels.height).any { y ->
            (0 until pixels.width).any { x ->
                val pixel = pixels[x, y]
                abs(pixel.red - reference.red) < .04f && abs(pixel.green - reference.green) < .04f &&
                    abs(pixel.blue - reference.blue) < .04f
            }
        })
    }

    private fun inDialog(title: String): SemanticsMatcher =
        hasAnyAncestor(isDialog() and hasAnyDescendant(hasText(title)))

    private fun waitText(text: String, extra: SemanticsMatcher = isEnabled() or isNotEnabled()) {
        waitNode(hasText(text) and extra)
    }

    private fun waitNode(matcher: SemanticsMatcher) {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(text: String, extra: SemanticsMatcher = hasClickAction()) {
        val matcher = hasText(text) and hasClickAction() and isEnabled() and extra
        waitNode(matcher)
        val node = unique(matcher)
        node.performClick()
    }

    private fun description(text: String, extra: SemanticsMatcher = isEnabled() or isNotEnabled()): SemanticsNodeInteraction {
        val matcher = hasContentDescription(text) and extra
        waitNode(matcher)
        return unique(matcher)
    }

    private fun setField(label: String, value: String) {
        val matcher = hasContentDescription(label) and hasSetTextAction() and isEnabled()
        waitNode(matcher)
        unique(matcher, last = true).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(value)) }
    }

    private fun unique(matcher: SemanticsMatcher, last: Boolean = false): SemanticsNodeInteraction =
        ui.onAllNodes(matcher).let { if (last) it.onLast() else it.onFirst() }

    private fun screenshotWhen(matcher: SemanticsMatcher, name: String) {
        waitNode(matcher)
        screenshot(name)
    }

    private fun screenshot(name: String) {
        ui.waitForIdle()
        saveLaborScreenshot(instrumentation, name)
    }
}

internal fun saveLaborScreenshot(instrumentation: Instrumentation, name: String) {
    SystemClock.sleep(250)
    val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
    try {
        val dir = requireNotNull(instrumentation.targetContext.getExternalFilesDir("revision-pantallas"))
        File(dir, "$name.png").outputStream().use {
            screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    } finally {
        screenshot.recycle()
    }
}
