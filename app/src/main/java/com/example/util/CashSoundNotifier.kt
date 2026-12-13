package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CashSoundPreset(val key: String) {
    NADA_UANG("nada_uang"),
    MESIN_KASIR("mesin_kasir"),
    BUNYI_UANG("bunyi_uang");

    companion object {
        fun fromKey(rawKey: String?): CashSoundPreset {
            return entries.firstOrNull { it.key == rawKey } ?: MESIN_KASIR
        }
    }
}

/**
 * Generates and plays crisp real-time money / cash register chime presets
 * without requiring external audio assets or runtime permissions.
 */
object CashSoundNotifier {

    const val SAMPLE_RATE_HZ = 22050
    private const val MIN_CHIME_INTERVAL_MS = 450L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lastPlayedAtMs: Long = 0L

    private val cachedSamples = ConcurrentHashMap<CashSoundPreset, ShortArray>()

    fun playCashRegisterSound(
        context: Context? = null,
        presetKey: String = CashSoundPreset.MESIN_KASIR.key,
        bypassCooldown: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && (now - lastPlayedAtMs) < MIN_CHIME_INTERVAL_MS) {
            return
        }
        lastPlayedAtMs = now
        val preset = CashSoundPreset.fromKey(presetKey)

        scope.launch {
            val samples = cachedSamples.getOrPut(preset) {
                generateChaChingPcmSamples(SAMPLE_RATE_HZ, preset)
            }
            val played = playPcmTrack(samples, SAMPLE_RATE_HZ)
            if (!played) {
                playFallbackTone()
            }
        }
    }

    /**
     * Pure-Kotlin PCM synthesis supporting 3 distinct notification presets:
     * - NADA_UANG: crisp multi-coin metallic clink
     * - MESIN_KASIR: classic "cha-ching!" dual cash register bell
     * - BUNYI_UANG: bright ascending incoming-money harmonic chime
     */
    fun generateChaChingPcmSamples(
        sampleRate: Int = SAMPLE_RATE_HZ,
        preset: CashSoundPreset = CashSoundPreset.MESIN_KASIR
    ): ShortArray {
        return when (preset) {
            CashSoundPreset.NADA_UANG -> synthesizeCoinClink(sampleRate)
            CashSoundPreset.MESIN_KASIR -> synthesizeCashRegister(sampleRate)
            CashSoundPreset.BUNYI_UANG -> synthesizeIncomingMoneyChime(sampleRate)
        }
    }

    private fun synthesizeCashRegister(sampleRate: Int): ShortArray {
        val totalSeconds = 0.56
        val totalSamples = (sampleRate * totalSeconds).roundToInt().coerceAtLeast(1)
        val out = ShortArray(totalSamples)

        val note1Start = 0.0
        val note1Dur = 0.14
        val note2Start = 0.115
        val note2Dur = 0.445

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0

            val t1 = t - note1Start
            if (t1 >= 0.0 && t1 < note1Dur) {
                val attack1 = min(1.0, t1 / 0.004)
                val env1 = attack1 * exp(-t1 * 26.0)
                val wave1 = 0.62 * sin(2.0 * PI * 1567.98 * t1) +
                    0.26 * sin(2.0 * PI * 1975.53 * t1) +
                    0.12 * sin(2.0 * PI * 3135.96 * t1)
                mix += 0.52 * env1 * wave1
            }

            val t2 = t - note2Start
            if (t2 >= 0.0 && t2 < note2Dur) {
                val attack2 = min(1.0, t2 / 0.005)
                val env2 = attack2 * exp(-t2 * 8.8)
                val highSparkleEnv = attack2 * exp(-t2 * 18.0)
                val bellBase = 0.56 * sin(2.0 * PI * 2093.00 * t2) +
                    0.30 * sin(2.0 * PI * 2637.02 * t2)
                val bellHarmonics = 0.22 * sin(2.0 * PI * 3135.96 * t2) +
                    0.10 * sin(2.0 * PI * 4186.01 * t2)
                mix += 0.72 * (env2 * bellBase + highSparkleEnv * bellHarmonics)
            }

            val clamped = mix.coerceIn(-0.92, 0.92)
            out[i] = (clamped * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun synthesizeCoinClink(sampleRate: Int): ShortArray {
        val totalSeconds = 0.54
        val totalSamples = (sampleRate * totalSeconds).roundToInt().coerceAtLeast(1)
        val out = ShortArray(totalSamples)

        // Rapid shimmering gold coin strikes ("ting-ting-ting!")
        val strikes = listOf(
            0.000 to 2489.02, // D#7
            0.070 to 2959.96, // F#7
            0.145 to 3520.00  // A7
        )

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0

            strikes.forEachIndexed { idx, (start, freq) ->
                val dt = t - start
                if (dt >= 0.0) {
                    val decay = if (idx == strikes.lastIndex) 9.5 else 24.0
                    val amp = if (idx == strikes.lastIndex) 0.76 else 0.52
                    val attack = min(1.0, dt / 0.0025)
                    val env = attack * exp(-dt * decay)
                    val overtoneEnv = attack * exp(-dt * (decay * 1.8))
                    val coinWave = 0.64 * sin(2.0 * PI * freq * dt) +
                        0.24 * sin(2.0 * PI * (freq * 1.498) * dt)
                    val sparkle = 0.16 * sin(2.0 * PI * (freq * 2.02) * dt)
                    mix += amp * (env * coinWave + overtoneEnv * sparkle)
                }
            }

            val clamped = mix.coerceIn(-0.92, 0.92)
            out[i] = (clamped * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun synthesizeIncomingMoneyChime(sampleRate: Int): ShortArray {
        val totalSeconds = 0.62
        val totalSamples = (sampleRate * totalSeconds).roundToInt().coerceAtLeast(1)
        val out = ShortArray(totalSamples)

        // Lively 4-note ascending incoming money alert melody: G5 -> B5 -> D6 -> G6
        val notes = listOf(
            0.000 to 783.99,
            0.085 to 987.77,
            0.170 to 1174.66,
            0.255 to 1567.98
        )

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0

            notes.forEachIndexed { idx, (start, freq) ->
                val dt = t - start
                if (dt >= 0.0) {
                    val isFinal = idx == notes.lastIndex
                    val decay = if (isFinal) 7.5 else 15.5
                    val amp = if (isFinal) 0.75 else 0.45
                    val attack = min(1.0, dt / 0.006)
                    val env = attack * exp(-dt * decay)
                    val harmonic = 0.68 * sin(2.0 * PI * freq * dt) +
                        0.24 * sin(2.0 * PI * (freq * 2.0) * dt) +
                        0.08 * sin(2.0 * PI * (freq * 3.0) * dt)
                    mix += amp * env * harmonic
                }
            }

            val clamped = mix.coerceIn(-0.92, 0.92)
            out[i] = (clamped * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private suspend fun playPcmTrack(samples: ShortArray, sampleRate: Int): Boolean {
        var track: AudioTrack? = null
        return try {
            val byteCount = samples.size * 2
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteCount)
                .build()

            val written = track.write(samples, 0, samples.size)
            if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return false
            }
            track.play()
            val durationMs = (samples.size * 1000L / sampleRate) + 180L
            delay(durationMs)
            true
        } catch (_: Throwable) {
            false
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

    private suspend fun playFallbackTone() {
        var tg: ToneGenerator? = null
        try {
            tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)
            delay(400L)
        } catch (_: Throwable) {
        } finally {
            try {
                tg?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
