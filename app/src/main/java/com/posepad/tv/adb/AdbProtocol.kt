package com.posepad.tv.adb

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Low-level ADB wire protocol packet definitions and codec.
 *
 * Every ADB packet has a 24-byte little-endian header:
 *   command (4), arg0 (4), arg1 (4), dataLength (4), checksum (4), magic (4)
 * followed by `dataLength` bytes of payload.
 */
object AdbProtocol {
    const val A_CNXN: Int = 0x4E584E43 // "CNXN"
    const val A_AUTH: Int = 0x48545541 // "AUTH"
    const val A_OPEN: Int = 0x4E45504F // "OPEN"
    const val A_OKAY: Int = 0x59414B4F // "OKAY"
    const val A_WRTE: Int = 0x45545257 // "WRTE"
    const val A_CLSE: Int = 0x45534C43 // "CLSE"
    const val A_STLS: Int = 0x534C5453 // "STLS" (Android 11+ TLS pairing/connect)

    const val AUTH_TYPE_TOKEN: Int = 1
    const val AUTH_TYPE_SIGNATURE: Int = 2
    const val AUTH_TYPE_RSA_PUBLIC_KEY: Int = 3

    const val PROTOCOL_VERSION: Int = 0x01000001
    const val MAX_DATA_SIZE: Int = 256 * 1024 // 256 KB upper cap for safety
    const val HEADER_SIZE: Int = 24

    private val EMPTY_BYTES = ByteArray(0)

    data class Packet(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Packet) return false
            return command == other.command &&
                arg0 == other.arg0 &&
                arg1 == other.arg1 &&
                payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int {
            var result = command
            result = 31 * result + arg0
            result = 31 * result + arg1
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    fun checksum(data: ByteArray): Int {
        var sum = 0
        for (b in data) {
            sum += b.toInt() and 0xFF
        }
        return sum
    }

    fun encodePacket(
        command: Int,
        arg0: Int,
        arg1: Int,
        payload: ByteArray = EMPTY_BYTES
    ): ByteArray {
        require(payload.size <= MAX_DATA_SIZE) {
            "ADB payload size ${payload.size} exceeds max $MAX_DATA_SIZE"
        }
        val buf = ByteBuffer.allocate(HEADER_SIZE + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(command)
        buf.putInt(arg0)
        buf.putInt(arg1)
        buf.putInt(payload.size)
        buf.putInt(checksum(payload))
        buf.putInt(command xor -1)
        if (payload.isNotEmpty()) {
            buf.put(payload)
        }
        return buf.array()
    }

    @Throws(IOException::class)
    fun writePacket(
        output: OutputStream,
        command: Int,
        arg0: Int,
        arg1: Int,
        payload: ByteArray = EMPTY_BYTES
    ) {
        output.write(encodePacket(command, arg0, arg1, payload))
        output.flush()
    }

    @Throws(IOException::class)
    fun readPacket(input: DataInputStream): Packet {
        val headerBytes = ByteArray(HEADER_SIZE)
        try {
            input.readFully(headerBytes)
        } catch (e: EOFException) {
            throw IOException("TV closed the ADB connection", e)
        }

        val header = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        val command = header.int
        val arg0 = header.int
        val arg1 = header.int
        val dataLength = header.int
        val dataCheck = header.int
        val magic = header.int

        if (magic != (command xor -1)) {
            throw IOException("Invalid ADB packet magic (corrupt or non-ADB endpoint)")
        }
        if (dataLength < 0 || dataLength > MAX_DATA_SIZE) {
            throw IOException("Invalid ADB payload length: $dataLength")
        }

        val payload = if (dataLength == 0) {
            EMPTY_BYTES
        } else {
            ByteArray(dataLength).also { input.readFully(it) }
        }

        // Modern adbd may send 0 for checksum when A_VERSION_SKIP_CHECKSUM is negotiated.
        if (dataCheck != 0 && checksum(payload) != dataCheck) {
            throw IOException("ADB packet checksum mismatch")
        }

        return Packet(command, arg0, arg1, payload)
    }

    fun buildConnectPacket(identity: String = "host::features=shell_v2\u0000"): ByteArray {
        val payload = identity.toByteArray(Charsets.UTF_8)
        return encodePacket(A_CNXN, PROTOCOL_VERSION, MAX_DATA_SIZE, payload)
    }
}
