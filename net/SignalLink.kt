package dev.venice.relay.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * Length-prefixed JSON frames over plain TCP on the local network.
 * WebRTC media/data is DTLS-encrypted; only the SDP handshake is in the clear (M4 adds a pairing code).
 */
class SignalLink private constructor(
    private val socket: Socket,
    private val scope: CoroutineScope,
    private val onFrame: (String) -> Unit,
    private val onClosed: (String?) -> Unit
) {
    private val out = DataOutputStream(socket.getOutputStream())
    private val job: Job = scope.launch(Dispatchers.IO) {
        val input = DataInputStream(socket.getInputStream())
        try {
            while (isActive) {
                val len = input.readInt()
                if (len <= 0 || len > 1 shl 20) break
                val buf = ByteArray(len)
                input.readFully(buf)
                onFrame(String(buf, Charsets.UTF_8))
            }
            if (isActive) onClosed(null)
        } catch (t: Throwable) {
            if (isActive) onClosed(t.message ?: "socket closed")
        }
    }

    fun send(frame: String) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = frame.toByteArray(Charsets.UTF_8)
                synchronized(out) {
                    out.writeInt(bytes.size)
                    out.write(bytes)
                    out.flush()
                }
            }.onFailure { onClosed(it.message) }
        }
    }

    fun close() {
        job.cancel()
        runCatching { socket.close() }
    }

    companion object {
        suspend fun accept(
            server: ServerSocket,
            scope: CoroutineScope,
            onFrame: (String) -> Unit,
            onClosed: (String?) -> Unit
        ): SignalLink = withContext(Dispatchers.IO) {
            val socket = server.accept()
            SignalLink(socket, scope, onFrame, onClosed)
        }

        suspend fun connect(
            host: String,
            port: Int,
            scope: CoroutineScope,
            onFrame: (String) -> Unit,
            onClosed: (String?) -> Unit
        ): SignalLink = withContext(Dispatchers.IO) {
            val socket = Socket()
            socket.connect(InetSocketAddress(host, port), 4000)
            socket.tcpNoDelay = true
            SignalLink(socket, scope, onFrame, onClosed)
        }
    }
}
