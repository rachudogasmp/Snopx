package com.example.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import com.example.data.PerformanceProfile
import com.example.data.SnopxPorts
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
import kotlin.math.sqrt

class VoiceAudioEngine(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var running = false
    @Volatile private var muted = false
    @Volatile private var targetIp: String = ""
    @Volatile private var profile: PerformanceProfile = PerformanceProfile.BALANCED

    private var socket: DatagramSocket? = null
    private var sendJob: Job? = null
    private var recvJob: Job? = null

    var onMicLevel: ((Float) -> Unit)? = null
    var onBytesTransferred: ((Int) -> Unit)? = null

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) onMicLevel?.invoke(0f)
    }

    fun setSpeakerphone(enabled: Boolean) {
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = enabled
        }
    }

    @SuppressLint("MissingPermission")
    fun start(peerIp: String, performanceProfile: PerformanceProfile, speakerOn: Boolean) {
        if (running) stop()
        targetIp = peerIp
        profile = performanceProfile
        running = true
        setSpeakerphone(speakerOn)

        val sampleRate = performanceProfile.audioSampleRate
        val channelIn = AudioFormat.CHANNEL_IN_MONO
        val channelOut = AudioFormat.CHANNEL_OUT_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT

        val minRecBuf = AudioRecord.getMinBufferSize(sampleRate, channelIn, encoding).coerceAtLeast(1024)
        val minPlayBuf = AudioTrack.getMinBufferSize(sampleRate, channelOut, encoding).coerceAtLeast(1024)

        val udpSocket = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(SnopxPorts.UDP_AUDIO))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Audio UDP bind failed: ${e.message}")
            running = false
            return
        }
        socket = udpSocket

        sendJob = scope.launch {
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    channelIn,
                    encoding,
                    minRecBuf * 2
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "AudioRecord unavailable; receive-only mode")
                recorder?.release()
                return@launch
            }

            val dest = runCatching { InetAddress.getByName(targetIp) }.getOrNull() ?: run {
                recorder.release()
                return@launch
            }

            val frameSize = if (performanceProfile == PerformanceProfile.ULTRA_LITE) 320 else 640
            val pcmBuf = ByteArray(frameSize)
            try {
                recorder.startRecording()
                while (isActive && running) {
                    val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                    if (read > 0) {
                        if (!muted) {
                            val level = computeRmsLevel(pcmBuf, read)
                            onMicLevel?.invoke(level)
                            val packet = DatagramPacket(pcmBuf, read, dest, SnopxPorts.UDP_AUDIO)
                            runCatching { udpSocket.send(packet) }
                            onBytesTransferred?.invoke(read)
                        } else {
                            onMicLevel?.invoke(0f)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Audio send ended: ${e.message}")
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }

        recvJob = scope.launch {
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(encoding)
                            .setChannelMask(channelOut)
                            .build()
                    )
                    .setBufferSizeInBytes(minPlayBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val recvBuf = ByteArray(2048)
            try {
                track.play()
                while (isActive && running) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    udpSocket.receive(packet)
                    if (packet.length > 0) {
                        track.write(packet.data, 0, packet.length)
                        onBytesTransferred?.invoke(packet.length)
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Audio recv ended: ${e.message}")
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun stop() {
        running = false
        sendJob?.cancel()
        recvJob?.cancel()
        sendJob = null
        recvJob = null
        runCatching { socket?.close() }
        socket = null
        onMicLevel?.invoke(0f)
        runCatching {
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun computeRmsLevel(buf: ByteArray, length: Int): Float {
        var sum = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val low = buf[i].toInt() and 0xFF
            val high = buf[i + 1].toInt()
            val sample = (high shl 8) or low
            val norm = sample / 32768.0
            sum += norm * norm
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sum / samples).toFloat()
        return (rms * 4.5f).coerceIn(0f, 1f)
    }

    companion object {
        private const val TAG = "VoiceAudioEngine"
    }
}
