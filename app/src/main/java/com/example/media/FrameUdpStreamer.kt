package com.example.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight chunked UDP JPEG frame transport with frame-drop protection.
 * Used for both Camera video calls (port 45681) and Live Screen Share (port 45682).
 */
class FrameUdpStreamer(private val port: Int) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val frameCounter = AtomicInteger(1)

    @Volatile private var running = false
    private var socket: DatagramSocket? = null
    private var recvJob: Job? = null

    private val decodeOptions = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565 // 2x less RAM for low-end devices!
    }

    var onFrameReceived: ((Bitmap) -> Unit)? = null
    var onBytesTransferred: ((Int) -> Unit)? = null

    fun startReceiving() {
        if (running) return
        running = true
        recvJob = scope.launch {
            val udpSocket = try {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    receiveBufferSize = 256 * 1024
                    bind(InetSocketAddress(port))
                }
            } catch (e: Exception) {
                Log.e(TAG, "UDP port $port bind error: ${e.message}")
                running = false
                return@launch
            }
            socket = udpSocket

            val recvBuf = ByteArray(MAX_CHUNK_BYTES + HEADER_BYTES + 64)
            var currentFrameId = -1
            var expectedChunks = 0
            var receivedChunks = 0
            var chunks: Array<ByteArray?> = emptyArray()

            try {
                while (isActive && running) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    udpSocket.receive(packet)
                    if (packet.length <= HEADER_BYTES) continue

                    val bb = ByteBuffer.wrap(packet.data, 0, HEADER_BYTES)
                    val frameId = bb.int
                    val chunkIdx = bb.short.toInt() and 0xFFFF
                    val totalChunks = bb.short.toInt() and 0xFFFF
                    val payloadLen = bb.int
                    if (totalChunks <= 0 || totalChunks > 256 || chunkIdx >= totalChunks) continue
                    if (payloadLen <= 0 || payloadLen > packet.length - HEADER_BYTES) continue

                    if (frameId != currentFrameId) {
                        // Drop stale incomplete frame immediately to prevent lag
                        currentFrameId = frameId
                        expectedChunks = totalChunks
                        receivedChunks = 0
                        chunks = arrayOfNulls(totalChunks)
                    }

                    if (chunks[chunkIdx] == null) {
                        val part = ByteArray(payloadLen)
                        System.arraycopy(packet.data, HEADER_BYTES, part, 0, payloadLen)
                        chunks[chunkIdx] = part
                        receivedChunks++
                        onBytesTransferred?.invoke(payloadLen)
                    }

                    if (receivedChunks == expectedChunks) {
                        val totalSize = chunks.sumOf { it?.size ?: 0 }
                        val merged = ByteArray(totalSize)
                        var offset = 0
                        for (part in chunks) {
                            if (part != null) {
                                System.arraycopy(part, 0, merged, offset, part.size)
                                offset += part.size
                            }
                        }
                        chunks = emptyArray()
                        receivedChunks = 0
                        val bmp = runCatching {
                            BitmapFactory.decodeByteArray(merged, 0, merged.size, decodeOptions)
                        }.getOrNull()
                        if (bmp != null) {
                            onFrameReceived?.invoke(bmp)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Frame recv stopped on $port: ${e.message}")
            } finally {
                runCatching { udpSocket.close() }
                socket = null
            }
        }
    }

    fun sendJpegFrame(targetIp: String, jpegBytes: ByteArray) {
        if (targetIp.isBlank() || jpegBytes.isEmpty()) return
        scope.launch {
            val dest = runCatching { InetAddress.getByName(targetIp) }.getOrNull() ?: return@launch
            val sendSock = socket ?: runCatching { DatagramSocket() }.getOrNull() ?: return@launch
            val ownsSocket = socket == null
            try {
                val frameId = frameCounter.getAndIncrement()
                val totalChunks = ((jpegBytes.size + MAX_CHUNK_BYTES - 1) / MAX_CHUNK_BYTES).coerceAtMost(256)
                var offset = 0
                for (i in 0 until totalChunks) {
                    val len = (jpegBytes.size - offset).coerceAtMost(MAX_CHUNK_BYTES)
                    if (len <= 0) break
                    val packetBytes = ByteArray(HEADER_BYTES + len)
                    val bb = ByteBuffer.wrap(packetBytes)
                    bb.putInt(frameId)
                    bb.putShort(i.toShort())
                    bb.putShort(totalChunks.toShort())
                    bb.putInt(len)
                    System.arraycopy(jpegBytes, offset, packetBytes, HEADER_BYTES, len)
                    val dp = DatagramPacket(packetBytes, packetBytes.size, dest, port)
                    runCatching { sendSock.send(dp) }
                    offset += len
                }
                onBytesTransferred?.invoke(jpegBytes.size)
            } finally {
                if (ownsSocket) runCatching { sendSock.close() }
            }
        }
    }

    fun stop() {
        running = false
        recvJob?.cancel()
        recvJob = null
        runCatching { socket?.close() }
        socket = null
    }

    companion object {
        private const val TAG = "FrameUdpStreamer"
        private const val HEADER_BYTES = 12
        private const val MAX_CHUNK_BYTES = 1300 // Safe below Wi-Fi MTU 1500
    }
}
