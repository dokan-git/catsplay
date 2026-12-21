package hu.catplay.game

import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Egy játékmenet: játékidő, elkapások és az egér. Nem függ az Androidtól.
 * A képernyő (GameView) ezt hívogatja képkockánként.
 */
class GameSession(
    val config: GameConfig = GameConfig(),
    random: Random = Random.Default,
) {
    init {
        config.validate()
    }

    val mouse = Mouse(config, random)

    // Duplapontos számláló, hogy az 5 perces összegzés ne csússzon el a lebegőpontos hibától.
    private var elapsedSec = 0.0

    /** Eddig eltelt játékidő másodpercben. */
    val elapsed: Float get() = elapsedSec.toFloat()

    var catches = 0; private set
    var finished = false; private set

    fun resize(width: Float, height: Float) = mouse.resize(width, height)

    /** Idő előreléptetése; a nagy képkockát kisebb fizikai lépésekre bontja. */
    fun update(dt: Float) {
        if (finished || dt <= 0f) return
        val d = min(dt.toDouble(), config.gameDurationSec - elapsedSec).toFloat()
        var left = d
        while (left > 1e-6f) {
            val step = min(left, config.maxStep)
            mouse.update(step)
            left -= step
        }
        elapsedSec += min(dt.toDouble(), config.gameDurationSec - elapsedSec)
        if (elapsedSec >= config.gameDurationSec - 1e-6) {
            elapsedSec = config.gameDurationSec.toDouble()
            finished = true
        }
    }

    /**
     * Egy újonnan letett ujj. Mivel az első találat azonnal CAUGHT állapotba teszi az egeret,
     * ugyanazzal az elkapással egyszerre érkező további érintések már nem számítanak.
     */
    fun touchDown(x: Float, y: Float): TouchResult {
        if (finished) return TouchResult.IGNORED
        val r = mouse.onTouch(x, y)
        if (r == TouchResult.HIT) catches++
        return r
    }
}

/** Játékidő "p:mm" alakban (pl. 300 mp → "5:00"). */
fun formatPlayTime(seconds: Float): String {
    val total = seconds.roundToInt().coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
}
