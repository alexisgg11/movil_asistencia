package com.example.movil_final.data.remote

import com.example.movil_final.BuildConfig

fun apiEndpoint(): String? = BuildConfig.API_BASE_URL.takeIf { url ->
    BuildConfig.DEBUG || url.startsWith("https://")
}
