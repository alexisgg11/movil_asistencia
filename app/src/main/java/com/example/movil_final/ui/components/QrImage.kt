package com.example.movil_final.ui.components

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.movil_final.data.qr.QrCodec

internal fun qrImage(content: String): ImageBitmap {
    val matrix = QrCodec.encode(content, 504)
    val pixels = IntArray(matrix.width * matrix.height) { position ->
        if (matrix[position % matrix.width, position / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
