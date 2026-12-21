package hu.catplay

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Halk, rövid csippanás elkapáskor. A hangot programból állítjuk elő (nincs hangfájl).
 * Hiba esetén csendben nem szól: a játék a hang nélkül is teljes.
 */
class SoundPlayer {
    private var track: AudioTrack? = build()

    private fun build(): AudioTrack? = try {
        val sampleRate = 22050
        val count = (sampleRate * 0.12).toInt()
        val duration = count.toDouble() / sampleRate
        val data = ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            // Lágy, felfelé csúszó hang (1700 -> 2600 Hz), sin² burkolóval, halk (22%).
            val phase = 2.0 * PI * (1700.0 * t + (900.0 / (2.0 * duration)) * t * t)
            val s = sin(PI * i / count)
            (sin(phase) * s * s * 0.22 * 32767.0).toInt().toShort()
        }
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(count * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .also { it.write(data, 0, count) }
    } catch (e: Exception) {
        null
    }

    fun playCatch() {
        try {
            track?.let {
                it.stop()
                it.reloadStaticData()
                it.play()
            }
        } catch (e: Exception) {
            // hang nélkül tovább
        }
    }

    fun release() {
        try {
            track?.release()
        } catch (e: Exception) {
            // nincs teendő
        }
        track = null
    }
}
