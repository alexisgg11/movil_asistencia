package com.example.movil_final

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.movil_final.data.HttpLaborRepository
import com.example.movil_final.data.QrCodec
import com.example.movil_final.data.StationLocation
import com.example.movil_final.domain.AttendanceFailure
import com.example.movil_final.domain.PunchLocation
import com.example.movil_final.domain.RangeFilter
import com.example.movil_final.ui.LaborViewModel
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaborEmulatorTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()

    @Test
    fun activatesOwnPinAndRecordsBothSources() {
        assumeTrue("Ejecutar con las fichas del entorno PostgreSQL de prueba.", args.getString("runLabor") == "true")
        val activation = requireNotNull(args.getString("activation"))
        val apiUrl = requireNotNull(args.getString("api"))
        val adminDni = requireNotNull(args.getString("adminDni"))
        val password = requireNotNull(args.getString("adminPassword"))
        val employeeDni = requireNotNull(args.getString("employeeDni"))
        val cardDni = requireNotNull(args.getString("cardDni"))
        val pin = requireNotNull(args.getString("employeePin"))
        val data = HttpLaborRepository(apiUrl)

        if (args.getString("alreadyActivated") != "true") {
            val earlyLogin = runCatching { runBlocking { data.login(employeeDni, pin, null) } }.exceptionOrNull()
            assertTrue(earlyLogin is AttendanceFailure && earlyLogin.status == 401)
            activateInWebView(activation, pin)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            loginWithPin(employeeDni, pin, locked = false)
            waitForDescription("Código QR personal")
            waitForText("Mi perfil")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForDescription("Código QR personal")
            ui.onAllNodesWithText("Mi QR").assertCountEquals(0)
            loginWithPin(employeeDni, pin, locked = true)
            waitForText("Mi perfil")
            ui.onNodeWithText("Mi perfil").performClick()
            waitForDescription("Cerrar sesión")
            ui.waitUntil(timeoutMillis = 20_000) {
                ui.onAllNodes(hasContentDescription("Cerrar sesión") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNode(hasContentDescription("Cerrar sesión") and isEnabled()).performClick()
            waitForText("Inicia sesión")
        }
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            waitForDescription("Acceso del puesto")
            ui.onNodeWithContentDescription("Acceso del puesto").performClick()
            ui.onAllNodes(hasSetTextAction())[0].performTextInput(adminDni)
            ui.onAllNodes(hasSetTextAction())[1].performTextInput(password)
            ui.onNodeWithText("Ingresar al puesto").performClick()
            waitForText("Marcar asistencia")

            val current = runBlocking { data.login(employeeDni, pin, null) }
            val mobile = runBlocking { data.personalQr(requireNotNull(current.qrToken)) }
            val matrix = QrCodec.encode(mobile.content, 410)
            val qrPixels = IntArray(matrix.width * matrix.height) { index ->
                if (matrix[index % matrix.width, index / matrix.width]) Color.BLACK else Color.WHITE
            }
            sendScan(activity, requireNotNull(QrCodec.decodeImage(qrPixels, matrix.width, matrix.height)))
            waitForText("Entrada registrada")
            ui.onNodeWithText("Celular").assertExists()
            args.getString("workerJob")?.let { ui.onNodeWithText(it).assertIsDisplayed() }
            capture("28-marca-celular")
            ui.onNodeWithText("Listo").performClick()

            val administrator = runBlocking { data.login(adminDni, password, null) }
            val generatedPdf = runBlocking { data.cardPdf(administrator, cardDni) }
            val cardCode = decodeCard(generatedPdf)
            sendScan(activity, cardCode)
            waitForText("Verificar carné")
            waitForDescription("Foto de Rosa Prueba Carné")
            capture("29-verificar-carne")
            val today = LocalDate.now(ZoneId.of("America/Lima"))
            val before = runBlocking { data.history(administrator, RangeFilter(today, dni = cardDni)) }
            assertTrue(before.rows.none { it.entry != null })
            ui.onNodeWithText("Confirmar entrada").performClick()
            waitForText("Entrada registrada")
            ui.onNodeWithText("Carné QR").assertExists()
            capture("30-marca-carne")
            val mark = runBlocking { data.history(administrator, RangeFilter(today, dni = cardDni)) }
            assertEquals("CARNE", mark.rows.single().entry?.source)
            val mobileMark = runBlocking { data.history(administrator, RangeFilter(today, dni = employeeDni)) }
            assertEquals("CELULAR", mobileMark.rows.single().entry?.source)
        }
    }

    @Test
    fun confirmsCardReplacementAndRejectsRevokedCodes() {
        assumeTrue("Ejecutar con una ficha y un carné en la base local de prueba.", args.getString("runCardReplacement") == "true")
        val api = HttpLaborRepository(requireNotNull(args.getString("api")))
        val adminDni = requireNotNull(args.getString("adminDni"))
        val password = requireNotNull(args.getString("adminPassword"))
        val dni = requireNotNull(args.getString("cardDni"))
        val workerName = requireNotNull(args.getString("workerName"))
        val workerJob = requireNotNull(args.getString("workerJob"))
        val workerArea = requireNotNull(args.getString("workerArea"))
        val admin = runBlocking { api.login(adminDni, password, null) }

        try {
            val policy = runBlocking { requireNotNull(api.policy(admin)) }
            val location = PunchLocation(policy.latitude, policy.longitude, 5f)
            val originalPdf = runBlocking { api.cardPdf(admin, dni) }
            val originalQr = decodeCard(originalPdf)
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForDescription("Acceso del puesto")
                ui.onNodeWithContentDescription("Acceso del puesto").performClick()
                ui.onAllNodes(hasSetTextAction())[0].performTextInput(adminDni)
                ui.onAllNodes(hasSetTextAction())[1].performTextInput(password)
                ui.onNodeWithText("Ingresar al puesto").performClick()
                waitForText("Marcar asistencia")
                ui.onNodeWithText("Personas").performClick()
                waitForText(workerName)
                ui.onNodeWithText(workerJob).assertIsDisplayed()
                ui.onAllNodesWithText(workerArea).assertCountEquals(0)
                ui.onNodeWithText(workerName).performClick()
                ui.onNode(hasText("Acceso y carné") and hasClickAction()).performScrollTo().performClick()
                waitForText("Carné QR")

                val pdf = ui.onNodeWithContentDescription("Descargar PDF").performScrollTo()
                val revoke = ui.onNodeWithText("Revocar")
                val replace = ui.onNodeWithText("Reemitir")
                val pdfBounds = pdf.assertIsDisplayed().getUnclippedBoundsInRoot()
                val revokeBounds = revoke.assertIsDisplayed().getUnclippedBoundsInRoot()
                val replaceBounds = replace.assertIsDisplayed().getUnclippedBoundsInRoot()
                assertEquals(pdfBounds.top, revokeBounds.top)
                assertEquals(revokeBounds.top, replaceBounds.top)
                assertTrue(pdfBounds.right < revokeBounds.left && revokeBounds.right < replaceBounds.left)

                replace.performClick()
                val confirmTitle = "¿Reemitir el carné?"
                waitForText(confirmTitle)
                ui.onNodeWithText("El QR anterior dejará de funcionar", substring = true).assertIsDisplayed()
                val confirmation = hasAnyAncestor(isDialog() and hasAnyDescendant(hasText(confirmTitle)))
                ui.onNode(hasText("Cancelar") and confirmation).performClick()
                assertArrayEquals(originalPdf, runBlocking { api.cardPdf(admin, dni) })

                val pending = runBlocking {
                    requireNotNull(api.scan(admin, originalQr, UUID.randomUUID(), location).pending)
                }
                replace.performClick()
                ui.onNodeWithText("Reemitir carné").performClick()
                ui.waitUntil(timeoutMillis = 20_000) {
                    ui.onAllNodesWithText(confirmTitle).fetchSemanticsNodes().isEmpty()
                }
                val newQr = decodeCard(runBlocking { api.cardPdf(admin, dni) })
                assertNotEquals(originalQr, newQr)
                assertLaborFailure("QR_INVALIDO") { api.scan(admin, originalQr, UUID.randomUUID(), location) }
                assertLaborFailure("CONFIRMACION_VENCIDA") {
                    api.confirm(admin, pending.token, UUID.randomUUID(), location)
                }

                val replacement = runBlocking {
                    val verified = requireNotNull(api.scan(admin, newQr, UUID.randomUUID(), location).pending)
                    api.confirm(admin, verified.token, UUID.randomUUID(), location)
                }
                assertEquals("CARNE", replacement.source)
                val history = runBlocking { api.history(admin, RangeFilter(replacement.date, dni = dni)) }
                assertEquals(replacement, history.rows.single().entry)

                revoke.performClick()
                waitForText("¿Revocar el carné?")
                ui.onNodeWithText("Revocar carné").performClick()
                waitForText("Por emitir")
                assertLaborFailure("QR_INVALIDO") { api.scan(admin, newQr, UUID.randomUUID(), location) }
                assertLaborFailure("CARNE_NO_ENCONTRADO") { api.cardPdf(admin, dni) }
            }
        } finally {
            runBlocking { api.logout(admin) }
        }
    }

    private fun assertLaborFailure(code: String, action: suspend () -> Unit) {
        val error = runCatching { runBlocking { action() } }.exceptionOrNull()
        assertTrue("El backend debe rechazar la operación con $code. Resultado: $error", error is AttendanceFailure)
        assertEquals(code, (error as AttendanceFailure).code)
    }

    private fun capture(name: String) {
        if (args.getString("captureDesign") != "true") return
        ui.waitForIdle()
        saveLaborScreenshot(instrumentation, name)
    }

    private fun activateInWebView(url: String, pin: String) {
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            lateinit var browser: WebView
            val page = CountDownLatch(1)
            activity.onActivity {
                browser = WebView(it)
                browser.settings.javaScriptEnabled = true
                browser.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) { page.countDown() }
                }
                it.setContentView(browser)
                browser.loadUrl(url)
            }
            assertTrue("La página no abrió en Android.", page.await(15, TimeUnit.SECONDS))
            awaitScript(browser, "Boolean(document.querySelector('form') && !document.querySelector('form').hidden)")
            val quoted = JSONObject.quote(pin)
            script(browser, """
                document.querySelector('#clave').value=$quoted;
                document.querySelector('#confirmar').value=$quoted;
                document.querySelector('form').requestSubmit();
            """.trimIndent())
            awaitScript(browser, "document.body.classList.contains('success')")
        }
    }

    private fun awaitScript(view: WebView, js: String) {
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(18)
        while (System.nanoTime() < limit) {
            if (script(view, js) == "true") return
            Thread.sleep(150)
        }
        fail("La activación no alcanzó el estado esperado en Android.")
    }

    private fun script(view: WebView, js: String): String? {
        val reply = CountDownLatch(1)
        var result: String? = null
        instrumentation.runOnMainSync {
            view.evaluateJavascript(js) { result = it; reply.countDown() }
        }
        return if (reply.await(4, TimeUnit.SECONDS)) result else null
    }

    private fun loginWithPin(dni: String, pin: String, locked: Boolean) {
        if (!locked) {
            waitForText("Inicia sesión")
            ui.onAllNodes(hasSetTextAction())[0].performTextInput(dni)
        }
        pin.forEach { digit -> ui.onNodeWithTag("clave-$digit").performClick() }
    }

    private fun sendScan(activity: ActivityScenario<MainActivity>, decoded: String) {
        activity.onActivity {
            val position = StationLocation(it)
            assertTrue("Concede ubicación en el emulador para la prueba.", position.allowed)
            ViewModelProvider(it)[LaborViewModel::class.java].scan(decoded, position::current)
        }
    }

    private fun decodeCard(pdf: ByteArray): String {
        val file = File.createTempFile("carne-prueba", ".pdf", instrumentation.targetContext.cacheDir)
        try {
            file.writeBytes(pdf)
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width * 4, page.height * 4, Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val pixels = IntArray(bitmap.width * bitmap.height)
                        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                        return requireNotNull(QrCodec.decodeImage(pixels, bitmap.width, bitmap.height))
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun waitForText(label: String) {
        ui.waitUntil(timeoutMillis = 20_000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForDescription(label: String) {
        ui.waitUntil(timeoutMillis = 18_000) { ui.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
    }
}
