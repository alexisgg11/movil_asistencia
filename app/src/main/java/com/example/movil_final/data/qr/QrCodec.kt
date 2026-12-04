package com.example.movil_final.data.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import java.nio.ByteBuffer

object QrCodec {
    fun encode(value: String, size: Int): BitMatrix =
        QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, size, size)

    fun decodePlane(plane: ByteBuffer, width: Int, height: Int, rowStride: Int): String? {
        val pixels = plane.duplicate()
        val start = pixels.position()
        val luminance = ByteArray(width * height)
        for (row in 0 until height) {
            pixels.position(start + row * rowStride)
            pixels.get(luminance, row * width, width)
        }
        val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
        return decode(source)
    }

    fun decodeImage(pixels: IntArray, width: Int, height: Int): String? =
        decode(RGBLuminanceSource(width, height, pixels))

    private fun decode(source: LuminanceSource): String? =
        try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: ReaderException) {
            null
        }
}
