package com.campmesh.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/**
 * Group push-to-talk over Nearby Connections. No internet is needed.
 * While one person holds the button, their voice is sent in 100 ms packets to every
 * phone in range. Packets start with byte 1, so they are not confused with chat messages.
 */
class WalkieTalk(private val mesh: MeshChat) {
    private val rate = 16000
    private val queue = LinkedBlockingQueue<ByteArray>(25)
    private var recorder: AudioRecord? = null
    @Volatile private var talking = false
    @Volatile private var running = true

    init {
        thread(isDaemon = true) { playLoop() }
    }

    @SuppressLint("MissingPermission")
    fun startTalking() {
        if (talking) return
        try {
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2
            )
            recorder = rec
            talking = true
            rec.startRecording()
            thread(isDaemon = true) {
                val buf = ByteArray(3200) // 100 ms of 16 kHz, 16-bit mono audio
                try {
                    while (talking) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n > 0 && talking) mesh.sendAudio(byteArrayOf(1) + buf.copyOf(n))
                        else if (n < 0) break
                    }
                } catch (_: Exception) {
                    // The user may release the talk button while AudioRecord is reading.
                }
            }
        } catch (e: Exception) {
            talking = false
        }
    }

    fun stopTalking() {
        talking = false
        recorder?.let {
            try { it.stop() } catch (e: Exception) { }
            it.release()
        }
        recorder = null
    }

    fun close() {
        stopTalking()
        running = false
        queue.clear()
        queue.offer(ByteArray(0))
    }

    // Packets from other phones. Ignored while this phone is talking, so there is no echo.
    fun playIncoming(packet: ByteArray) {
        if (talking || packet.size <= 1) return
        val pcm = packet.copyOfRange(1, packet.size)
        // Drop the oldest audio frame if playback falls behind; this keeps latency bounded.
        if (!queue.offer(pcm)) {
            queue.poll()
            queue.offer(pcm)
        }
    }

    private fun playLoop() {
        val minOut = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack(
            AudioManager.STREAM_VOICE_CALL, rate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT, minOut * 2, AudioTrack.MODE_STREAM
        )
        track.play()
        try {
            while (running) {
                val pcm = queue.take()
                if (running && pcm.isNotEmpty()) track.write(pcm, 0, pcm.size)
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            try { track.stop() } catch (_: Exception) { }
            track.release()
        }
    }
}
