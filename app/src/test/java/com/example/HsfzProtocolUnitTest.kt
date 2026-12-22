package com.example

import com.example.protocol.HsfzCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HsfzProtocolUnitTest {

    @Test
    fun encodeAndDecodeHsfzDiagFrame() {
        val uds = byteArrayOf(0x22, 0xF1.toByte(), 0x90.toByte())
        val frame = HsfzCodec.encodeHsfzDiag(srcAddr = 0xF4, dstAddr = 0x12, udsPayload = uds)
        assertEquals(6 + 2 + uds.size, frame.size)

        val header = HsfzCodec.decodeHsfzHeader(frame.copyOfRange(0, 6))
        assertNotNull(header)
        assertEquals(5, header!!.first)
        assertEquals(HsfzCodec.HSFZ_CTRL_DIAG, header.second)
        assertEquals(0xF4, frame[6].toInt() and 0xFF)
        assertEquals(0x12, frame[7].toInt() and 0xFF)
        assertArrayEquals(uds, frame.copyOfRange(8, frame.size))
    }

    @Test
    fun encodeAndDecodeDoipDiagFrame() {
        val uds = byteArrayOf(0x19, 0x02, 0xFF.toByte())
        val frame = HsfzCodec.encodeDoipDiag(srcAddr = 0x0E80, dstAddr = 0x0012, udsPayload = uds)
        val header = HsfzCodec.decodeDoipHeader(frame.copyOfRange(0, 8))
        assertNotNull(header)
        assertEquals(HsfzCodec.DOIP_TYPE_DIAG_MSG, header!!.first)
        assertEquals(4 + uds.size, header.second)
    }

    @Test
    fun parseBmwDtcResponse() {
        // 0x59 0x02 0xFF [12 04 08 28] [13 0F 20 24]
        val resp = byteArrayOf(
            0x59, 0x02, 0xFF.toByte(),
            0x12, 0x04, 0x08, 0x28,
            0x13, 0x0F, 0x20, 0x24
        )
        val dtcs = HsfzCodec.parseDtcResponse(resp)
        assertEquals(2, dtcs.size)
        assertEquals("120408", dtcs[0].codeHex)
        assertTrue(dtcs[0].isConfirmed)
        assertEquals("130F20", dtcs[1].codeHex)
        assertTrue(dtcs[1].isPending)
    }

    @Test
    fun parseHexInputHandlesSpacesAndPrefixes() {
        val parsed = HsfzCodec.parseHexInput("22 F4 42")
        assertArrayEquals(byteArrayOf(0x22, 0xF4.toByte(), 0x42), parsed)
    }

    @Test
    fun extractVinFromAsciiResponse() {
        val sample = "ZGW_OK WBA8B7G59HK001234 END".toByteArray(Charsets.US_ASCII)
        assertEquals("WBA8B7G59HK001234", HsfzCodec.extractVinFromBytes(sample))
    }
}
