package hu.catplay

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import hu.catplay.game.PreyKind
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Halk hanghatások: elkapáskor fajtánként más csippanás, száguldáskor finom surranás.
 * A hangokat programból állítjuk elő (nincs hangfájl). Hiba esetén csendben nem szól:
 * a játék a hang nélkül is teljes.
 */
class SoundPlayer {
    private val sampleRate = 22050
    private val catchTracks: Map<PreyKind, AudioTrack?> = mapOf(
        PreyKind.MOUSE to build(chirp(1900.0, 2800.0, 0.11, 0.22)),
        PreyKind.INSECT to build(chirp(3000.0, 3800.0, 0.07, 0.18)),
        PreyKind.FISH to build(chirp(420.0, 950.0, 0.12, 0.24)),
        PreyKind.BIRD to build(chirp(2600.0, 4200.0, 0.09, 0.2)),
    )
    private val rustleTrack: AudioTrack? = build(rustle(0.16, 0.10))
    private var lastRustle = 0L

    /** Lágy, felfelé csúszó hang sin² burkolóval. */
    private fun chirp(f0: Double, f1: Double, seconds: Double, volume: Double): ShortArray {
        val n = (sampleRate * seconds).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / sampleRate
            val phase = 2.0 * PI * (f0 * t + ((f1 - f0) / (2.0 * seconds)) * t * t)
            val s = sin(PI * i / n)
            (sin(phase) * s * s * volume * 32767.0).toInt().toShort()
        }
    }

    /** Rövid, halk "surranás" (szűrt zaj gyorsan lecsengő burkolóval). */
    private fun rustle(seconds: Double, volume: Double): ShortArray {
        val n = (sampleRate * seconds).toInt()
        val rnd = java.util.Random(7)
        var prev = 0.0
        return ShortArray(n) { i ->
            val noise = rnd.nextDouble() * 2.0 - 1.0
            val high = noise - prev // magas hangok: száraz, levélszerű suhogás
            prev = noise
            val env = exp(-i.toDouble() / (n * 0.28)) * sin(PI * minOf(1.0, i / (n * 0.08)) / 2.0)
            (high * 0.5 * env * volume * 32767.0).toInt().toShort()
        }
    }

    private fun build(data: ShortArray): AudioTrack? = try {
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
            .setBufferSizeInBytes(data.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .also { it.write(data, 0, data.size) }
    } catch (e: Exception) {
        null
    }

    private fun play(track: AudioTrack?) {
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

    fun playCatch(kind: PreyKind) = play(catchTracks[kind])

    /** Surranás hirtelen megindulásnál; legfeljebb félmásodpercenként. */
    fun playRustle() {
        val now = System.nanoTime()
        if (now - lastRustle < 500_000_000L) return
        lastRustle = now
        play(rustleTrack)
    }

    fun release() {
        try {
            catchTracks.values.forEach { it?.release() }
            rustleTrack?.release()
        } catch (e: Exception) {
            // nincs teendő
        }
    }
}
