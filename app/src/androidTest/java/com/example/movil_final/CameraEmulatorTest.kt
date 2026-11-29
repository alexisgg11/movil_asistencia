package com.example.movil_final

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelProvider
import com.example.movil_final.ui.LaborViewModel
import com.example.movil_final.data.HttpLaborRepository
import com.example.movil_final.data.QrCodec
import com.example.movil_final.domain.RangeFilter
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraEmulatorTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val folder get() = requireNotNull(instrumentation.targetContext.getExternalFilesDir(null))

    @Test
    fun readsMobileAndCardThroughCamera() {
        assumeTrue(args.getString("runCamera") == "true")
        val api = HttpLaborRepository(requireNotNull(args.getString("api")))
        val adminDni = requireNotNull(args.getString("adminDni"))
        val adminPassword = requireNotNull(args.getString("adminPassword"))
        val mobileDni = requireNotNull(args.getString("employeeDni"))
        val cardDni = requireNotNull(args.getString("cardDni"))
        File(folder, "camera-ready").delete()
        File(folder, "camera-phase").delete()
        val worker = runBlocking { api.login(mobileDni, requireNotNull(args.getString("employeePin")), null) }
        val mobile = runBlocking { api.personalQr(requireNotNull(worker.qrToken)) }
        val code = QrCodec.encode(mobile.content, 300)
        val image = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.WHITE)
        for (y in 0 until code.height) for (x in 0 until code.width) {
            image.setPixel(x + 132, y + 362, if (code[x, y]) Color.BLACK else Color.WHITE)
        }
        present("CELULAR", image)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitDescription("Acceso del puesto")
            ui.onNodeWithContentDescription("Acceso del puesto").performClick()
            ui.onAllNodes(hasSetTextAction())[0].performTextInput(adminDni)
            ui.onAllNodes(hasSetTextAction())[1].performTextInput(adminPassword)
            ui.onNodeWithText("Ingresar al puesto").performClick()
            waitText("Marcar asistencia")

            waitText("Salida registrada")
            ui.onNodeWithText("Celular").assertExists()
            screenshot("camera-celular.png")
            click("Listo")
            click("Personas")
            waitText("Nueva persona")

            val admin = runBlocking { api.login(adminDni, adminPassword, null) }
            val pdf = runBlocking { api.cardPdf(admin, cardDni) }
            val pdfFile = File(folder, "camera-card.pdf").apply { writeBytes(pdf) }
            try {
                PdfRenderer(ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                    renderer.openPage(0).use { page ->
                        val card = Bitmap.createBitmap(page.width * 6, page.height * 6, Bitmap.Config.ARGB_8888)
                        card.eraseColor(Color.WHITE)
                        page.render(card, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val frame = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
                        frame.eraseColor(Color.WHITE)
                        val side = card.width / 2
                        val left = card.width / 4
                        val top = (card.height * .856 - card.width * .4675).toInt()
                        Canvas(frame).drawBitmap(card, Rect(left, top, left + side, top + side),
                            Rect(132, 362, 432, 662), null)
                        card.recycle()
                        present("CARNE", frame)
                    }
                }
            } finally { pdfFile.delete() }
            click("Asistencia")
            waitText("Verificar carné")
            ui.waitUntil(25_000) {
                ui.onAllNodes(hasText("Confirmar salida") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            screenshot("camera-confirmacion.png")
            click("Confirmar salida")
            waitText("Salida registrada")
            ui.onNodeWithText("Carné QR").assertExists()
            screenshot("camera-carne.png")
            click("Listo")

            val today = LocalDate.now(ZoneId.of("America/Lima"))
            val mobileHistory = runBlocking { api.history(admin, RangeFilter(today, dni = mobileDni)) }
            val cardHistory = runBlocking { api.history(admin, RangeFilter(today, dni = cardDni)) }
            assertEquals("CELULAR", mobileHistory.rows.single().exit?.source)
            assertEquals("CARNE", cardHistory.rows.single().exit?.source)
            assertNotNull(mobileHistory.rows.single().entry)
            assertNotNull(cardHistory.rows.single().entry)

            click("Historial")
            waitText("Asistencias")
            screenshot("historial-final.png")
            click("Personas")
            waitText("Nueva persona")
            click("Rosa Prueba Carné")
            waitText("Ficha del trabajador")
            ui.waitUntil(20_000) {
                ui.onAllNodes(hasText("Horario") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            screenshot("ficha-final.png")
            click("Horario")
            waitDescription("Editar horario")
            screenshot("horario-final.png")
        }
        File(folder, "camera-phase").writeText("FIN")
    }

    @Test
    fun approvedScreens() {
        assumeTrue(args.getString("runVisual") == "true")
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            waitDescription("Acceso del puesto")
            ui.onNodeWithContentDescription("Acceso del puesto").performClick()
            ui.onAllNodes(hasSetTextAction())[0].performTextInput(requireNotNull(args.getString("adminDni")))
            ui.onAllNodes(hasSetTextAction())[1].performTextInput(requireNotNull(args.getString("adminPassword")))
            ui.onNodeWithText("Ingresar al puesto").performClick()
            waitText("Marcar asistencia")
            click("Personas")
            waitText("Nueva persona")
            click("Rosa Prueba Carné")
            waitText("Ficha del trabajador")
            waitDescription("Foto de Rosa Prueba Carné")
            awaitData(activity)
            ui.waitUntil(25_000) {
                ui.onAllNodes(hasText("Editar") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            screenshot("ficha-final.png")
            click("Horario")
            ui.waitUntil(25_000) {
                ui.onAllNodes(hasContentDescription("Descargar PDF") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            awaitData(activity)
            screenshot("horario-final.png")
            ui.onNodeWithText("Sáb").performTouchInput { longClick() }
            waitDescription("Cerrar horario")
            screenshot("horario-ampliado-final.png")
            ui.onNodeWithContentDescription("Cerrar horario").performClick()
            click("Cerrar")
            click("Panel")
            waitText("Rosa Prueba Carné")
            awaitData(activity)
            screenshot("panel-final.png")
            click("Historial")
            waitText("Rosa Prueba Carné")
            awaitData(activity)
            screenshot("historial-final.png")
        }
    }

    private fun awaitData(activity: ActivityScenario<MainActivity>) {
        lateinit var model: LaborViewModel
        activity.onActivity { model = ViewModelProvider(it)[LaborViewModel::class.java] }
        var idleSince = SystemClock.elapsedRealtime()
        ui.waitUntil(30_000) {
            val now = SystemClock.elapsedRealtime()
            if (model.state.value.busy) idleSince = now
            now - idleSince >= 500
        }
        ui.waitForIdle()
    }

    private fun present(source: String, image: Bitmap) {
        try {
            File(folder, "camera-source.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { image.recycle() }
        File(folder, "camera-phase").writeText(source)
        val ready = File(folder, "camera-ready")
        val deadline = System.nanoTime() + 45_000_000_000L
        while (System.nanoTime() < deadline) {
            if (ready.exists() && ready.readText().trim() == source) return
            Thread.sleep(100)
        }
        fail("El host no presentó la imagen a la cámara del emulador.")
    }

    private fun click(text: String) {
        ui.waitUntil(25_000) { ui.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(hasText(text) and isEnabled()).performClick()
    }
    private fun waitText(text: String) {
        try {
            ui.waitUntil(30_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Throwable) {
            screenshot("camera-failure.png")
            throw error
        }
    }
    private fun waitDescription(text: String) {
        ui.waitUntil(25_000) { ui.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun screenshot(name: String) {
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            try { File(folder, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            finally { bitmap.recycle() }
        }
    }
}
