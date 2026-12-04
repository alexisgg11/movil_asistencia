package com.example.movil_final.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.movil_final.domain.model.PunchLocation
import com.example.movil_final.domain.repository.AttendanceFailure
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

class StationLocation(private val context: Context) {
    val allowed get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun current(): PunchLocation {
        if (!allowed) throw unavailable("Permite la ubicación del puesto para marcar.")
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val known = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter(::recent).minByOrNull { it.accuracy }
        if (known != null) return known.position()
        if (Build.VERSION.SDK_INT >= 30) {
            for (provider in providers) {
                val value = withTimeoutOrNull(6500) {
                    suspendCancellableCoroutine { continuation ->
                        val cancel = CancellationSignal()
                        continuation.invokeOnCancellation { cancel.cancel() }
                        try {
                            manager.getCurrentLocation(provider, cancel, context.mainExecutor) {
                                if (continuation.isActive) continuation.resume(it)
                            }
                        } catch (_: IllegalArgumentException) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                }
                if (value != null && recent(value)) return value.position()
            }
        }
        throw unavailable("No se obtuvo una ubicación reciente. Activa el GPS y vuelve a escanear.")
    }

    private fun recent(value: Location): Boolean =
        value.hasAccuracy() && SystemClock.elapsedRealtimeNanos() - value.elapsedRealtimeNanos in 0..60_000_000_000

    private fun Location.position() = PunchLocation(latitude, longitude, accuracy)
    private fun unavailable(message: String) = AttendanceFailure(0, "UBICACION_NO_DISPONIBLE", message)
}
