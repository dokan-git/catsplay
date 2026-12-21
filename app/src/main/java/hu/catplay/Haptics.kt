package hu.catplay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/** Rezgés: folyamatos "vergődés" a megfogott prédánál, rövid jelzés a felvétel indulásakor. */
@Suppress("DEPRECATION")
class Haptics(context: Context) {
    private val vibrator: Vibrator? = (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
        ?.takeIf { it.hasVibrator() }
    private var buzzing = false

    /** Folyamatos, lüktető rezgés, amíg a [stop] meg nem hívódik. */
    fun startBuzz() {
        val v = vibrator ?: return
        if (buzzing) return
        buzzing = true
        val pattern = longArrayOf(0, 40, 30, 25, 20, 60, 30)
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            v.vibrate(pattern, 0)
        }
    }

    fun stop() {
        if (!buzzing) return
        buzzing = false
        vibrator?.cancel()
    }

    /** Rövid, kétszeri rezgés (visszajelzés). */
    fun confirm() {
        val v = vibrator ?: return
        val pattern = longArrayOf(0, 60, 80, 60)
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            v.vibrate(pattern, -1)
        }
    }
}
