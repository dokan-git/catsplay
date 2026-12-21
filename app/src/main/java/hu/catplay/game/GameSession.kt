package hu.catplay.game

import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** Egy préda-fajtára vonatkozó játékstatisztika (az alkalmazkodás és az eredményképernyő használja). */
class KindStats {
    var touches = 0; internal set
    var catches = 0; internal set
    var seconds = 0.0; internal set
}

/**
 * Egy játékmenet: játékidő, elkapások, prédaváltás és alkalmazkodás. Nem függ az Androidtól.
 *
 * Az alkalmazkodás egyszerű szabályokra épül (nincs mesterséges intelligencia):
 *  - vegyes módban időnként prédát vált, mert az állandó inger gyorsan elveszíti a hatását;
 *  - ha sokáig nincs érintés ("unalom"), korábban vált, vagy meglepetést okoz;
 *  - ha sok a sikertelen érintés, ideiglenesen segít (nagyobb találati sugár, ritkább menekülés);
 *  - a játékidő lejárta után lassabb prédával sikeres elkapásra vár, és azzal fejezi be.
 *
 * Mindez hipotézis, amelyet valódi macskákon kell kipróbálni.
 *
 * @param priorRates a korábbi játékokból tárolt érdeklődés (érintés/perc fajtánként) – a vegyes
 *   mód ennek megfelelően gyakrabban választja a kedvelt fajtákat.
 */
class GameSession(
    val config: GameConfig = GameConfig(),
    private val random: Random = Random.Default,
    val mode: PreyMode = PreyMode.MOUSE,
    private val priorRates: Map<PreyKind, Float> = emptyMap(),
) {
    init {
        config.validate()
    }

    val stats: Map<PreyKind, KindStats> = PreyKind.entries.associateWith { KindStats() }

    val prey = Prey(config, random, initialKind = mode.kinds.first())

    // Duplapontos számláló, hogy az 5 perces összegzés ne csússzon el a lebegőpontos hibától.
    private var elapsedSec = 0.0
    private var rotationLeft = 0f
    private var sinceTouch = 0f
    private var touchesSinceCatch = 0
    private var assistLeft = 0f
    private var finaleCatchLeft = -1f

    /** Eddig eltelt játékidő másodpercben (a végső elkapásra várakozással együtt). */
    val elapsed: Float get() = elapsedSec.toFloat()

    var catches = 0; private set
    var touches = 0; private set
    var finished = false; private set

    /** A játékidő lejárt; a játék a következő sikeres elkapásra vár. */
    val finale: Boolean get() = prey.finale

    init {
        rotationLeft = nextRotation()
        if (mode == PreyMode.MIX) {
            // A kezdő fajta is az eddigi érdeklődés szerint dől el.
            prey.requestKind(pickNext(exclude = null))
        }
    }

    fun resize(width: Float, height: Float) = prey.resize(width, height)

    /** Idő előreléptetése; a nagy képkockát kisebb fizikai lépésekre bontja. */
    fun update(dt: Float) {
        if (finished || dt <= 0f) return
        val limit = config.gameDurationSec.toDouble() + if (prey.finale) config.finaleGraceSec else 0f
        val d = min(dt.toDouble(), limit - elapsedSec).toFloat()
        advance(d)
        elapsedSec += d.toDouble()

        if (!prey.finale) {
            if (elapsedSec >= config.gameDurationSec - 1e-6) {
                if (config.finaleGraceSec > 0f) {
                    prey.startFinale()
                } else {
                    elapsedSec = config.gameDurationSec.toDouble()
                    finished = true
                }
            }
        } else {
            if (finaleCatchLeft >= 0f) {
                finaleCatchLeft -= d
                if (finaleCatchLeft <= 0f) finished = true
            }
            if (elapsedSec >= config.gameDurationSec + config.finaleGraceSec - 1e-6) finished = true
        }
    }

    private fun advance(d: Float) {
        var left = d
        while (left > 1e-6f) {
            val step = min(left, config.maxStep)
            prey.update(step)
            left -= step
        }
        stats.getValue(prey.kind).seconds += d.toDouble()
        sinceTouch += d
        if (prey.finale) return

        if (assistLeft > 0f) {
            assistLeft -= d
            if (assistLeft <= 0f) prey.assist = false
        }
        if (mode == PreyMode.MIX && !prey.switching) {
            rotationLeft -= d
            if (rotationLeft <= 0f || sinceTouch >= config.boredomSec) {
                prey.requestKind(pickNext(exclude = prey.kind))
                rotationLeft = nextRotation()
                sinceTouch = 0f
            }
        } else if (mode != PreyMode.MIX && sinceTouch >= config.boredomSec) {
            prey.provoke()
            sinceTouch = 0f
        }
    }

    /**
     * Egy újonnan letett ujj. Mivel az első találat azonnal CAUGHT állapotba teszi a prédát,
     * ugyanazzal az elkapással egyszerre érkező további érintések már nem számítanak.
     */
    fun touchDown(x: Float, y: Float): TouchResult {
        if (finished) return TouchResult.IGNORED
        val kindStats = stats.getValue(prey.kind)
        val r = prey.onTouch(x, y)
        touches++
        kindStats.touches++
        sinceTouch = 0f
        if (r == TouchResult.HIT) {
            catches++
            kindStats.catches++
            touchesSinceCatch = 0
            prey.assist = prey.finale
            assistLeft = 0f
            // A végső elkapás után a reakció még lejátszódik, és csak utána ér véget a játék.
            if (prey.finale && finaleCatchLeft < 0f) finaleCatchLeft = config.caughtDuration
        } else {
            touchesSinceCatch++
            if (!prey.finale && touchesSinceCatch >= config.assistTouches) {
                prey.assist = true
                assistLeft = config.assistSeconds
                touchesSinceCatch = 0
            }
        }
        return r
    }

    /** A legtöbb érintést kapott fajta (ha volt érintés). */
    fun favoriteKind(): PreyKind? =
        stats.entries.filter { it.value.touches > 0 }.maxByOrNull { it.value.touches }?.key

    /** Érdeklődés fajtánként (érintés/perc) – a következő játékok súlyozásához tárolható. */
    fun engagementRates(): Map<PreyKind, Float> =
        stats.mapValues { (_, st) -> if (st.seconds < 20.0) 0f else (st.touches / (st.seconds / 60.0)).toFloat() }

    private fun nextRotation() = config.rotateMin + random.nextFloat() * (config.rotateMax - config.rotateMin)

    /** Súlyozott választás: a nagyobb érdeklődést kiváltó fajta gyakrabban jön, de a váltás mindig újdonság. */
    private fun pickNext(exclude: PreyKind?): PreyKind {
        val candidates = mode.kinds.filter { it != exclude }.ifEmpty { mode.kinds }
        fun rate(k: PreyKind): Float {
            val st = stats.getValue(k)
            return (st.touches + (priorRates[k] ?: 0f)) / (st.seconds.toFloat() / 60f + 1f)
        }
        val mean = candidates.map { rate(it) }.average().toFloat()
        val weights = candidates.map { 1f + rate(it) / (1f + mean) }
        var pick = random.nextFloat() * weights.sum()
        for ((i, w) in weights.withIndex()) {
            pick -= w
            if (pick <= 0f) return candidates[i]
        }
        return candidates.last()
    }
}

/** Játékidő "p:mm" alakban (pl. 300 mp → "5:00"). */
fun formatPlayTime(seconds: Float): String {
    val total = seconds.roundToInt().coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
}
