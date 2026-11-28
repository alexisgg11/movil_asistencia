package com.example.movil_final.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.movil_final.data.QrCodec
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScanner(enabled: Boolean, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun cameraGranted() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(cameraGranted()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (!granted && !requested) {
            requested = true
            request.launch(Manifest.permission.CAMERA)
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = cameraGranted()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (granted) {
            CameraPreview(enabled, onCode)
        } else {
            ContentCard {
                Text("Activa el permiso de cámara para leer el QR.", color = MutedBlue)
                PrimaryAction("Permitir cámara", { request.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
                TextButton({ context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri())) }) { Text("Abrir ajustes") }
            }
        }
    }
}

@Composable
private fun CameraPreview(enabled: Boolean, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val submit by rememberUpdatedState(onCode)
    val canSubmit by rememberUpdatedState(enabled)
    val analyzeFrames = remember { AtomicBoolean(enabled) }
    SideEffect { analyzeFrames.set(enabled) }
    var failed by remember { mutableStateOf(false) }
    val view = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    DisposableEffect(owner, view) {
        var disposed = false
        var bound: ProcessCameraProvider? = null
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var lastFrameAt = 0L
        var lastCode: String? = null
        var lastCodeAt = 0L
        analysis.setAnalyzer(executor) { frame ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (analyzeFrames.get() && now - lastFrameAt >= 95) {
                    lastFrameAt = now
                    val y = frame.planes[0]
                    val code = QrCodec.decodePlane(y.buffer, frame.width, frame.height, y.rowStride)
                    if (code == null) {
                        if (now - lastCodeAt >= 400) lastCode = null
                    } else {
                        lastCodeAt = now
                        if (code != lastCode) {
                            lastCode = code
                            main.execute { if (!disposed && canSubmit) submit(code) }
                        }
                    }
                }
            } finally {
                frame.close()
            }
        }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed) {
                try {
                    val provider = future.get()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    bound = provider
                } catch (_: Exception) {
                    failed = true
                }
            }
        }, main)
        onDispose {
            disposed = true
            analysis.clearAnalyzer()
            bound?.unbind(preview, analysis)
            executor.shutdown()
        }
    }

    if (failed) {
        EmptyCard("No se pudo abrir la cámara trasera. Vuelve a entrar a Asistencia para reintentar.")
    } else {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp)).background(DeepBlue)
            .semantics { contentDescription = "Cámara de asistencia" }) {
            AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            FinderFrame(Modifier.fillMaxSize())
        }
        Text("Coloca el QR personal dentro del recuadro.", color = MutedBlue, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FinderFrame(modifier: Modifier) {
    Canvas(modifier) {
        val margin = size.width * 0.17f
        val length = size.width * 0.09f
        val right = size.width - margin
        val bottom = size.height - margin
        val width = 3.dp.toPx()
        val outlineWidth = width + 2.dp.toPx()
        val outlineColor = Color.Black.copy(alpha = 0.65f)
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            val start = Offset(x, y)
            val horizontal = Offset(x + dx, y)
            val vertical = Offset(x, y + dy)
            drawLine(outlineColor, start, horizontal, outlineWidth, StrokeCap.Round)
            drawLine(outlineColor, start, vertical, outlineWidth, StrokeCap.Round)
            drawLine(Color.White, start, horizontal, width, StrokeCap.Round)
            drawLine(Color.White, start, vertical, width, StrokeCap.Round)
        }
        corner(margin, margin, length, length)
        corner(right, margin, -length, length)
        corner(margin, bottom, length, -length)
        corner(right, bottom, -length, -length)
    }
}
