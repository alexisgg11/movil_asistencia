package com.example.movil_final.data.qr

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrCodecTest {
    @Test
    fun decodesRotatedQrFromPaddedCameraRows() {
        val content = "asistencia-qr:persona:v2:ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopq"
        val matrix = QrCodec.encode(content, 224)
        val offset = 7
        val rowStride = matrix.width + 19
        val frame = ByteBuffer.allocate(offset + matrix.height * rowStride)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                frame.put(offset + y * rowStride + x, if (matrix[y, matrix.width - 1 - x]) 0 else 255.toByte())
            }
        }
        frame.position(offset)

        assertEquals(content, QrCodec.decodePlane(frame, matrix.width, matrix.height, rowStride))
        assertEquals(offset, frame.position())
    }

    @Test
    fun ignoresFrameWithoutQr() {
        val frame = ByteBuffer.wrap(ByteArray(128 * 128) { 110 })
        assertNull(QrCodec.decodePlane(frame, 128, 128, 128))
    }
}
