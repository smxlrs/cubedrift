package com.kubodrift.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural sound synthesizer for crisp magnetic speedcube turn clicks
 * and camera auto-capture ticks. Zero external audio assets.
 */
class CubeSoundPlayer {

    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 44100
    private val turnClickPcm: ShortArray by lazy { synthesizeTurnClick() }
    private val captureTickPcm: ShortArray by lazy { synthesizeCaptureTick() }

    @Volatile
    private var released = false

    fun playTurnClick() {
        playBuffer(turnClickPcm, volume = 0.55f)
    }

    fun playCaptureTick() {
        playBuffer(captureTickPcm, volume = 0.45f)
    }

    private fun playBuffer(pcm: ShortArray, volume: Float) {
        if (released) return
        try {
            executor.execute {
                if (released) return@execute
                var track: AudioTrack? = null
                try {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val format = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                    val byteCount = pcm.size * 2
                    track = AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(byteCount)
                        .build()
                    track.write(pcm, 0, pcm.size)
                    track.setVolume(volume)
                    track.play()
                    val durationMs = (pcm.size * 1000L / sampleRate) + 35L
                    Thread.sleep(durationMs)
                } catch (_: Throwable) {
                    // Gracefully ignore audio errors on headless/muted devices
                } finally {
                    try {
                        track?.stop()
                    } catch (_: Throwable) {
                    }
                    try {
                        track?.release()
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
            // Executor already shut down
        }
    }

    /** Crisp ~38ms magnetic cube clack: short low-mid plastic knock + subtle high click. */
    private fun synthesizeTurnClick(): ShortArray {
        val count = (sampleRate * 0.038).toInt()
        val out = ShortArray(count)
        val rng = Random(42)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            // Low resonant plastic body thump (210 Hz -> decays fast)
            val body = sin(2.0 * PI * 210.0 * t) * exp(-t * 115.0) * 0.55
            // Crisp magnetic snap transient (1480 Hz -> decays very fast)
            val snap = sin(2.0 * PI * 1480.0 * t) * exp(-t * 280.0) * 0.35
            // Tiny broadband friction burst
            val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 340.0) * 0.25
            val sample = (body + snap + noise).coerceIn(-1.0, 1.0)
            out[i] = (sample * 24000.0).toInt().toShort()
        }
        return out
    }

    /** Clean ~22ms shutter confirmation tick. */
    private fun synthesizeCaptureTick(): ShortArray {
        val count = (sampleRate * 0.022).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val tone = sin(2.0 * PI * 1120.0 * t) * exp(-t * 170.0) * 0.65
            val harmonic = sin(2.0 * PI * 2240.0 * t) * exp(-t * 260.0) * 0.25
            val sample = (tone + harmonic).coerceIn(-1.0, 1.0)
            out[i] = (sample * 22000.0).toInt().toShort()
        }
        return out
    }

    fun release() {
        released = true
        executor.shutdownNow()
    }
}
