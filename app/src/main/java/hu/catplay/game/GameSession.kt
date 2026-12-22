package hu.catplay.game

import java.util.Locale
import kotlin.math.hypot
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
    /** Egyszerre a képernyőn lévő figurák száma (1 = egyetlen préda). */
    val count: Int = 1,
    val style: PlayStyle = PlayStyle.HUNT,
    /** A tanult macskaprofil (ízlés, sebesség); null = nincs tanulás, csak a [priorRates]. */
    model: CatModel? = null,
) {
    init {
        config.validate()
    }

    /** A használt macskaprofil; cserélhető (profilváltás), a hangolás a következő fajtaváltásnál érvényesül. */
    var model: CatModel? = model
        private set

    private var obs = Observations()
    private val reactedSerial = IntArray(count.coerceAtLeast(1)) { -1 }

    val stats: Map<PreyKind, KindStats> = PreyKind.entries.associateWith { KindStats() }

    /**
     * Az egyidejű figurák. A 0. a legkisebb (az alapméret), a többi mindig nagyobb; a színváltozatuk
     * is eltér, a fajtájuk vegyes módban különböző.
     */
    val preys: List<Prey> = List(count.coerceAtLeast(1)) { i ->
        Prey(config, random, mode.kinds.first(), sizeScale = sizeForSlot(i, count, random), variant = i, style = style)
    }

    /** Az első (legkisebb) figura. */
    val prey: Prey get() = preys[0]

    private var sharedCovers: List<Cover> = emptyList()

    /** A megjelenítendő takarások (több figura esetén közösek). */
    val covers: List<Cover> get() = if (preys.size > 1) sharedCovers else prey.covers

    /** Az utolsó érintéssel megfogott/elkapott figura (ha az érintés találat volt). */
    var lastHit: Prey? = null; private set
    private var emptyTime = 0f
    private var rotIdx = 0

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

    /** Valamelyik figurát éppen megfogták (bújócska): a készülék ilyenkor rezeg. */
    val held: Boolean get() = preys.any { it.held }

    init {
        rotationLeft = nextRotation()
        for (p in preys) {
            // Teszt módban a mérés tiszta marad: nincs hangolás.
            if (style != PlayStyle.TEST) p.tuner = { k, c -> this.model?.tune(c, k) ?: c }
            p.retune()
        }
        if (preys.size > 1) {
            for (p in preys) {
                p.coverSource = { sharedCovers }
                p.canLeave = { preys.any { it !== p && it.staying } }
            }
        }
        if (mode == PreyMode.MIX) {
            // A kezdő fajták is az eddigi érdeklődés szerint dőlnek el; több figura más-más fajta.
            val used = ArrayList<PreyKind>()
            for (p in preys) {
                val k = pickNext(exclude = used)
                p.requestKind(k)
                used += k
            }
        }
    }

    private var sizeW = 0f
    private var sizeH = 0f

    fun resize(width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        if (preys.size > 1) {
            val r = config.coverRadius * min(width, height)
            if (sharedCovers.isEmpty()) {
                sharedCovers = makeCoverList(config.coverCount + 1, r, width, height, random, varied = true)
            } else {
                val fx = width / sizeW
                val fy = height / sizeH
                val ratio = min(width, height) / min(sizeW, sizeH)
                sharedCovers = sharedCovers.map { Cover(it.x * fx, it.y * fy, it.r * ratio, it.seed) }
            }
        }
        sizeW = width
        sizeH = height
        for (p in preys) p.resize(width, height)
    }

    /** Idő előreléptetése; a nagy képkockát kisebb fizikai lépésekre bontja. */
    fun update(dt: Float) {
        if (finished || dt <= 0f) return
        val limit = config.gameDurationSec.toDouble() + if (finale) config.finaleGraceSec else 0f
        val d = min(dt.toDouble(), limit - elapsedSec).toFloat()
        advance(d)
        elapsedSec += d.toDouble()

        if (!finale) {
            if (elapsedSec >= config.gameDurationSec - 1e-6) {
                if (config.finaleGraceSec > 0f) {
                    for (p in preys) p.startFinale()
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
            for (p in preys) {
                p.update(step)
                p.state.moveClass()?.let { obs.addExposure(p.kind, it, step.toDouble()) }
            }
            left -= step
        }
        for (p in preys) stats.getValue(p.kind).seconds += d.toDouble() / preys.size
        sinceTouch += d
        if (finale) return

        // Soha ne legyen üres a képernyő: ha minden figura eltűnt, az egyik azonnal visszatér.
        if (preys.size > 1 && preys.none { it.present }) {
            emptyTime += d
            if (emptyTime > 0.25f) {
                preys.first().forceAppear()
                emptyTime = 0f
            }
        } else {
            emptyTime = 0f
        }

        if (assistLeft > 0f) {
            assistLeft -= d
            if (assistLeft <= 0f) for (p in preys) p.assist = false
        }
        if (mode == PreyMode.MIX && preys.none { it.switching }) {
            rotationLeft -= d
            if (rotationLeft <= 0f || sinceTouch >= config.boredomSec) {
                // Mindig csak az egyik figura vált, és csak ha marad más a képernyőn.
                val order = preys.indices.map { (rotIdx + it) % preys.size }
                val slot = order.map { preys[it] }.firstOrNull { p -> p.staying && (preys.size == 1 || preys.any { it !== p && it.staying }) }
                if (slot != null) {
                    rotIdx = (preys.indexOf(slot) + 1) % preys.size
                    slot.requestKind(pickNext(exclude = preys.map { it.kind }))
                    rotationLeft = nextRotation()
                    sinceTouch = 0f
                }
            }
        } else if (mode != PreyMode.MIX && sinceTouch >= config.boredomSec) {
            preys.firstOrNull { it.staying }?.provoke()
            sinceTouch = 0f
        }
    }

    /**
     * Egy újonnan letett ujj. Az érintés legfeljebb egy figurát kap el (a közepéhez legközelebbit);
     * mivel az első találat azonnal kiveszi az elkapható állapotból, az ugyanazzal egyszerre érkező
     * további érintések már nem számítanak.
     */
    fun touchDown(x: Float, y: Float): TouchResult {
        if (finished) return TouchResult.IGNORED
        var hitPrey: Prey? = null
        var best = Float.MAX_VALUE
        for (p in preys) {
            if (!p.catchable) continue
            val d = hypot(x - p.x, y - p.y)
            if (d <= p.hitRadiusPx && d / p.hitRadiusPx < best) {
                best = d / p.hitRadiusPx
                hitPrey = p
            }
        }
        val nearest = hitPrey ?: preys.minByOrNull { hypot(x - it.x, y - it.y) }!!
        val kindStats = stats.getValue(nearest.kind)
        // Mérés (a préda állapota az érintés előtti): mozgásosztály és reakcióidő az új esemény óta.
        val touchedKind = nearest.kind
        val touchedClass = nearest.state.moveClass()
        val nearestIdx = preys.indexOf(nearest)
        var reaction: Float? = null
        if (touchedClass != null && touchedClass != MoveClass.STILL && reactedSerial[nearestIdx] != nearest.stateSerial) {
            reaction = nearest.stateTime
            reactedSerial[nearestIdx] = nearest.stateSerial
        }
        var r = TouchResult.IGNORED
        lastHit = null
        if (hitPrey != null) {
            r = hitPrey.onTouch(x, y)
        } else {
            for (p in preys) {
                val pr = p.onTouch(x, y)
                if (pr == TouchResult.FLEE || (pr == TouchResult.MISS && r == TouchResult.IGNORED)) r = pr
            }
        }
        touches++
        kindStats.touches++
        sinceTouch = 0f
        obs.addTouch(touchedKind, touchedClass, r == TouchResult.HIT, reaction)
        if (r == TouchResult.HIT) {
            lastHit = hitPrey
            catches++
            kindStats.catches++
            touchesSinceCatch = 0
            for (p in preys) p.assist = finale
            assistLeft = 0f
            // A végső elkapás után a reakció még lejátszódik, és csak utána ér véget a játék.
            // Bújócskában a megfogott préda elengedésekor ér véget (lásd [release]).
            if (finale && finaleCatchLeft < 0f && style == PlayStyle.HUNT) finaleCatchLeft = config.caughtDuration
        } else {
            touchesSinceCatch++
            if (!finale && touchesSinceCatch >= config.assistTouches) {
                for (p in preys) p.assist = true
                assistLeft = config.assistSeconds
                touchesSinceCatch = 0
            }
        }
        return r
    }

    /** Az ujj felemelése: a megfogott préda(k) elengedése, menekülés (bújócska). */
    fun release() {
        var any = false
        for (p in preys) if (p.release()) any = true
        if (any && finale && finaleCatchLeft < 0f) finaleCatchLeft = 0.6f
    }

    /** Egyetlen megfogott figura elengedése (az ujja felemelkedett). */
    fun release(p: Prey) {
        if (p.release() && finale && finaleCatchLeft < 0f) finaleCatchLeft = 0.6f
    }

    /**
     * Az eddig gyűjtött mérések átadása (és nullázása): a profilba építéshez, játék végén vagy profilváltáskor.
     */
    fun drainObservations(): Observations {
        val o = obs
        obs = Observations()
        return o
    }

    /** Profilváltás: az új modell ízlése érvényesül (a préda azonnal újrahangolódik). */
    fun switchModel(newModel: CatModel?) {
        model = newModel
        for (p in preys) p.retune()
    }

    /** A legtöbb érintést kapott fajta (ha volt érintés). */
    fun favoriteKind(): PreyKind? =
        stats.entries.filter { it.value.touches > 0 }.maxByOrNull { it.value.touches }?.key

    /** Érdeklődés fajtánként (érintés/perc) – a következő játékok súlyozásához tárolható. */
    fun engagementRates(): Map<PreyKind, Float> =
        stats.mapValues { (_, st) -> if (st.seconds < 20.0) 0f else (st.touches / (st.seconds / 60.0)).toFloat() }

    private fun nextRotation() = config.rotateMin + random.nextFloat() * (config.rotateMax - config.rotateMin)

    /** Súlyozott választás: a nagyobb érdeklődést kiváltó fajta gyakrabban jön, de a váltás mindig újdonság. */
    private var testIdx = 0

    private fun pickNext(exclude: Collection<PreyKind>): PreyKind {
        if (style == PlayStyle.TEST) {
            // Teszt: fix sorrend, minden fajta egyforma ideig.
            val kinds = PreyKind.entries
            return kinds[testIdx++ % kinds.size]
        }
        val candidates = mode.kinds.filter { it !in exclude }.ifEmpty { mode.kinds }
        val m = model
        if (m != null) {
            val recent = stats.mapValues { it.value.seconds.toFloat() }
            val weights = candidates.map { m.weight(it, recent) }
            var pick = random.nextFloat() * weights.sum()
            for ((i, w) in weights.withIndex()) {
                pick -= w
                if (pick <= 0f) return candidates[i]
            }
            return candidates.last()
        }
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

/**
 * A [slot]. figura mérete: a 0. az alapméret (a legkisebb), a többi mindig nagyobb.
 * (Egyetlen figurával az alapméret.)
 */
internal fun sizeForSlot(slot: Int, count: Int, random: Random): Float =
    if (slot == 0 || count <= 1) 1f else 1f + 0.5f * slot + random.nextFloat() * 0.15f

/** Játékidő "p:mm" alakban (pl. 300 mp → "5:00"). */
fun formatPlayTime(seconds: Float): String {
    val total = seconds.roundToInt().coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
}
