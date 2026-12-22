package hu.catplay.game

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * A préda állapotai:
 *  RUN     – mozgás (változó irány és sebesség)
 *  PAUSE   – rövid megállás, utána hirtelen megindulás
 *  FLEE    – menekülés egy közeli, sikertelen érintés elől
 *  CAUGHT  – elkapás utáni reakció (vergődés, halványodás)
 *  WAIT    – elkapás után láthatatlan szünet, majd új helyen jelenik meg
 *  HIDING  – a legközelebbi szél vagy egy takarás felé fut
 *  UNDER   – takarás alatt mozog (csak a dudor látszik), onnan váratlanul kiugrik
 *  AWAY    – a képernyőn kívül rejtőzik, később visszatér
 *  PEEK    – a szélen csak az orra látszik ki; lesi a macskát, majd bevágtat vagy visszahúzódik
 *  STALL   – (bújócska) áll 1-3 mp-ig, néha helyben mozog és lüktet
 *  CREEP   – (bújócska) rövid szakaszon, kanyargósan halad a rejtekhely felé
 *  HELD    – (bújócska) megfogták: nagyobb és remeg; elengedve menekül a rejtekhelyre
 */
enum class PreyState { RUN, PAUSE, FLEE, CAUGHT, WAIT, HIDING, UNDER, AWAY, PEEK, STALL, CREEP, HELD }

/** Egy érintés hatása a prédára. */
enum class TouchResult {
    /** Elkapás. */
    HIT,
    /** Közeli mellényúlás, a préda reagált (menekül / elbújik). */
    FLEE,
    /** Közeli mellényúlás, de a préda nem reagált (véletlen vagy védett időszak). */
    MISS,
    /** Messze volt, vagy a préda éppen nem elkapható. */
    IGNORED,
}

/**
 * A préda mozgása és állapotgépe. Nem függ az Androidtól; a megjelenítés csak olvassa.
 * Minden mozgás időalapú (dt másodpercben), a véletlen pedig injektálható (tesztelhetőség).
 */
class Prey(
    private val base: GameConfig,
    private val rnd: Random = Random.Default,
    initialKind: PreyKind = PreyKind.MOUSE,
    /** Méretszorzó (>= 1): a legkisebb figura az alapméret, a többi csak nagyobb. */
    val sizeScale: Float = 1f,
    /** Színváltozat sorszáma (a megjelenítés a fajta palettájából választ). */
    val variant: Int = 0,
    val style: PlayStyle = PlayStyle.HUNT,
) {
    var kind = initialKind; private set

    /** A jelenlegi fajtához tartozó tényleges beállítások. */
    var cfg: GameConfig = base.forKind(initialKind).sized(sizeScale); private set

    /**
     * Ha meg van adva, a fajta beállításait ezzel finomítja (a tanult macskaprofil ízlése szerint).
     * A hangolás a következő fajtaváltáskor, vagy a [retune] hívásakor lép érvénybe.
     */
    var tuner: ((PreyKind, GameConfig) -> GameConfig)? = null

    /** Az aktuális fajta beállításainak újraszámolása (pl. profilváltás után). */
    fun retune() {
        cfg = tuned(base.forKind(kind).sized(sizeScale), kind)
    }

    private fun tuned(c: GameConfig, k: PreyKind): GameConfig = tuner?.invoke(k, c) ?: c

    /** Növekszik minden állapotváltáskor (a reakcióidő mérése ebből tudja, hogy új esemény kezdődött). */
    var stateSerial = 0; private set

    private var ownCovers: List<Cover> = emptyList()

    /** Ha meg van adva, a takarások közösek a többi préda-figurával. */
    var coverSource: (() -> List<Cover>)? = null

    val covers: List<Cover> get() = coverSource?.invoke() ?: ownCovers

    /** Elhagyhatja-e a képernyőt (a [GameSession] állítja be: legyen mindig látható figura). */
    var canLeave: () -> Boolean = { true }

    /** Segítő üzemmód: nagyobb találati sugár és ritkább menekülés (frusztráció ellen). */
    var assist = false

    /** A játékidő lejárt: a préda lassabb, nem menekül és nem bújik el, az elkapás a cél. */
    var finale = false; private set

    /** Növekszik minden hirtelen megindulásnál/kiugrásnál (a hangeffektus ebből tudja). */
    var dashCount = 0; private set

    var fieldW = 0f; private set
    var fieldH = 0f; private set
    val fieldScale: Float get() = min(fieldW, fieldH)

    var x = 0f; private set
    var y = 0f; private set
    var heading = 0f; private set
    var speed = 0f; private set
    var state = PreyState.WAIT; private set
    var stateTime = 0f; private set

    /** Animációs fázisok a megjelenítéshez (láb-/uszony- és farokmozgás). */
    var gaitPhase = 0f; private set
    var tailPhase = 0f; private set

    var caughtX = 0f; private set
    var caughtY = 0f; private set

    /** Ugrás magassága 0..1 (madár): a megjelenítés ebből rajzolja a szökkenést. */
    var hop = 0f; private set
    private var hopPhase = 0f
    private var seekCoverIdx = -1
    private var seekTx = 0f
    private var seekTy = 0f
    private var wobble = 0f
    private var wobbleLeft = 0f
    private var wiggleStart = -10f
    private var wiggleLen = 0f

    private var pendingKind: PreyKind? = null
    private var stateDuration = 0f
    private var runLeft = 0f
    private var turnTimer = 0f
    private var targetHeading = 0f
    private var targetSpeed = 0f
    private var pauseHeading = 0f
    private var fleeCooldownLeft = 0f
    private var hideCooldownLeft = 0f
    private var coverCooldownLeft = 0f
    private var appearTime = 0f
    private var hideTx = 0f
    private var hideTy = 0f
    private var hideCoverIdx = -1
    private var underIdx = -1
    private var underTx = 0f
    private var underTy = 0f
    private var underMoveLeft = 0f
    private var entering = false
    private var enteringTime = 0f
    private var peeked = false

    private val speedF: Float get() = cfg.speedFactor * (if (finale) cfg.finaleSpeedFactor else 1f)

    // ------------------------------------------------------------------ lekérdezések

    /** Fajtaváltás folyamatban van (a préda elbújik, és már új fajtaként tér vissza). */
    val switching: Boolean get() = pendingKind != null

    /** Melyik fajta háttere/témája látszódjon (a váltás az elrejtőzés alatt történik). */
    val themeKind: PreyKind
        get() = if (state == PreyState.AWAY || state == PreyState.WAIT) pendingKind ?: kind else kind

    /** Látszik-e maga a préda? (Takarás alatt nem: ott csak a dudor látszik.) */
    val visible: Boolean
        get() = state != PreyState.WAIT && state != PreyState.AWAY && state != PreyState.UNDER

    /** Elkapható-e most? (Takarás alatt és kikukucskáláskor is.) */
    val catchable: Boolean
        get() = when (state) {
            PreyState.RUN, PreyState.PAUSE, PreyState.FLEE, PreyState.HIDING,
            PreyState.UNDER, PreyState.PEEK, PreyState.STALL, PreyState.CREEP -> true
            else -> false
        }

    /** Jelen van-e a képernyőn (kikukucskáló orr vagy elkapás utáni eltűnés nem számít). */
    val present: Boolean
        get() = when (state) {
            PreyState.WAIT, PreyState.AWAY, PreyState.CAUGHT -> false
            else -> true
        }

    /** Biztosan a képernyőn marad (nem tart a szél felé, nem kukucskál). */
    val staying: Boolean
        get() = when (state) {
            PreyState.WAIT, PreyState.AWAY, PreyState.CAUGHT, PreyState.PEEK -> false
            PreyState.HIDING -> hideCoverIdx >= 0
            else -> true
        }

    val held: Boolean get() = state == PreyState.HELD

    private val wiggling: Boolean get() = state == PreyState.STALL && stateTime >= wiggleStart && stateTime <= wiggleStart + wiggleLen

    /** Rajzolási eltolás (remegés megfogva, rezgés helyben mozgáskor), képpontban. */
    val drawDx: Float
        get() = when {
            state == PreyState.HELD -> sin(stateTime * 71f) * cfg.heldShake * fieldScale
            wiggling -> sin(stateTime * 43f) * 0.006f * fieldScale
            else -> 0f
        }
    val drawDy: Float
        get() = when {
            state == PreyState.HELD -> cos(stateTime * 83f + 1f) * cfg.heldShake * fieldScale
            wiggling -> cos(stateTime * 37f) * 0.004f * fieldScale
            else -> 0f
        }

    val bodyLengthPx: Float get() = cfg.bodyLength * fieldScale
    val visibleRadiusPx: Float get() = cfg.visibleRadius * fieldScale
    val hitRadiusPx: Float
        get() = cfg.hitRadius * fieldScale * (if (assist || finale) cfg.assistHitBoost else 1f)

    /** Az elkapás reakciójának előrehaladása 0..1. */
    val caughtProgress: Float
        get() = if (state == PreyState.CAUGHT) min(1f, stateTime / cfg.caughtDuration) else 0f

    /** Átlátszatlanság 0..1 (megjelenéskor finoman erősödik, elkapáskor halványul). */
    val alpha: Float
        get() = when (state) {
            PreyState.CAUGHT -> 1f - caughtProgress * caughtProgress
            PreyState.WAIT, PreyState.AWAY, PreyState.UNDER -> 0f
            else -> min(1f, appearTime / cfg.fadeInDuration)
        }

    /** Rajzolási méretszorzó: elkapáskor kis "összerezzenés", majd összezsugorodás. */
    val drawScale: Float
        get() {
            val p = caughtProgress
            return when {
                state == PreyState.CAUGHT -> 1f + 0.2f * sin(PI.toFloat() * p) - 0.6f * p * p
                state == PreyState.HELD -> 1f + (cfg.heldScale - 1f) * min(1f, stateTime / 0.12f)
                wiggling -> 1f + 0.08f * (0.5f + 0.5f * sin(stateTime * 2f * PI.toFloat() * 2.4f))
                else -> 1f
            }
        }

    /** A takarás, amely alatt a préda éppen mozog (ha van ilyen). */
    val underCover: Cover? get() = if (state == PreyState.UNDER) covers.getOrNull(underIdx) else null

    // ------------------------------------------------------------------ élet

    /** A játéktér méretének beállítása; először megjelenteti a prédát, később arányosan áthelyezi. */
    fun resize(w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        val first = fieldW <= 0f
        val ow = fieldW
        val oh = fieldH
        fieldW = w
        fieldH = h
        if (first) {
            hideCooldownLeft = rnd.range(cfg.hideFirstMin, cfg.hideFirstMax)
            coverCooldownLeft = rnd.range(cfg.coverCooldownMin * 0.5f, cfg.coverCooldownMax * 0.5f)
            if (coverSource == null) ownCovers = makeCovers()
            spawn(0f, 0f, false)
        } else {
            val fx = w / ow
            val fy = h / oh
            x *= fx; y *= fy
            caughtX *= fx; caughtY *= fy
            hideTx *= fx; hideTy *= fy
            underTx *= fx; underTy *= fy
            val ratio = min(w, h) / min(ow, oh)
            ownCovers = ownCovers.map { Cover(it.x * fx, it.y * fy, it.r * ratio, it.seed) }
            seekTx *= fx; seekTy *= fy
        }
    }

    /** Egyetlen időlépés. Tipikusan néhány tíz ezredmásodperc; a [GameSession] gondoskodik róla. */
    fun update(dt: Float) {
        if (fieldW <= 0f || dt <= 0f) return
        stateTime += dt
        appearTime += dt
        tailPhase += dt * (4f + 6f * speed / max(1f, fieldScale))
        fleeCooldownLeft = max(0f, fleeCooldownLeft - dt)
        if (state == PreyState.RUN || state == PreyState.PAUSE || state == PreyState.FLEE) {
            hideCooldownLeft -= dt
            coverCooldownLeft -= dt
        }
        when (state) {
            PreyState.RUN -> updateRun(dt)
            PreyState.PAUSE -> updatePause(dt)
            PreyState.FLEE -> updateFlee(dt)
            PreyState.HIDING -> updateHiding(dt)
            PreyState.UNDER -> updateUnder(dt)
            PreyState.PEEK -> if (finale || stateTime >= stateDuration) endPeek()
            PreyState.STALL -> updateStall(dt)
            PreyState.CREEP -> updateCreep(dt)
            PreyState.HELD -> speed = 0f
            PreyState.AWAY -> if (stateTime >= stateDuration) reenter()
            PreyState.CAUGHT -> {
                speed = 0f
                if (stateTime >= cfg.caughtDuration) {
                    setState(PreyState.WAIT)
                    stateDuration = rnd.range(cfg.waitMin, cfg.waitMax)
                }
            }
            PreyState.WAIT -> if (stateTime >= stateDuration) spawn(caughtX, caughtY, true)
        }
    }

    /** Egy érintés (képernyőkoordináta). Csak az újonnan letett ujjakat kell ide küldeni. */
    fun onTouch(tx: Float, ty: Float): TouchResult {
        if (!catchable) return TouchResult.IGNORED
        val d = hypot(tx - x, ty - y)
        if (d <= hitRadiusPx) {
            if (style == PlayStyle.TV) {
                // Cica-TV: a préda nem kapható el, az érintés próbálkozás; a préda elszalad.
                if (state == PreyState.RUN || state == PreyState.PAUSE || state == PreyState.UNDER || state == PreyState.PEEK) {
                    if (state == PreyState.PEEK) duck() else beginFlee(tx, ty)
                    return TouchResult.FLEE
                }
                return TouchResult.MISS
            }
            if (style == PlayStyle.HIDE) grab() else catchNow()
            return TouchResult.HIT
        }
        if (d > cfg.fleeTriggerRadius * fieldScale) return TouchResult.IGNORED
        // Közeli mellényúlás: csak nyugodt állapotban, védett időn kívül, részben véletlenül reagál.
        val canFlee = !finale && fleeCooldownLeft <= 0f &&
            (state == PreyState.RUN || state == PreyState.PAUSE || state == PreyState.UNDER || state == PreyState.PEEK ||
                state == PreyState.STALL || state == PreyState.CREEP)
        val chance = cfg.fleeChance * (if (assist) cfg.assistFleeFactor else 1f)
        if (canFlee && rnd.nextFloat() < chance) {
            when (state) {
                PreyState.PEEK -> duck()
                PreyState.UNDER -> {
                    coverCooldownLeft = rnd.range(cfg.coverCooldownMin, cfg.coverCooldownMax)
                    beginFlee(tx, ty)
                }
                else -> beginFlee(tx, ty)
            }
            return TouchResult.FLEE
        }
        return TouchResult.MISS
    }

    /**
     * Fajtaváltás kérése: a préda elbújik (szélre fut / takarás alá megy), és új fajtaként,
     * új háttérrel és takarásokkal tér vissza.
     */
    fun requestKind(k: PreyKind) {
        if (k == kind && pendingKind == null) return
        pendingKind = k
        when (state) {
            PreyState.RUN, PreyState.PAUSE, PreyState.FLEE, PreyState.STALL, PreyState.CREEP ->
                if (!finale && canLeave()) beginHidingEdge()
            PreyState.PEEK -> duck()
            else -> {} // UNDER / HIDING / AWAY / WAIT / CAUGHT: a váltás magától megtörténik
        }
    }

    /** Meglepetés unalom ellen: a préda kiszalad a szélre, és kikukucskálva tér vissza. */
    fun provoke() {
        if (!finale && pendingKind == null && canLeave() &&
            (state == PreyState.RUN || state == PreyState.PAUSE || state == PreyState.STALL || state == PreyState.CREEP)
        ) {
            beginHidingEdge()
        }
    }

    /** Ha a képernyő kiürülne, a préda azonnal visszatér. */
    fun forceAppear() {
        if (state == PreyState.WAIT || state == PreyState.AWAY) spawn(caughtX, caughtY, state == PreyState.WAIT)
    }

    /**
     * Bújócska: a megfogott préda elengedése. Menekülni próbál a legközelebbi rejtekhely felé.
     * @return igaz, ha a préda meg volt fogva.
     */
    fun release(): Boolean {
        if (state != PreyState.HELD) return false
        val c = covers.getOrNull(if (covers.isEmpty()) -1 else nearestCover())
        if (c != null) beginFlee(2f * x - c.x, 2f * y - c.y) else beginFlee(fieldW / 2f, fieldH / 2f)
        return true
    }

    /** A játékidő lejárt: lassabb, nem menekülő préda, hogy a játék sikeres elkapással végződhessen. */
    fun startFinale() {
        if (finale) return
        finale = true
        assist = true
        pendingKind = null
        when (state) {
            PreyState.UNDER -> endUnder()
            PreyState.PEEK -> endPeek()
            else -> {}
        }
    }

    // ------------------------------------------------------------------ állapotbelépések
    // (publikusak, mert a tesztek is használják őket)

    /** A préda áthelyezése (pl. tesztekhez). */
    fun placeAt(px: Float, py: Float) {
        x = px; y = py
    }

    /** Bújócska: állás 1-3 mp-ig; közben néha helyben mozog és lüktet. */
    fun beginStall(duration: Float = rnd.range(cfg.seekWaitMin, cfg.seekWaitMax) * (if (finale) 1.4f else 1f)) {
        setState(PreyState.STALL)
        stateDuration = duration
        wiggleLen = rnd.range(0.5f, 1.1f)
        wiggleStart = if (rnd.nextFloat() < cfg.wiggleChance) rnd.range(0.1f, max(0.1f, duration - 0.4f)) else -10f
    }

    fun beginPause(duration: Float = rnd.range(cfg.pauseMin, cfg.pauseMax) * (if (finale) 1.5f else 1f)) {
        setState(PreyState.PAUSE)
        stateDuration = duration
        pauseHeading = normAngle(heading + rnd.range(-1.5f, 1.5f))
    }

    /**
     * Futás kezdése. [burst] = hirtelen megindulás nagy kezdősebességgel.
     * [newHeading] megadásával a préda azonnal abba az irányba néz.
     */
    fun beginRun(burst: Boolean, newHeading: Float? = null) {
        setState(PreyState.RUN)
        if (newHeading != null) heading = normAngle(newHeading)
        targetHeading = heading
        val s = fieldScale * speedF
        runLeft = rnd.range(cfg.runMin, cfg.runMax)
        turnTimer = rnd.range(cfg.retargetMin, cfg.retargetMax)
        targetSpeed = s * rnd.range(cfg.walkSpeedMin, cfg.walkSpeedMax)
        if (burst) {
            speed = s * cfg.burstSpeed
            dashCount++
        } else {
            speed = max(speed, targetSpeed * 0.5f)
        }
    }

    // ------------------------------------------------------------------ állapotok

    private fun setState(s: PreyState) {
        state = s
        stateTime = 0f
        stateSerial++
    }

    private fun updateRun(dt: Float) {
        val s = fieldScale * speedF
        turnTimer -= dt
        if (turnTimer <= 0f) retarget()
        if (entering) {
            enteringTime += dt
            if (insideInner() || enteringTime > 6f) {
                entering = false
                peeked = false
            }
        } else {
            edgeSteer()
        }
        steer(targetHeading, cfg.turnRate * dt)
        approachSpeed(targetSpeed, cfg.accel * s * dt)
        move(dt)
        if (!entering) clampToField()
        if (!entering) {
            runLeft -= dt
            if (runLeft <= 0f) endRun()
        }
    }

    private fun endRun() {
        if (style == PlayStyle.HIDE) {
            beginStall()
            return
        }
        if (!finale) {
            if (coverCooldownLeft <= 0f && covers.isNotEmpty() && rnd.nextFloat() < cfg.coverChance) {
                beginHidingCover(nearestCover())
                return
            }
            if (hideCooldownLeft <= 0f && rnd.nextFloat() < cfg.hideChance) {
                beginHidingEdge()
                return
            }
        }
        beginPause()
    }

    private fun updatePause(dt: Float) {
        steer(pauseHeading, cfg.turnRate * 0.5f * dt)
        speed = max(0f, speed - cfg.brake * fieldScale * speedF * dt)
        move(dt)
        clampToField()
        if (stateTime >= stateDuration) beginRun(burst = true, newHeading = pauseHeading)
    }

    private fun updateFlee(dt: Float) {
        val s = fieldScale * speedF
        edgeSteer()
        steer(targetHeading, cfg.fleeTurnRate * dt)
        approachSpeed(cfg.fleeSpeed * s, cfg.accel * 4f * s * dt)
        move(dt)
        clampToField()
        if (stateTime >= stateDuration) {
            fleeCooldownLeft = cfg.fleeCooldown
            if (style == PlayStyle.HIDE) {
                if (!finale && covers.isNotEmpty()) beginHidingCover(nearestCover()) else beginStall()
            } else if (rnd.nextFloat() < cfg.freezeAfterFleeChance) beginPause() else beginRun(burst = false)
        }
    }

    private fun updateHiding(dt: Float) {
        val s = fieldScale * speedF
        val c = covers.getOrNull(hideCoverIdx)
        if (c != null) {
            val dist = hypot(c.x - x, c.y - y)
            targetHeading = atan2(c.y - y, c.x - x)
            steer(targetHeading, cfg.turnRate * 1.5f * dt)
            // A célhoz közeledve lassul, hogy ne körözzön a takarás körül.
            approachSpeed(min(cfg.hideSpeed * s, 0.05f * s + dist * 2.5f), cfg.accel * s * dt)
            move(dt)
            if (dist < c.r * 0.5f || stateTime >= cfg.hideMaxDuration) beginUnder(hideCoverIdx)
        } else {
            targetHeading = atan2(hideTy - y, hideTx - x)
            steer(targetHeading, cfg.turnRate * 1.5f * dt)
            approachSpeed(cfg.hideSpeed * s, cfg.accel * s * dt)
            move(dt)
            if (offscreen() || stateTime >= cfg.hideMaxDuration) {
                setState(PreyState.AWAY)
                stateDuration = rnd.range(cfg.awayMin, cfg.awayMax) * (if (finale) 0.3f else 1f)
                speed = 0f
            }
        }
    }

    private fun updateStall(dt: Float) {
        speed = max(0f, speed - cfg.brake * fieldScale * speedF * dt)
        if (speed > 0f) {
            move(dt)
            clampToField()
        }
        if (stateTime < stateDuration) return
        if (rnd.nextFloat() < cfg.seekRunChance) {
            // Néha folyamatos, véletlen mozgásra vált.
            beginRun(burst = false)
            runLeft = rnd.range(cfg.seekRunMin, cfg.seekRunMax)
        } else {
            beginCreep()
        }
    }

    private fun beginCreep() {
        val cs = covers
        if (finale || cs.isEmpty()) {
            seekCoverIdx = -1
            val m = cfg.edgeMargin * fieldScale
            seekTx = rnd.range(m, max(m, fieldW - m))
            seekTy = rnd.range(m, max(m, fieldH - m))
        } else {
            var idx = rnd.nextInt(cs.size)
            if (cs.size > 1 && idx == seekCoverIdx) idx = (idx + 1) % cs.size
            seekCoverIdx = idx
            seekTx = cs[idx].x
            seekTy = cs[idx].y
        }
        setState(PreyState.CREEP)
        stateDuration = rnd.range(cfg.seekMoveMin, cfg.seekMoveMax)
        wobbleLeft = 0f
    }

    /** Rövid haladás a rejtekhely felé, kanyargós (véletlen irányeltérésű) úton. */
    private fun updateCreep(dt: Float) {
        val s = fieldScale * speedF
        wobbleLeft -= dt
        if (wobbleLeft <= 0f) {
            wobble = rnd.range(-cfg.seekWobble, cfg.seekWobble)
            wobbleLeft = rnd.range(0.15f, 0.4f)
        }
        val dist = hypot(seekTx - x, seekTy - y)
        val calm = min(1f, dist / (0.25f * fieldScale))
        targetHeading = normAngle(atan2(seekTy - y, seekTx - x) + wobble * calm)
        steer(targetHeading, cfg.turnRate * 2f * dt)
        approachSpeed(cfg.seekSpeed * s, cfg.accel * s * dt)
        move(dt)
        clampToField()
        val c = covers.getOrNull(seekCoverIdx)
        if (c != null && !finale && dist < c.r * 0.5f) {
            beginUnder(seekCoverIdx)
        } else if (c == null && dist < 0.05f * fieldScale) {
            beginStall()
        } else if (stateTime >= stateDuration) {
            beginStall()
        }
    }

    private fun beginUnder(idx: Int) {
        setState(PreyState.UNDER)
        underIdx = idx
        speed = 0f
        stateDuration = rnd.range(cfg.underMin, cfg.underMax)
        underMoveLeft = 0f
    }

    /** Takarás alatt: lassan, többször irányt váltva mozog (a dudor "matat"). */
    private fun updateUnder(dt: Float) {
        val c = covers.getOrNull(underIdx)
        if (c == null || finale || stateTime >= stateDuration || pendingKind != null) {
            endUnder()
            return
        }
        underMoveLeft -= dt
        if (underMoveLeft <= 0f) {
            val ang = rnd.range(-PI.toFloat(), PI.toFloat())
            val rad = rnd.range(0f, c.r * 0.55f)
            underTx = c.x + cos(ang) * rad
            underTy = c.y + sin(ang) * rad
            underMoveLeft = rnd.range(0.4f, 1.1f)
        }
        val dir = atan2(underTy - y, underTx - x)
        val step = min(hypot(underTx - x, underTy - y), 0.14f * fieldScale * speedF * dt)
        x += cos(dir) * step
        y += sin(dir) * step
        heading = dir
    }

    private fun endUnder() {
        coverCooldownLeft = rnd.range(cfg.coverCooldownMin, cfg.coverCooldownMax)
        if (pendingKind != null) {
            beginHidingEdge()
        } else if (style == PlayStyle.HIDE) {
            seekCoverIdx = underIdx
            beginStall()
        } else {
            // Váratlan kiugrás a takarásból.
            beginRun(burst = true, newHeading = rnd.range(-PI.toFloat(), PI.toFloat()))
        }
    }

    private fun beginFlee(tx: Float, ty: Float) {
        setState(PreyState.FLEE)
        stateDuration = rnd.range(cfg.fleeMin, cfg.fleeMax)
        targetHeading = normAngle(atan2(y - ty, x - tx) + rnd.range(-0.35f, 0.35f))
        speed = max(speed, cfg.fleeSpeed * fieldScale * speedF * 0.7f)
        dashCount++
    }

    private fun beginHidingCover(idx: Int) {
        hideCoverIdx = idx
        setState(PreyState.HIDING)
    }

    private fun nearestCover(): Int {
        var best = 0
        var bestD = Float.MAX_VALUE
        covers.forEachIndexed { i, c ->
            val d = hypot(c.x - x, c.y - y)
            if (d < bestD) {
                bestD = d; best = i
            }
        }
        return best
    }

    private fun beginHidingEdge() {
        // A legközelebbi képernyőszél felé fut, és azon túl tűnik el.
        hideCoverIdx = -1
        val out = cfg.bodyLength * fieldScale * 1.5f
        val dl = x
        val dr = fieldW - x
        val dtp = y
        val db = fieldH - y
        val m = min(min(dl, dr), min(dtp, db))
        when (m) {
            dl -> { hideTx = -out; hideTy = y }
            dr -> { hideTx = fieldW + out; hideTy = y }
            dtp -> { hideTx = x; hideTy = -out }
            else -> { hideTx = x; hideTy = fieldH + out }
        }
        setState(PreyState.HIDING)
    }

    /** Visszatérés egy szélről (kikukucskálással vagy közvetlenül), esetleg új fajtaként. */
    private fun reenter() {
        applyPending()
        val s = fieldScale
        val len = cfg.bodyLength * s
        val peek = !finale && !peeked && rnd.nextFloat() < cfg.peekChance
        val off = if (peek) 0.15f * len else len * 1.2f // kukucskáláskor csak az orra lóg be
        when (rnd.nextInt(4)) {
            0 -> { x = -off; y = rnd.range(0.2f * fieldH, 0.8f * fieldH) }
            1 -> { x = fieldW + off; y = rnd.range(0.2f * fieldH, 0.8f * fieldH) }
            2 -> { y = -off; x = rnd.range(0.2f * fieldW, 0.8f * fieldW) }
            else -> { y = fieldH + off; x = rnd.range(0.2f * fieldW, 0.8f * fieldW) }
        }
        val ax = rnd.range(0.3f * fieldW, 0.7f * fieldW)
        val ay = rnd.range(0.3f * fieldH, 0.7f * fieldH)
        hideCooldownLeft = rnd.range(cfg.hideCooldownMin, cfg.hideCooldownMax)
        appearTime = cfg.fadeInDuration // a képen kívül már teljesen "látszik"
        speed = 0f
        entering = true
        enteringTime = 0f
        val h = atan2(ay - y, ax - x)
        if (peek) {
            peeked = true
            heading = h
            setState(PreyState.PEEK)
            stateDuration = rnd.range(cfg.peekMin, cfg.peekMax)
        } else {
            beginRun(burst = false, newHeading = h)
        }
    }

    /** A kikukucskálás vége: bevágtat, vagy gyorsan visszahúzódik. */
    private fun endPeek() {
        if (!finale && rnd.nextFloat() < cfg.peekRetreatChance && canLeave()) duck() else beginRun(burst = true, newHeading = heading)
    }

    private fun duck() {
        if (!canLeave()) {
            beginRun(burst = true, newHeading = heading)
            return
        }
        setState(PreyState.AWAY)
        stateDuration = rnd.range(0.8f, 2.0f)
        speed = 0f
    }

    private fun applyPending() {
        val k = pendingKind ?: return
        pendingKind = null
        kind = k
        cfg = tuned(base.forKind(k).sized(sizeScale), k)
        if (coverSource == null) ownCovers = makeCovers()
        peeked = false
    }

    private fun catchNow() {
        caughtX = x
        caughtY = y
        speed = 0f
        entering = false
        peeked = false
        setState(PreyState.CAUGHT)
    }

    private fun grab() {
        caughtX = x
        caughtY = y
        speed = 0f
        entering = false
        peeked = false
        setState(PreyState.HELD)
    }

    /** Megjelenés egy új helyen, lehetőleg messze az [avoidX],[avoidY] ponttól. */
    private fun spawn(avoidX: Float, avoidY: Float, hasAvoid: Boolean) {
        applyPending()
        val s = fieldScale
        val m = min(cfg.edgeMargin + cfg.bodyLength, 0.45f) * s
        val minDist = cfg.respawnMinDistance * s
        var bestX = fieldW / 2f
        var bestY = fieldH / 2f
        var bestD = -1f
        // Az első elég messzi mintát használjuk; ha egy sem az, a legtávolabbit.
        for (i in 0 until 12) {
            val px = rnd.range(m, fieldW - m)
            val py = rnd.range(m, fieldH - m)
            val d = if (hasAvoid) hypot(px - avoidX, py - avoidY) else Float.MAX_VALUE
            if (d > bestD) {
                bestD = d; bestX = px; bestY = py
            }
            if (d >= minDist) break
        }
        x = bestX
        y = bestY
        heading = rnd.range(-PI.toFloat(), PI.toFloat())
        speed = 0f
        entering = false
        appearTime = 0f
        if (style == PlayStyle.HIDE) beginStall() else beginPause()
    }

    private fun makeCovers(): List<Cover> =
        makeCoverList(cfg.coverCount, cfg.coverRadius * fieldScale, fieldW, fieldH, rnd, varied = false)

    // ------------------------------------------------------------------ mozgás

    private fun retarget() {
        val s = fieldScale * speedF
        val amp = if (rnd.nextFloat() < cfg.bigTurnChance) cfg.bigTurn else cfg.smallTurn
        targetHeading = normAngle(heading + rnd.range(-amp, amp))
        targetSpeed = s * rnd.range(cfg.walkSpeedMin, cfg.walkSpeedMax)
        turnTimer = rnd.range(cfg.retargetMin, cfg.retargetMax)
    }

    /** A széléhez közel, kifelé tartó préda a képernyő közepe felé fordul. */
    private fun edgeSteer() {
        val m = cfg.edgeMargin * fieldScale
        val vx = cos(heading)
        val vy = sin(heading)
        val near = (x < m && vx < 0.2f) || (x > fieldW - m && vx > -0.2f) ||
            (y < m && vy < 0.2f) || (y > fieldH - m && vy > -0.2f)
        if (near) {
            targetHeading = normAngle(atan2(fieldH / 2f - y, fieldW / 2f - x) + rnd.range(-0.5f, 0.5f))
        }
    }

    private fun insideInner(): Boolean {
        val m = cfg.edgeMargin * fieldScale * 0.5f
        return x in m..(fieldW - m) && y in m..(fieldH - m)
    }

    private fun offscreen(): Boolean {
        val off = cfg.bodyLength * fieldScale * 1.1f
        return x < -off || x > fieldW + off || y < -off || y > fieldH + off
    }

    private fun clampToField() {
        val pad = cfg.bodyLength * fieldScale * 0.3f
        x = x.coerceIn(pad, max(pad, fieldW - pad))
        y = y.coerceIn(pad, max(pad, fieldH - pad))
    }

    private fun steer(target: Float, maxDelta: Float) {
        val d = normAngle(target - heading)
        heading = normAngle(heading + d.coerceIn(-maxDelta, maxDelta))
    }

    private fun approachSpeed(target: Float, maxDelta: Float) {
        val d = target - speed
        speed += d.coerceIn(-maxDelta, maxDelta)
    }

    /** Ugráló mozgás: a sebesség a levegőben töltött szakaszra összpontosul (átlaga változatlan). */
    private fun hopFactor(dt: Float): Float {
        if (cfg.hopPeriod <= 0f) return 1f
        if (speed < 0.03f * fieldScale) {
            hop = 0f
            return 1f
        }
        hopPhase += dt / cfg.hopPeriod
        val frac = hopPhase - floor(hopPhase)
        val air = cfg.hopAirFraction
        return if (frac < air) {
            val sh = sin(PI.toFloat() * frac / air)
            hop = sh
            sh * PI.toFloat() / (2f * air)
        } else {
            hop = 0f
            0f
        }
    }

    private fun move(dt: Float) {
        val f = hopFactor(dt)
        x += cos(heading) * speed * f * dt
        y += sin(heading) * speed * f * dt
        // Egy teljes lépésciklus a törzshossz ~0,6-szorosa.
        gaitPhase += (2f * PI.toFloat()) * speed * dt / (0.6f * cfg.bodyLength * fieldScale)
    }
}

private fun Random.range(a: Float, b: Float): Float = if (b <= a) a else a + nextFloat() * (b - a)

private fun normAngle(a: Float): Float {
    val twoPi = 2f * PI.toFloat()
    var r = a
    while (r > PI.toFloat()) r -= twoPi
    while (r < -PI.toFloat()) r += twoPi
    return r
}


/** Takarások (levélkupac / tavirózsalevél) véletlen, egymást nem fedő elhelyezése. */
fun makeCoverList(count: Int, baseR: Float, fieldW: Float, fieldH: Float, rnd: Random, varied: Boolean): List<Cover> {
    val list = ArrayList<Cover>()
    repeat(count) { i ->
        val r = if (varied) baseR * (1f + 0.35f * i) else baseR
        val m = r * 1.3f
        var px = fieldW / 2f
        var py = fieldH / 2f
        for (t in 0 until 30) {
            px = rnd.range(m, max(m, fieldW - m))
            py = rnd.range(m, max(m, fieldH - m))
            if (list.all { hypot(px - it.x, py - it.y) >= 1.1f * (r + it.r) }) break
        }
        list += Cover(px, py, r, rnd.nextInt())
    }
    return list
}
