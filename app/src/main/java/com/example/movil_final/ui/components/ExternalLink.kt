package com.example.movil_final.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*

internal fun openBrowser(context: Context, url: String) {
    val address = Uri.parse(url)
    if (address.scheme == "https" || (com.example.movil_final.BuildConfig.DEBUG && address.scheme == "http")) {
        context.startActivity(Intent(Intent.ACTION_VIEW, address))
    }
}
