package com.posepad.tv.adb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream

class AdbProtocolTest {

    @Test
    fun encodeAndDecodeRoundTrip() {
        val payload = "input keyevent 19\n".toByteArray(Charsets.UTF_8)
        val encoded = AdbProtocol.encodePacket(
            command = AdbProtocol.A_WRTE,
            arg0 = 1,
            arg1 = 42,
            payload = payload
        )

        val decoded = AdbProtocol.readPacket(DataInputStream(ByteArrayInputStream(encoded)))
        assertEquals(AdbProtocol.A_WRTE, decoded.command)
        assertEquals(1, decoded.arg0)
        assertEquals(42, decoded.arg1)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun connectPacketStartsWithCnxnMagic() {
        val raw = AdbProtocol.buildConnectPacket()
        val decoded = AdbProtocol.readPacket(DataInputStream(ByteArrayInputStream(raw)))
        assertEquals(AdbProtocol.A_CNXN, decoded.command)
        assertEquals(AdbProtocol.PROTOCOL_VERSION, decoded.arg0)
    }

    @Test
    fun checksumComputesUnsignedByteSum() {
        val bytes = byteArrayOf(0xFF.toByte(), 0x01, 0x02)
        assertEquals(255 + 1 + 2, AdbProtocol.checksum(bytes))
    }

    @Test(expected = java.io.IOException::class)
    fun rejectsCorruptedMagic() {
        val encoded = AdbProtocol.encodePacket(AdbProtocol.A_OKAY, 1, 2)
        encoded[20] = (encoded[20].toInt() xor 0x01).toByte()
        AdbProtocol.readPacket(DataInputStream(ByteArrayInputStream(encoded)))
    }
}
