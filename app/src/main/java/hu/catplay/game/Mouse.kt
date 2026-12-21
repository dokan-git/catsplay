package hu.catplay.game

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Az egér állapotai:
 *  RUN     – mozgás (változó irány és sebesség)
 *  PAUSE   – rövid megállás, utána hirtelen megindulás
 *  FLEE    – menekülés egy közeli, sikertelen érintés elől
 *  CAUGHT  – elkapás utáni rövid vizuális reakció
 *  WAIT    – elkapás után láthatatlan szünet, majd új helyen jelenik meg
 *  HIDING  – a legközelebbi képernyőszél felé fut, hogy eltűnjön
 *  AWAY    – a képernyőn kívül rejtőzik, később visszatér
 */
enum class MouseState { RUN, PAUSE, FLEE, CAUGHT, WAIT, HIDING, AWAY }

/** Egy érintés hatása az egérre. */
enum class TouchResult {
    /** Elkapás. */
    HIT,
    /** Közeli mellényúlás, az egér menekülni kezdett. */
    FLEE,
    /** Közeli mellényúlás, de az egér nem reagált (véletlen vagy védett időszak). */
    MISS,
    /** Messze volt, vagy az egér éppen nem elkapható. */
    IGNORED,
}

/**
 * Az egér mozgása és állapotgépe. Nem függ az Androidtól; a megjelenítés csak olvassa.
 * Minden mozgás időalapú (dt másodpercben), a véletlen pedig injektálható (tesztelhetőség).
 */
class Mouse(private val cfg: GameConfig, private val rnd: Random = Random.Default) {

    var fieldW = 0f; private set
    var fieldH = 0f; private set
    val fieldScale: Float get() = min(fieldW, fieldH)

    var x = 0f; private set
    var y = 0f; private set
    var heading = 0f; private set
    var speed = 0f; private set
    var state = MouseState.WAIT; private set
    var stateTime = 0f; private set

    /** Animációs fázisok a megjelenítéshez (láb- és farokmozgás). */
    var gaitPhase = 0f; private set
    var tailPhase = 0f; private set

    var caughtX = 0f; private set
    var caughtY = 0f; private set

    private var stateDuration = 0f
    private var runLeft = 0f
    private var turnTimer = 0f
    private var targetHeading = 0f
    private var targetSpeed = 0f
    private var pauseHeading = 0f
    private var fleeCooldownLeft = 0f
    private var hideCooldownLeft = 0f
    private var appearTime = 0f
    private var hideTx = 0f
    private var hideTy = 0f
    private var entering = false
    private var enteringTime = 0f

    // ------------------------------------------------------------------ lekérdezések

    /** Látható-e (a képernyőn van, vagy éppen elkapják)? */
    val visible: Boolean get() = state != MouseState.WAIT && state != MouseState.AWAY

    /** Elkapható-e most? */
    val catchable: Boolean
        get() = when (state) {
            MouseState.RUN, MouseState.PAUSE, MouseState.FLEE, MouseState.HIDING -> true
            else -> false
        }

    val hitRadiusPx: Float get() = cfg.hitRadius * fieldScale
    val visibleRadiusPx: Float get() = cfg.visibleRadius * fieldScale

    /** Az elkapás reakciójának előrehaladása 0..1. */
    val caughtProgress: Float
        get() = if (state == MouseState.CAUGHT) min(1f, stateTime / cfg.caughtDuration) else 0f

    /** Átlátszatlanság 0..1 (megjelenéskor finoman erősödik, elkapáskor halványul). */
    val alpha: Float
        get() = when (state) {
            MouseState.CAUGHT -> 1f - caughtProgress * caughtProgress
            MouseState.WAIT, MouseState.AWAY -> 0f
            else -> min(1f, appearTime / cfg.fadeInDuration)
        }

    /** Rajzolási méretszorzó: elkapáskor kis "összerezzenés", majd összezsugorodás. */
    val drawScale: Float
        get() {
            val p = caughtProgress
            return if (state == MouseState.CAUGHT) 1f + 0.2f * sin(PI.toFloat() * p) - 0.6f * p * p else 1f
        }

    // ------------------------------------------------------------------ élet

    /** A játéktér méretének beállítása; először megjelenteti az egeret, később arányosan áthelyezi. */
    fun resize(w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        val first = fieldW <= 0f
        val ow = fieldW
        val oh = fieldH
        fieldW = w
        fieldH = h
        if (first) {
            hideCooldownLeft = rnd.range(cfg.hideFirstMin, cfg.hideFirstMax)
            spawn(0f, 0f, false)
        } else {
            val fx = w / ow
            val fy = h / oh
            x *= fx; y *= fy
            caughtX *= fx; caughtY *= fy
            hideTx *= fx; hideTy *= fy
        }
    }

    /** Egyetlen időlépés. Tipikusan néhány tíz ezredmásodperc; a [GameSession] gondoskodik róla. */
    fun update(dt: Float) {
        if (fieldW <= 0f || dt <= 0f) return
        stateTime += dt
        appearTime += dt
        tailPhase += dt * (4f + 6f * speed / max(1f, fieldScale))
        fleeCooldownLeft = max(0f, fleeCooldownLeft - dt)
        if (state == MouseState.RUN || state == MouseState.PAUSE || state == MouseState.FLEE) {
            hideCooldownLeft -= dt
        }
        when (state) {
            MouseState.RUN -> updateRun(dt)
            MouseState.PAUSE -> updatePause(dt)
            MouseState.FLEE -> updateFlee(dt)
            MouseState.HIDING -> updateHiding(dt)
            MouseState.AWAY -> if (stateTime >= stateDuration) reenter()
            MouseState.CAUGHT -> {
                speed = 0f
                if (stateTime >= cfg.caughtDuration) {
                    setState(MouseState.WAIT)
                    stateDuration = rnd.range(cfg.waitMin, cfg.waitMax)
                }
            }
            MouseState.WAIT -> if (stateTime >= stateDuration) spawn(caughtX, caughtY, true)
        }
    }

    /** Egy érintés (képernyőkoordináta). Csak az újonnan letett ujjakat kell ide küldeni. */
    fun onTouch(tx: Float, ty: Float): TouchResult {
        if (!catchable) return TouchResult.IGNORED
        val d = hypot(tx - x, ty - y)
        if (d <= hitRadiusPx) {
            catchNow()
            return TouchResult.HIT
        }
        if (d > cfg.fleeTriggerRadius * fieldScale) return TouchResult.IGNORED
        // Közeli mellényúlás: csak futás/megállás közben, védett időn kívül, részben véletlenül menekül.
        val canFlee = (state == MouseState.RUN || state == MouseState.PAUSE) && fleeCooldownLeft <= 0f
        if (canFlee && rnd.nextFloat() < cfg.fleeChance) {
            beginFlee(tx, ty)
            return TouchResult.FLEE
        }
        return TouchResult.MISS
    }

    // ------------------------------------------------------------------ állapotbelépések
    // (publikusak, mert a tesztek is használják őket)

    /** Az egér áthelyezése (pl. tesztekhez). */
    fun placeAt(px: Float, py: Float) {
        x = px; y = py
    }

    fun beginPause(duration: Float = rnd.range(cfg.pauseMin, cfg.pauseMax)) {
        setState(MouseState.PAUSE)
        stateDuration = duration
        pauseHeading = normAngle(heading + rnd.range(-1.5f, 1.5f))
    }

    /**
     * Futás kezdése. [burst] = hirtelen megindulás nagy kezdősebességgel.
     * [newHeading] megadásával az egér azonnal abba az irányba néz.
     */
    fun beginRun(burst: Boolean, newHeading: Float? = null) {
        setState(MouseState.RUN)
        if (newHeading != null) heading = normAngle(newHeading)
        targetHeading = heading
        val s = fieldScale * cfg.speedFactor
        runLeft = rnd.range(cfg.runMin, cfg.runMax)
        turnTimer = rnd.range(cfg.retargetMin, cfg.retargetMax)
        targetSpeed = s * rnd.range(cfg.walkSpeedMin, cfg.walkSpeedMax)
        speed = if (burst) s * cfg.burstSpeed else max(speed, targetSpeed * 0.5f)
    }

    // ------------------------------------------------------------------ állapotok

    private fun setState(s: MouseState) {
        state = s
        stateTime = 0f
    }

    private fun updateRun(dt: Float) {
        val s = fieldScale * cfg.speedFactor
        turnTimer -= dt
        if (turnTimer <= 0f) retarget()
        if (entering) {
            enteringTime += dt
            if (insideInner() || enteringTime > 6f) entering = false
        } else {
            edgeSteer()
        }
        steer(targetHeading, cfg.turnRate * dt)
        approachSpeed(targetSpeed, cfg.accel * s * dt)
        move(dt)
        if (!entering) clampToField()
        if (!entering) {
            runLeft -= dt
            if (runLeft <= 0f) {
                if (hideCooldownLeft <= 0f && rnd.nextFloat() < cfg.hideChance) beginHiding() else beginPause()
            }
        }
    }

    private fun updatePause(dt: Float) {
        steer(pauseHeading, cfg.turnRate * 0.5f * dt)
        speed = max(0f, speed - cfg.brake * fieldScale * cfg.speedFactor * dt)
        move(dt)
        clampToField()
        if (stateTime >= stateDuration) beginRun(burst = true, newHeading = pauseHeading)
    }

    private fun updateFlee(dt: Float) {
        val s = fieldScale * cfg.speedFactor
        edgeSteer()
        steer(targetHeading, cfg.fleeTurnRate * dt)
        approachSpeed(cfg.fleeSpeed * s, cfg.accel * 4f * s * dt)
        move(dt)
        clampToField()
        if (stateTime >= stateDuration) {
            fleeCooldownLeft = cfg.fleeCooldown
            if (rnd.nextFloat() < cfg.freezeAfterFleeChance) beginPause() else beginRun(burst = false)
        }
    }

    private fun updateHiding(dt: Float) {
        val s = fieldScale * cfg.speedFactor
        targetHeading = atan2(hideTy - y, hideTx - x)
        steer(targetHeading, cfg.turnRate * 1.5f * dt)
        approachSpeed(cfg.hideSpeed * s, cfg.accel * s * dt)
        move(dt)
        if (offscreen() || stateTime >= cfg.hideMaxDuration) {
            setState(MouseState.AWAY)
            stateDuration = rnd.range(cfg.awayMin, cfg.awayMax)
            speed = 0f
        }
    }

    private fun beginFlee(tx: Float, ty: Float) {
        setState(MouseState.FLEE)
        stateDuration = rnd.range(cfg.fleeMin, cfg.fleeMax)
        targetHeading = normAngle(atan2(y - ty, x - tx) + rnd.range(-0.35f, 0.35f))
        speed = max(speed, cfg.fleeSpeed * fieldScale * cfg.speedFactor * 0.7f)
    }

    private fun beginHiding() {
        // A legközelebbi képernyőszél felé fut, és azon túl tűnik el.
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
        setState(MouseState.HIDING)
    }

    private fun reenter() {
        val off = cfg.bodyLength * fieldScale * 1.2f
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
        beginRun(burst = false, newHeading = atan2(ay - y, ax - x))
    }

    private fun catchNow() {
        caughtX = x
        caughtY = y
        speed = 0f
        entering = false
        setState(MouseState.CAUGHT)
    }

    /** Megjelenés egy új helyen, lehetőleg messze az [avoidX],[avoidY] ponttól. */
    private fun spawn(avoidX: Float, avoidY: Float, hasAvoid: Boolean) {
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
        beginPause()
    }

    // ------------------------------------------------------------------ mozgás

    private fun retarget() {
        val s = fieldScale * cfg.speedFactor
        val amp = if (rnd.nextFloat() < cfg.bigTurnChance) cfg.bigTurn else cfg.smallTurn
        targetHeading = normAngle(heading + rnd.range(-amp, amp))
        targetSpeed = s * rnd.range(cfg.walkSpeedMin, cfg.walkSpeedMax)
        turnTimer = rnd.range(cfg.retargetMin, cfg.retargetMax)
    }

    /** A széléhez közel, kifelé tartó egér a képernyő közepe felé fordul. */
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

    private fun move(dt: Float) {
        x += cos(heading) * speed * dt
        y += sin(heading) * speed * dt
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
