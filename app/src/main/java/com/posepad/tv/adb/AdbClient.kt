package com.posepad.tv.adb

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * High-performance, persistent ADB-over-Wi-Fi client.
 *
 * Instead of opening a new TCP socket or spawning a fresh shell process per game input,
 * this client keeps a single `TCP_NODELAY` socket and ONE persistent interactive `shell:`
 * stream open. Every movement sends `"input keyevent <CODE>\n"` directly into that stream
 * for minimal latency.
 */
class AdbClient(private val keyManager: AdbKeyManager) {

    sealed interface ConnectionState {
        data object Disconnected : ConnectionState
        data class Connecting(val host: String, val port: Int) : ConnectionState
        data class AwaitingTvApproval(val host: String, val fingerprint: String) : ConnectionState
        data class Connected(val host: String, val port: Int, val deviceBanner: String) : ConnectionState
        data class Error(val message: String, val isTlsRequired: Boolean = false) : ConnectionState
    }

    enum class CommandMode(val label: String, val prefix: String) {
        INPUT_KEYEVENT("input keyevent (fastest)", "input keyevent"),
        CMD_INPUT_KEYEVENT("cmd input keyevent (fallback)", "cmd input keyevent")
    }

    private data class QueuedCommand(
        val commandLine: String,
        val enqueuedAtNanos: Long,
        val isPing: Boolean = false,
        val pingMarker: String? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _lastLatencyMs = MutableStateFlow<Long?>(null)
    val lastLatencyMs: StateFlow<Long?> = _lastLatencyMs.asStateFlow()

    private val _commandsSent = MutableStateFlow(0L)
    val commandsSent: StateFlow<Long> = _commandsSent.asStateFlow()

    private val _lastDispatchedLabel = MutableStateFlow<String?>(null)
    val lastDispatchedLabel: StateFlow<String?> = _lastDispatchedLabel.asStateFlow()

    private val writeLock = Any()
    private val readyForWrite = AtomicBoolean(false)
    private val pingStartNanos = AtomicLong(0L)
    private val activePingMarker = AtomicInteger(0)
    private val localStreamId = 1

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var remoteStreamId: Int = 0

    @Volatile
    private var commandMode: CommandMode = CommandMode.INPUT_KEYEVENT

    private var connectionJob: Job? = null
    private var readerJob: Job? = null
    private var writerJob: Job? = null

    // Drop oldest stale game commands if Wi-Fi stalls momentarily so moves stay responsive.
    private val commandChannel = Channel<QueuedCommand>(
        capacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    fun setCommandMode(mode: CommandMode) {
        commandMode = mode
    }

    fun connect(host: String, port: Int, enforceLanOnly: Boolean = true) {
        val validation = LocalNetworkValidator.validateTarget(host, port, enforceLanOnly)
        if (!validation.isValid) {
            _state.value = ConnectionState.Error(validation.errorMessage ?: "Invalid target")
            return
        }

        disconnectInternal(resetState = false)

        val cleanHost = host.trim()
        connectionJob = scope.launch {
            _state.value = ConnectionState.Connecting(cleanHost, port)
            var sock: Socket? = null
            try {
                sock = Socket().apply {
                    tcpNoDelay = true
                    trafficClass = 0x10 // IPTOS_LOWDELAY hint for local Wi-Fi routers
                    keepAlive = true
                    connect(InetSocketAddress(cleanHost, port), CONNECT_TIMEOUT_MS)
                    soTimeout = HANDSHAKE_TIMEOUT_MS
                }
                socket = sock
                val input = DataInputStream(sock.getInputStream())
                val output = sock.getOutputStream()
                outputStream = output

                // 1. Send CNXN
                writeSynchronized(output, AdbProtocol.buildConnectPacket())

                // 2. Complete AUTH handshake if required
                var sentPublicKey = false
                var sentSignature = false
                var banner = "Android TV"
                val fingerprint = keyManager.getPublicKeyFingerprint()

                while (isActive) {
                    val packet = AdbProtocol.readPacket(input)
                    when (packet.command) {
                        AdbProtocol.A_STLS -> {
                            throw TlsRequiredException(
                                "This port requires Android 11+ Wireless Debugging (TLS). " +
                                    "See the Setup Guide tab to enable TCP port 5555."
                            )
                        }

                        AdbProtocol.A_AUTH -> {
                            when (packet.arg0) {
                                AdbProtocol.AUTH_TYPE_TOKEN -> {
                                    if (!sentSignature) {
                                        sentSignature = true
                                        val sig = keyManager.signToken(packet.payload)
                                        writeSynchronized(
                                            output,
                                            AdbProtocol.encodePacket(
                                                AdbProtocol.A_AUTH,
                                                AdbProtocol.AUTH_TYPE_SIGNATURE,
                                                0,
                                                sig
                                            )
                                        )
                                    } else if (!sentPublicKey) {
                                        sentPublicKey = true
                                        _state.value = ConnectionState.AwaitingTvApproval(
                                            host = cleanHost,
                                            fingerprint = fingerprint
                                        )
                                        // Allow user up to 45s to tap "Allow" on the TV screen
                                        sock.soTimeout = APPROVAL_TIMEOUT_MS
                                        val pubPayload = keyManager.getAdbPublicKeyPayload()
                                        writeSynchronized(
                                            output,
                                            AdbProtocol.encodePacket(
                                                AdbProtocol.A_AUTH,
                                                AdbProtocol.AUTH_TYPE_RSA_PUBLIC_KEY,
                                                0,
                                                pubPayload
                                            )
                                        )
                                    } else {
                                        throw IOException("TV rejected authentication key. Try rotating the key.")
                                    }
                                }
                            }
                        }

                        AdbProtocol.A_CNXN -> {
                            banner = parseDeviceBanner(packet.payload)
                            break
                        }

                        else -> {
                            throw IOException("Unexpected ADB handshake packet: ${packet.command}")
                        }
                    }
                }

                // 3. Handshake complete — open ONE persistent interactive shell stream
                sock.soTimeout = 0 // Block cleanly on reader thread until socket closes
                writeSynchronized(
                    output,
                    AdbProtocol.encodePacket(
                        AdbProtocol.A_OPEN,
                        localStreamId,
                        0,
                        "shell:\u0000".toByteArray(Charsets.UTF_8)
                    )
                )

                val openReply = AdbProtocol.readPacket(input)
                if (openReply.command != AdbProtocol.A_OKAY) {
                    throw IOException("Failed to open persistent shell stream on TV")
                }
                remoteStreamId = openReply.arg0
                readyForWrite.set(true)

                _state.value = ConnectionState.Connected(cleanHost, port, banner)

                // 4. Launch dedicated reader & writer coroutines
                startReaderLoop(input, output)
                startWriterLoop(output)
            } catch (e: TlsRequiredException) {
                disconnectInternal(resetState = false)
                _state.value = ConnectionState.Error(e.message ?: "TLS required", isTlsRequired = true)
            } catch (e: Exception) {
                if (isActive) {
                    disconnectInternal(resetState = false)
                    _state.value = ConnectionState.Error(
                        e.message ?: "Unable to connect to $cleanHost:$port"
                    )
                }
            }
        }
    }

    fun disconnect() {
        disconnectInternal(resetState = true)
    }

    /**
     * Queues a sanitized keyevent command for immediate dispatch on the open shell stream.
     * Safe to call directly from the CameraX analyzer thread (non-blocking).
     */
    fun sendKeyEvent(keyCode: Int, label: String? = null, doubleTap: Boolean = false): Boolean {
        if (_state.value !is ConnectionState.Connected) return false
        val safeCode = LocalNetworkValidator.sanitizeKeyCode(keyCode) ?: return false

        val prefix = commandMode.prefix
        val cmd = if (doubleTap) {
            "$prefix $safeCode && $prefix $safeCode\n"
        } else {
            "$prefix $safeCode\n"
        }

        val queued = QueuedCommand(cmd, SystemClock.elapsedRealtimeNanos())
        val offered = commandChannel.trySend(queued).isSuccess
        if (offered) {
            _lastDispatchedLabel.value = label ?: "KEY $safeCode"
        }
        return offered
    }

    /**
     * Sends a lightweight echo marker through the persistent shell to measure true
     * round-trip TV execution latency in milliseconds.
     */
    fun pingLatency() {
        if (_state.value !is ConnectionState.Connected) return
        val id = activePingMarker.incrementAndGet()
        val marker = "__PP_$id"
        pingStartNanos.set(SystemClock.elapsedRealtimeNanos())
        commandChannel.trySend(
            QueuedCommand(
                commandLine = "echo $marker\n",
                enqueuedAtNanos = SystemClock.elapsedRealtimeNanos(),
                isPing = true,
                pingMarker = marker
            )
        )
    }

    private fun startReaderLoop(input: DataInputStream, output: OutputStream) {
        readerJob = scope.launch {
            try {
                while (isActive) {
                    val packet = AdbProtocol.readPacket(input)
                    when (packet.command) {
                        AdbProtocol.A_OKAY -> {
                            if (packet.arg1 == localStreamId) {
                                readyForWrite.set(true)
                            }
                        }

                        AdbProtocol.A_WRTE -> {
                            // Immediately ACK incoming stdout/stderr so adbd never stalls
                            writeSynchronized(
                                output,
                                AdbProtocol.encodePacket(
                                    AdbProtocol.A_OKAY,
                                    localStreamId,
                                    remoteStreamId
                                )
                            )
                            val markerId = activePingMarker.get()
                            if (markerId > 0 && packet.payload.isNotEmpty()) {
                                val text = String(packet.payload, Charsets.UTF_8)
                                if (text.contains("__PP_$markerId")) {
                                    val elapsedMs =
                                        (SystemClock.elapsedRealtimeNanos() - pingStartNanos.get()) / 1_000_000L
                                    if (elapsedMs in 0..10_000L) {
                                        _lastLatencyMs.value = elapsedMs
                                    }
                                    activePingMarker.set(0)
                                }
                            }
                        }

                        AdbProtocol.A_CLSE -> {
                            throw IOException("TV closed the ADB shell stream")
                        }
                    }
                }
            } catch (e: Exception) {
                if (isActive && _state.value is ConnectionState.Connected) {
                    disconnectInternal(resetState = false)
                    _state.value = ConnectionState.Error("Connection lost: ${e.message ?: "closed"}")
                }
            }
        }
    }

    private fun startWriterLoop(output: OutputStream) {
        writerJob = scope.launch {
            for (item in commandChannel) {
                if (!isActive || _state.value !is ConnectionState.Connected) continue

                // Wait briefly for ADB stream flow-control OKAY before sending next WRTE
                val waitStart = SystemClock.elapsedRealtime()
                while (!readyForWrite.get() && (SystemClock.elapsedRealtime() - waitStart) < FLOW_WAIT_TIMEOUT_MS) {
                    delay(2)
                }

                // Drop heavily delayed non-ping motion events (>350ms stale)
                val ageMs = (SystemClock.elapsedRealtimeNanos() - item.enqueuedAtNanos) / 1_000_000L
                if (!item.isPing && ageMs > STALE_COMMAND_MS) continue

                try {
                    readyForWrite.set(false)
                    val payload = item.commandLine.toByteArray(Charsets.UTF_8)
                    writeSynchronized(
                        output,
                        AdbProtocol.encodePacket(
                            AdbProtocol.A_WRTE,
                            localStreamId,
                            remoteStreamId,
                            payload
                        )
                    )
                    if (!item.isPing) {
                        val dispatchMs = (SystemClock.elapsedRealtimeNanos() - item.enqueuedAtNanos) / 1_000_000L
                        _lastLatencyMs.value = dispatchMs.coerceAtLeast(1L)
                        _commandsSent.value = _commandsSent.value + 1
                    }
                } catch (e: Exception) {
                    if (isActive) {
                        disconnectInternal(resetState = false)
                        _state.value = ConnectionState.Error("Send failed: ${e.message ?: "disconnected"}")
                    }
                    break
                }
            }
        }
    }

    private fun writeSynchronized(output: OutputStream, bytes: ByteArray) {
        synchronized(writeLock) {
            output.write(bytes)
            output.flush()
        }
    }

    private fun disconnectInternal(resetState: Boolean) {
        connectionJob?.cancel()
        readerJob?.cancel()
        writerJob?.cancel()
        connectionJob = null
        readerJob = null
        writerJob = null
        readyForWrite.set(false)

        val currentOut = outputStream
        val currentRemote = remoteStreamId
        outputStream = null
        remoteStreamId = 0

        if (currentOut != null && currentRemote != 0) {
            scope.launch {
                runCatching {
                    writeSynchronized(
                        currentOut,
                        AdbProtocol.encodePacket(AdbProtocol.A_CLSE, localStreamId, currentRemote)
                    )
                }
            }
        }

        runCatching { socket?.close() }
        socket = null

        // Drain stale queued commands
        while (commandChannel.tryReceive().isSuccess) {
            // discard
        }

        if (resetState) {
            _state.value = ConnectionState.Disconnected
            _lastLatencyMs.value = null
        }
    }

    private fun parseDeviceBanner(payload: ByteArray): String {
        val raw = String(payload, Charsets.UTF_8).trimEnd('\u0000')
        val modelMatch = Regex("ro\\.product\\.model=([^;]+)").find(raw)
        return modelMatch?.groupValues?.getOrNull(1)?.trim()
            ?: raw.substringAfter("::", "Android TV").substringBefore(";").ifBlank { "Android TV" }
    }

    suspend fun testQuickKey(keyCode: Int, label: String): Boolean = withContext(Dispatchers.IO) {
        sendKeyEvent(keyCode, label)
    }

    private class TlsRequiredException(message: String) : IOException(message)

    companion object {
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val HANDSHAKE_TIMEOUT_MS = 5_000
        private const val APPROVAL_TIMEOUT_MS = 45_000
        private const val FLOW_WAIT_TIMEOUT_MS = 180L
        private const val STALE_COMMAND_MS = 350L
    }
}
