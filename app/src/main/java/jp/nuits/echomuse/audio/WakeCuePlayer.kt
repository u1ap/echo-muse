package jp.nuits.echomuse.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Lightweight synthesized audio cues for hands-free guided wake-word enrollment.
 * Coordinates playback duration with the host app's echo guard via [onCuePlayback]
 * so chimes never leak into wake-word detection or mic capture.
 */
object WakeCuePlayer {
    private const val SAMPLE_RATE = 24_000

    @Volatile
    var onCuePlayback: (durationMs: Long) -> Unit = {}

    private data class Tone(
        val freqHz: Double,
        val durationMs: Int,
        val startMs: Int,
        val amp: Double,
        val decay: Double = 9.0,
    )

    private val startRecordPcm: ByteArray by lazy {
        synth(190, listOf(
            Tone(659.25, 80, 0, 0.36, 11.0),
            Tone(880.00, 110, 70, 0.42, 10.0),
        ))
    }

    private val capturedOkPcm: ByteArray by lazy {
        synth(140, listOf(
            Tone(1046.50, 125, 0, 0.32, 13.0),
        ))
    }

    private val stepBackPcm: ByteArray by lazy {
        synth(320, listOf(
            Tone(523.25, 110, 0, 0.38, 8.5),
            Tone(659.25, 110, 95, 0.40, 8.5),
            Tone(783.99, 135, 185, 0.44, 8.0),
        ))
    }

    private val tickPcm: ByteArray by lazy {
        synth(75, listOf(
            Tone(587.33, 65, 0, 0.24, 18.0),
        ))
    }

    private val retryPcm: ByteArray by lazy {
        synth(240, listOf(
            Tone(440.00, 100, 0, 0.36, 10.0),
            Tone(349.23, 130, 105, 0.36, 9.0),
        ))
    }

    private val completePcm: ByteArray by lazy {
        synth(380, listOf(
            Tone(523.25, 100, 0, 0.38, 8.5),
            Tone(659.25, 100, 85, 0.40, 8.5),
            Tone(783.99, 100, 170, 0.42, 8.5),
            Tone(1046.50, 140, 240, 0.46, 7.0),
        ))
    }

    /** The recording that follows starts after the echo guard of [onCuePlayback], so no further pause is needed. */
    suspend fun playStartRecord() = playBlocking(startRecordPcm)
    suspend fun playCapturedOk() = playBlocking(capturedOkPcm)
    suspend fun playStepBack() = playBlocking(stepBackPcm)
    suspend fun playTick() = playBlocking(tickPcm)
    suspend fun playRetry() = playBlocking(retryPcm)
    suspend fun playComplete() = playBlocking(completePcm)

    private suspend fun playBlocking(pcm: ByteArray) = withContext(Dispatchers.IO) {
        val durationMs = (pcm.size / 2L) * 1000L / SAMPLE_RATE
        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(pcm.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            onCuePlayback(durationMs + 70L)
            track.play()
            delay(durationMs + 70L)
        } catch (_: Throwable) {
            // Ignore in unit tests or headless environments without Android audio hardware.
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

    private fun synth(totalMs: Int, tones: List<Tone>): ByteArray {
        val totalSamples = (SAMPLE_RATE * totalMs) / 1000
        val mix = DoubleArray(totalSamples)
        val attackSamples = ((SAMPLE_RATE * 6) / 1000).coerceAtLeast(1)
        val releaseSamples = ((SAMPLE_RATE * 14) / 1000).coerceAtLeast(1)
        for (tone in tones) {
            val startIdx = (SAMPLE_RATE * tone.startMs) / 1000
            val lenSamples = (SAMPLE_RATE * tone.durationMs) / 1000
            for (i in 0 until lenSamples) {
                val outIdx = startIdx + i
                if (outIdx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = if (i < attackSamples) 0.5 * (1.0 - cos(PI * i / attackSamples)) else 1.0
                val rem = lenSamples - 1 - i
                val release = if (rem < releaseSamples) 0.5 * (1.0 - cos(PI * rem / releaseSamples)) else 1.0
                val env = attack * release * exp(-tone.decay * t)
                val wave = 0.85 * sin(2.0 * PI * tone.freqHz * t) + 0.15 * sin(4.0 * PI * tone.freqHz * t)
                mix[outIdx] += tone.amp * env * wave
            }
        }
        val bytes = ByteArray(totalSamples * 2)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            bb.putShort((mix[i].coerceIn(-0.95, 0.95) * 32767.0).roundToInt().toShort())
        }
        return bytes
    }
}
