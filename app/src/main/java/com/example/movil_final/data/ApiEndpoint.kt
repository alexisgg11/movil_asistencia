package com.example.movil_final.data

import android.os.Build
import com.example.movil_final.BuildConfig

fun apiEndpoint(): String? {
    val configured = BuildConfig.API_BASE_URL
    if (!BuildConfig.DEBUG) return configured.takeIf { it.startsWith("https://") }
    if (configured.isNotEmpty()) return configured
    val emulator = Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") ||
        Build.FINGERPRINT.startsWith("generic") || Build.MODEL.contains("Emulator")
    return if (emulator) "http://10.0.2.2:8084" else "http://127.0.0.1:8084"
}
