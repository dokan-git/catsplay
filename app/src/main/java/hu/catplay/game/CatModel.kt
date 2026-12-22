package hu.catplay.game

import kotlin.math.max
import kotlin.math.min

/**
 * A préda mozgásának osztályai: melyik fajta mozgás köti le a macskát? A megfigyelés és a hangolás ezeken alapul.
 *  RUN   – szabad futás (és a rejtekhely felé futás)
 *  FLEE  – menekülés
 *  STILL – megtorpanás, állás, lüktetés (leselkedés)
 *  SNEAK – settenkedés, takarás alatti mozgás, kikukucskálás
 */
enum class MoveClass { RUN, FLEE, STILL, SNEAK }

/** A préda állapotának mozgásosztálya; null, ha az állapot nem számít bele (elkapás, várakozás, képernyőn kívül). */
fun PreyState.moveClass(): MoveClass? = when (this) {
    PreyState.RUN, PreyState.HIDING -> MoveClass.RUN
    PreyState.FLEE -> MoveClass.FLEE
    PreyState.PAUSE, PreyState.STALL, PreyState.HELD -> MoveClass.STILL
    PreyState.CREEP, PreyState.UNDER, PreyState.PEEK -> MoveClass.SNEAK
    PreyState.CAUGHT, PreyState.WAIT, PreyState.AWAY -> null
}

private val KINDS = PreyKind.entries.size
private val CLASSES = MoveClass.entries.size

/**
 * Egy játékmenet (vagy egy profilváltásig tartó szakasza) során gyűjtött mérések: a préda mennyi ideig
 * volt látható fajtánként és mozgásosztályonként, és hányszor próbálta a macska megfogni.
 */
class Observations {
    /** Látható idő (mp) fajta × mozgásosztály szerint. */
    val exposure = Array(KINDS) { DoubleArray(CLASSES) }
    val touches = Array(KINDS) { IntArray(CLASSES) }
    val catches = IntArray(KINDS)
    val reactionSum = DoubleArray(KINDS)
    val reactionCount = IntArray(KINDS)

    fun addExposure(kind: PreyKind, cls: MoveClass, seconds: Double) {
        exposure[kind.ordinal][cls.ordinal] += seconds
    }

    fun addTouch(kind: PreyKind, cls: MoveClass?, caught: Boolean, reaction: Float?) {
        val k = kind.ordinal
        if (cls != null) touches[k][cls.ordinal]++
        if (caught) catches[k]++
        if (reaction != null && reaction in 0f..MAX_REACTION) {
            reactionSum[k] += reaction.toDouble()
            reactionCount[k]++
        }
    }

    val totalSeconds: Double get() = exposure.sumOf { it.sum() }
    val totalTouches: Int get() = touches.sumOf { it.sum() }
    val totalCatches: Int get() = catches.sum()

    /** Fajtánkénti látható idő (mp). */
    fun secondsOf(kind: PreyKind): Double = exposure[kind.ordinal].sum()

    fun isEmpty(): Boolean = totalSeconds <= 0.0 && totalTouches == 0

    companion object {
        /** Ennél hosszabb "reakcióidő" már nem reakció (a macska nem figyelte a prédát). */
        const val MAX_REACTION = 6f
    }
}

/** Egy lejátszott menet összegzése az előzményekhez és a statisztikához. */
data class SessionRecord(
    val timestamp: Long,
    val seconds: Float,
    val touches: Int,
    val catches: Int,
    val style: PlayStyle,
    /** A gazdi értékelése: 0 = nincs, 1 = nem kötötte le, 2 = közepesen, 3 = nagyon lekötötte. */
    val rating: Int,
    /** Átlagos reakcióidő mp-ben, vagy -1, ha nem mérhető. */
    val avgReaction: Float,
)

/**
 * Egy macska (vagy az alap profil) tanult modellje: mi köti le (melyik préda, milyen mozgással), milyen gyorsan
 * reagál, és az előző menetek összegzése. Nem függ az Androidtól, szövegként elmenthető.
 *
 * Működés (hipotézis, valódi macskákon kell kipróbálni):
 *  - minden mérés idővel veszít a súlyából (a macska ízlése változik), ezért új mérés előtt a régiek halványulnak;
 *  - a fajta érdeklődése az érintések száma percenként, a mért idővel "megfogva" (kevés adatnál az átlag felé húz);
 *  - a gazdi értékelése (lekötötte-e a macskát, érintés nélkül is) módosítja az érdeklődést;
 *  - az új fajták és a régen látott fajták kapnak egy kis újdonságbónuszt, hogy ne ragadjon be a választás;
 *  - a mozgásosztályok (futás, megtorpanás, settenkedés) kedveltsége finoman hangolja a préda mozgását;
 *  - a reakcióidő és az elkapási arány a sebességet hangolja (nehéz → lassabb, túl könnyű → gyorsabb).
 */
class CatModel {
    private val exposure = Array(KINDS) { DoubleArray(CLASSES) }
    private val touches = Array(KINDS) { DoubleArray(CLASSES) }
    private val catches = DoubleArray(KINDS)
    private val reactionSum = DoubleArray(KINDS)
    private val reactionCount = DoubleArray(KINDS)

    /** A gazdi értékeléséből: fajtánként súlyozott "lekötöttségi" kredit percekben (pozitív: lekötő, negatív: unalmas). */
    private val credit = DoubleArray(KINDS)

    /** A sebesség finomhangolása (1 = változatlan). */
    var speedAdjust = 1f; private set

    var sessionCount = 0; private set
    var totalSeconds = 0.0; private set
    var totalTouches = 0; private set
    var totalCatches = 0; private set

    /** Játékidő óránként (0..23), mp. */
    val hourSeconds = DoubleArray(24)

    private val _history = ArrayList<SessionRecord>()
    val history: List<SessionRecord> get() = _history

    // ------------------------------------------------------------------ mérések beépítése

    /** Egy szakasz méréseinek beépítése; előtte a régebbi mérések halványulnak. */
    fun merge(obs: Observations, hourOfDay: Int = -1, adapt: Boolean = true) {
        if (obs.isEmpty()) return
        fade(DECAY)
        for (k in 0 until KINDS) {
            for (c in 0 until CLASSES) {
                exposure[k][c] += obs.exposure[k][c]
                touches[k][c] += obs.touches[k][c].toDouble()
            }
            catches[k] += obs.catches[k].toDouble()
            reactionSum[k] += obs.reactionSum[k]
            reactionCount[k] += obs.reactionCount[k].toDouble()
        }
        totalSeconds += obs.totalSeconds
        totalTouches += obs.totalTouches
        totalCatches += obs.totalCatches
        if (hourOfDay in 0..23) hourSeconds[hourOfDay] += obs.totalSeconds
        if (adapt) adaptSpeed(obs)
    }

    /**
     * A gazdi értékelése: 1 = nem kötötte le, 2 = közepesen, 3 = nagyon. A kredit a fajták látott idejével arányos
     * (amit a macska sokat látott, és "nagyon lekötötte", az kap pluszt).
     */
    fun addRating(rating: Int, obs: Observations) {
        if (rating !in 1..3) return
        val w = (rating - 2).toDouble() // -1, 0, +1
        val total = obs.totalSeconds
        if (total <= 0.0) return
        for (kind in PreyKind.entries) {
            credit[kind.ordinal] += w * obs.secondsOf(kind) / 60.0
        }
    }

    fun addRecord(record: SessionRecord) {
        sessionCount++
        _history.add(record)
        while (_history.size > MAX_HISTORY) _history.removeAt(0)
    }

    /** Az utolsó menet értékelésének rögzítése az előzményekben (a gazdi az eredményképernyőn adja meg). */
    fun setLastRating(rating: Int) {
        val last = _history.lastOrNull() ?: return
        _history[_history.size - 1] = last.copy(rating = rating)
    }

    private fun fade(f: Double) {
        for (k in 0 until KINDS) {
            for (c in 0 until CLASSES) {
                exposure[k][c] *= f
                touches[k][c] *= f
            }
            catches[k] *= f
            reactionSum[k] *= f
            reactionCount[k] *= f
            credit[k] *= f
        }
    }

    private fun adaptSpeed(obs: Observations) {
        val t = obs.totalTouches
        if (t < MIN_TOUCHES_FOR_SPEED) return
        val rate = obs.totalCatches.toFloat() / t
        val dir = when {
            rate < 0.25f -> -1f // sok mellényúlás: lassabban
            rate > 0.75f -> 1f // túl könnyű: gyorsabban
            else -> 0f
        }
        speedAdjust = (speedAdjust * (1f + 0.05f * dir)).coerceIn(MIN_SPEED_ADJUST, MAX_SPEED_ADJUST)
    }

    // ------------------------------------------------------------------ lekérdezések

    /** Az összes fajtára vett érintés/perc (az átlag, amelyhez a fajták viszonyulnak). */
    private fun globalRate(): Double {
        val sec = exposure.sumOf { it.sum() }
        val t = touches.sumOf { it.sum() }
        return if (sec <= 0.0) 0.0 else t / (sec / 60.0)
    }

    /** Fajta érdeklődése: érintés/perc, a mért idővel megfogva, a gazdi értékelésével módosítva. */
    fun interest(kind: PreyKind): Double {
        val k = kind.ordinal
        val sec = exposure[k].sum()
        val t = touches[k].sum()
        val g = globalRate()
        val shrink = SHRINK_MINUTES
        val rate = (t + g * shrink) / (sec / 60.0 + shrink)
        val creditPerMin = credit[k] / (sec / 60.0 + shrink)
        return rate * (1.0 + 0.5 * creditPerMin.coerceIn(-1.0, 1.0))
    }

    /** Látott idő (mp) egy fajtából. */
    fun secondsOf(kind: PreyKind): Double = exposure[kind.ordinal].sum()

    /** Egy fajta átlagos reakcióideje mp-ben (a préda mozgásának kezdete és az érintés között), vagy null. */
    fun reaction(kind: PreyKind): Float? {
        val n = reactionCount[kind.ordinal]
        return if (n < 3.0) null else (reactionSum[kind.ordinal] / n).toFloat()
    }

    /** Átlagos reakcióidő az összes fajtára, vagy null. */
    fun averageReaction(): Float? {
        val n = reactionCount.sum()
        return if (n < 3.0) null else (reactionSum.sum() / n).toFloat()
    }

    /** Elkapási arány (0..1), vagy null, ha kevés az érintés. */
    fun catchRate(): Float? {
        val t = touches.sumOf { it.sum() }
        return if (t < 5.0) null else (catches.sum() / t).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Választási súly a vegyes módhoz: az érdeklődéssel arányos, de mindig van esély a többi fajtára is, és az
     * ritkán látott fajta újdonságbónuszt kap. [recentSeconds]: az utóbbi időben látott idő fajtánként.
     */
    fun weight(kind: PreyKind, recentSeconds: Map<PreyKind, Float> = emptyMap()): Float {
        val candidates = PreyKind.entries
        val values = candidates.map { interest(it) }
        val mean = values.average()
        val rel = if (mean <= 1e-6) 0.0 else interest(kind) / mean - 1.0 // -1..+n
        val base = 1.0 + rel.coerceIn(-0.6, 1.5)
        val seen = recentSeconds[kind] ?: 0f
        val novelty = if (seen < NOVELTY_SECONDS) 0.3 else 0.0
        return max(0.15, base + novelty).toFloat()
    }

    /** A mozgásosztály kedveltsége a fajtán belül: 1 = átlagos, >1 = kedvelt. Kevés adatnál 1. */
    fun movePreference(kind: PreyKind, cls: MoveClass): Float {
        val k = kind.ordinal
        val sec = exposure[k].sum()
        if (sec < MIN_SECONDS_FOR_TUNING) return 1f
        val overall = touches[k].sum() / (sec / 60.0)
        if (overall <= 1e-6) return 1f
        val e = exposure[k][cls.ordinal]
        val shrink = SHRINK_MINUTES
        val rate = (touches[k][cls.ordinal] + overall * shrink) / (e / 60.0 + shrink)
        return (rate / overall).toFloat().coerceIn(0.5f, 1.8f)
    }

    /**
     * A préda beállításainak finom hangolása a macska ízléséhez. A változás mértéke szándékosan kicsi
     * (legfeljebb kb. ±35%), hogy az újdonság és a játék természetessége megmaradjon; a tartományok érvényesek maradnak.
     */
    fun tune(cfg: GameConfig, kind: PreyKind): GameConfig {
        fun damp(p: Float): Float = (1f + 0.5f * (p - 1f)).coerceIn(0.75f, 1.35f)
        val run = damp(movePreference(kind, MoveClass.RUN))
        val still = damp(movePreference(kind, MoveClass.STILL))
        val sneak = damp(movePreference(kind, MoveClass.SNEAK))
        return cfg.copy(
            speedFactor = cfg.speedFactor * speedAdjust,
            runMin = cfg.runMin * run,
            runMax = cfg.runMax * run,
            pauseMin = cfg.pauseMin * still,
            pauseMax = cfg.pauseMax * still,
            seekWaitMin = cfg.seekWaitMin * still,
            seekWaitMax = cfg.seekWaitMax * still,
            seekMoveMin = cfg.seekMoveMin * run,
            seekMoveMax = cfg.seekMoveMax * run,
            coverChance = min(1f, cfg.coverChance * sneak),
            peekChance = min(1f, cfg.peekChance * sneak),
            hideChance = min(1f, cfg.hideChance * sneak),
        )
    }

    /** A legkedveltebb fajta (kellő adatnál), vagy null. */
    fun favoriteKind(): PreyKind? {
        val seen = PreyKind.entries.filter { secondsOf(it) >= MIN_SECONDS_FOR_RANK }
        if (seen.size < 2 && totalTouches < 5) return null
        return seen.maxByOrNull { interest(it) }
    }

    /** A legkedveltebb mozgásosztály egy fajtán belül, vagy az összes fajtán át (null: kevés adat). */
    fun favoriteMove(): MoveClass? {
        var best: MoveClass? = null
        var bestRate = 0.0
        for (cls in MoveClass.entries) {
            val e = exposure.sumOf { it[cls.ordinal] }
            val t = touches.sumOf { it[cls.ordinal] }
            if (e < MIN_SECONDS_FOR_RANK) continue
            val rate = (t + globalRate() * SHRINK_MINUTES) / (e / 60.0 + SHRINK_MINUTES)
            if (rate > bestRate) {
                bestRate = rate
                best = cls
            }
        }
        return best.takeIf { totalTouches >= 5 }
    }

    /** A legaktívabb napszak (óra), vagy -1. */
    fun bestHour(): Int {
        val h = hourSeconds.indices.maxByOrNull { hourSeconds[it] } ?: return -1
        return if (hourSeconds[h] > 0.0) h else -1
    }

    // ------------------------------------------------------------------ mentés

    /** Egyszerű szöveges alak (kulcs=érték sorok), hogy a SharedPreferences-ben tárolható legyen. */
    fun toText(): String {
        val sb = StringBuilder()
        sb.append("v=1\n")
        sb.append("speed=").append(speedAdjust).append('\n')
        sb.append("sessions=").append(sessionCount).append('\n')
        sb.append("secs=").append(totalSeconds).append('\n')
        sb.append("touches=").append(totalTouches).append('\n')
        sb.append("catches=").append(totalCatches).append('\n')
        sb.append("hours=").append(hourSeconds.joinToString(",")).append('\n')
        sb.append("catchesK=").append(catches.joinToString(",")).append('\n')
        sb.append("rsum=").append(reactionSum.joinToString(",")).append('\n')
        sb.append("rcnt=").append(reactionCount.joinToString(",")).append('\n')
        sb.append("credit=").append(credit.joinToString(",")).append('\n')
        for (k in 0 until KINDS) {
            sb.append("exp").append(k).append('=').append(exposure[k].joinToString(",")).append('\n')
            sb.append("tch").append(k).append('=').append(touches[k].joinToString(",")).append('\n')
        }
        for (r in _history) {
            sb.append("h=").append(r.timestamp).append(',').append(r.seconds).append(',').append(r.touches).append(',')
                .append(r.catches).append(',').append(r.style.ordinal).append(',').append(r.rating).append(',')
                .append(r.avgReaction).append('\n')
        }
        return sb.toString()
    }

    companion object {
        /** Egy szakasz után a korábbi mérések súlya ennyivel szorzódik. */
        const val DECAY = 0.93
        const val SHRINK_MINUTES = 2.0
        const val MIN_SECONDS_FOR_TUNING = 120.0
        const val MIN_SECONDS_FOR_RANK = 30.0
        const val MIN_TOUCHES_FOR_SPEED = 8
        const val NOVELTY_SECONDS = 45f
        const val MIN_SPEED_ADJUST = 0.8f
        const val MAX_SPEED_ADJUST = 1.25f
        const val MAX_HISTORY = 200

        /** A [toText] alakból; hibás vagy hiányos szöveg esetén amit lehet, betölt, a többi üres marad. */
        fun fromText(text: String?): CatModel {
            val m = CatModel()
            if (text.isNullOrBlank()) return m
            for (line in text.lineSequence()) {
                val i = line.indexOf('=')
                if (i <= 0) continue
                val key = line.substring(0, i)
                val v = line.substring(i + 1)
                try {
                    when {
                        key == "speed" -> m.speedAdjust = v.toFloat().coerceIn(MIN_SPEED_ADJUST, MAX_SPEED_ADJUST)
                        key == "sessions" -> m.sessionCount = v.toInt()
                        key == "secs" -> m.totalSeconds = v.toDouble()
                        key == "touches" -> m.totalTouches = v.toInt()
                        key == "catches" -> m.totalCatches = v.toInt()
                        key == "hours" -> fill(m.hourSeconds, v)
                        key == "catchesK" -> fill(m.catches, v)
                        key == "rsum" -> fill(m.reactionSum, v)
                        key == "rcnt" -> fill(m.reactionCount, v)
                        key == "credit" -> fill(m.credit, v)
                        key.startsWith("exp") -> key.substring(3).toIntOrNull()?.let { if (it in 0 until KINDS) fill(m.exposure[it], v) }
                        key.startsWith("tch") -> key.substring(3).toIntOrNull()?.let { if (it in 0 until KINDS) fill(m.touches[it], v) }
                        key == "h" -> {
                            val p = v.split(',')
                            if (p.size >= 7) {
                                m._history.add(
                                    SessionRecord(
                                        p[0].toLong(), p[1].toFloat(), p[2].toInt(), p[3].toInt(),
                                        PlayStyle.entries.getOrElse(p[4].toInt()) { PlayStyle.HUNT },
                                        p[5].toInt(), p[6].toFloat(),
                                    ),
                                )
                            }
                        }
                    }
                } catch (_: NumberFormatException) {
                    // hibás sor: kihagyjuk
                }
            }
            return m
        }

        private fun fill(target: DoubleArray, text: String) {
            val parts = text.split(',')
            for (i in target.indices) target[i] = parts.getOrNull(i)?.toDoubleOrNull() ?: 0.0
        }
    }
}
