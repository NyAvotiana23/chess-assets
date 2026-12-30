package io.github.nyavotiana23.chessassets.feature.sync

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class QrTest {
    @Test
    fun aGeneratedCodeIsReadFromAPaddedFrameEvenSideways() {
        val text = "chessassets://join?v=1&e=Open+1a2b&t=00112233445566778899aabbccddeeff&k=8d9e"
        val matrix = encodeQr(text)
        val scale = 6
        val size = matrix.width * scale
        val stride = size + 16
        for (sideways in listOf(false, true)) {
            // Bytes past the width are row padding and stay black.
            val luma = ByteArray(stride * size) {
                val x = it % stride
                val y = it / stride
                val black = x >= size || if (sideways) matrix[y / scale, x / scale] else matrix[x / scale, y / scale]
                if (black) 0 else -1
            }
            assertEquals(text, decodeQr(luma, stride, size, size))
        }
        assertNull(decodeQr(ByteArray(stride * size) { -1 }, stride, size, size))
    }
}
