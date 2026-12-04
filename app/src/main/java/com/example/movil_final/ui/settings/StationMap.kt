package com.example.movil_final.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.example.movil_final.ui.components.DeepBlue

internal data class StationPoint(val latitude: Double, val longitude: Double)

private enum class MapStatus(val label: String) {
    LOADING("Cargando mapa"), READY("Mapa disponible"), OFFLINE("Mapa sin conexión")
}

@Composable
internal fun StationMap(
    point: StationPoint?, radius: Int, modifier: Modifier = Modifier,
    onPoint: ((StationPoint) -> Unit)? = null
) {
    val callback = rememberUpdatedState(onPoint)
    var status by remember { mutableStateOf(MapStatus.LOADING) }
    Box(modifier.background(Color(0xFFEDF3F8)).semantics {
        contentDescription = "Mapa de la sede"
        stateDescription = status.label
    }) {
        AndroidView(
            factory = { context ->
                StationMapView(context, onPoint != null, { chosen -> callback.value?.invoke(chosen) }) { status = it }
            },
            update = { it.updateZone(point, radius) },
            onRelease = { it.disposeMap() },
            modifier = Modifier.matchParentSize()
        )
        when (status) {
            MapStatus.LOADING -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.dp)
            MapStatus.OFFLINE -> Surface(Modifier.align(Alignment.TopCenter).padding(7.dp),
                shape = RoundedCornerShape(6.dp), color = Color.White) {
                Text(status.label, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall, color = DeepBlue)
            }
            MapStatus.READY -> Unit
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
private class StationMapView(
    context: Context, private val interactive: Boolean, onPoint: (StationPoint) -> Unit, onStatus: (MapStatus) -> Unit
) : WebView(context) {
    private val assetHost = "appassets.androidplatform.net"
    private val tileHost = "tile.openstreetmap.org"
    private val assetPage = "https://$assetHost/assets/map/index.html"
    private var ready = false
    private var released = false
    private var point: StationPoint? = null
    private var radius = 100

    init {
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.userAgentString += " AsistenciaQR/1.0"
        setBackgroundColor(android.graphics.Color.rgb(237, 243, 248))
        addJavascriptInterface(object {
            @JavascriptInterface
            fun onPoint(latitude: Double, longitude: Double) {
                if (interactive && latitude in -85.0..85.0 && longitude in -180.0..180.0) {
                    post { if (ready) onPoint(StationPoint(latitude, longitude)) }
                }
            }

            @JavascriptInterface
            fun onTilesComplete(hasTiles: Boolean) {
                post { if (!released) onStatus(if (hasTiles) MapStatus.READY else MapStatus.OFFLINE) }
            }
        }, "ZoneBridge")

        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                return when {
                    url.scheme == "https" && url.host == assetHost -> loader.shouldInterceptRequest(url)
                        ?: WebResourceResponse("text/plain", "UTF-8", null)
                    url.scheme == "https" && url.host == tileHost && !request.isForMainFrame -> null
                    else -> WebResourceResponse("text/plain", "UTF-8", null)
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.toString() == "https://www.openstreetmap.org/copyright") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                }
                return url.toString() != assetPage
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (url != assetPage) return
                ready = true
                evaluateJavascript("window.setInteractive($interactive)", null)
                renderZone()
            }
        }

        if (interactive) setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        loadUrl(assetPage)
    }

    fun updateZone(position: StationPoint?, meters: Int) {
        if (position == point && meters == radius) return
        point = position
        radius = meters
        renderZone()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (ready) post(::renderZone)
    }

    private fun renderZone() {
        if (!ready) return
        val cssHeight = (height / resources.displayMetrics.density).coerceAtLeast(1f)
        evaluateJavascript(
            "window.resizeZone($cssHeight);window.setZone(${point?.latitude},${point?.longitude},$radius);", null
        )
    }

    fun disposeMap() {
        released = true
        ready = false
        stopLoading()
        removeJavascriptInterface("ZoneBridge")
        destroy()
    }
}
