package com.cueglasses.app.relay

import org.junit.Assert.assertEquals
import org.junit.Test

class RelayClientImageTest {
    @Test
    fun detectsJpegAndHeicSnapshots() {
        assertEquals(
            "image/jpeg",
            RelayClient.detectImageContentType(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x00)),
        )
        val heic = ByteArray(12)
        heic[4] = 'f'.code.toByte()
        heic[5] = 't'.code.toByte()
        heic[6] = 'y'.code.toByte()
        heic[7] = 'p'.code.toByte()
        assertEquals("image/heic", RelayClient.detectImageContentType(heic))
    }
}
