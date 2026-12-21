package hu.catplay.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** A mező 2000x1000 px, így a rövidebb oldal (s) 1000. */
private const val W = 2000f
private const val H = 1000f
private const val S = 1000f
private const val DT = 1f / 60f

private fun newMouse(cfg: GameConfig = GameConfig(), seed: Int = 1): Prey =
    Prey(cfg, Random(seed)).also { it.resize(W, H) }

private fun Prey.step(seconds: Float, dt: Float = DT) {
    var t = 0f
    while (t < seconds) {
        update(dt)
        t += dt
    }
}

/** Addig léptet, míg a feltétel igaz nem lesz (vagy el nem fogy az idő); igaz, ha teljesült. */
private fun Prey.stepUntil(maxSeconds: Float, cond: (Prey) -> Boolean): Boolean {
    var t = 0f
    while (t < maxSeconds) {
        if (cond(this)) return true
        update(DT)
        t += DT
    }
    return cond(this)
}

class PreyStateTest {

    @Test
    fun spawnsVisibleInsideFieldAndIsCatchable() {
        val m = newMouse()
        assertTrue(m.visible)
        assertTrue(m.catchable)
        assertTrue(m.x in 0f..W && m.y in 0f..H)
    }

    @Test
    fun runsVariablyPausesAndStaysInsideFieldWhenNotHiding() {
        val cfg = GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f)
        val m = newMouse(cfg)
        val states = mutableSetOf<PreyState>()
        var minSpeed = Float.MAX_VALUE
        var maxSpeed = 0f
        var headingChanges = 0
        var lastHeading = m.heading
        var distance = 0f
        var lx = m.x
        var ly = m.y
        var pausesStarted = 0
        var prev = m.state
        repeat(60 * 120) {
            m.update(DT)
            states += m.state
            assertTrue("x=${m.x}", m.x in 0f..W)
            assertTrue("y=${m.y}", m.y in 0f..H)
            if (m.state == PreyState.RUN) {
                minSpeed = minOf(minSpeed, m.speed)
                maxSpeed = maxOf(maxSpeed, m.speed)
            }
            if (abs(m.heading - lastHeading) > 0.002f) headingChanges++
            lastHeading = m.heading
            distance += hypot(m.x - lx, m.y - ly)
            lx = m.x; ly = m.y
            if (m.state == PreyState.PAUSE && prev != PreyState.PAUSE) pausesStarted++
            prev = m.state
        }
        assertTrue("RUN kell", PreyState.RUN in states)
        assertTrue("PAUSE kell", PreyState.PAUSE in states)
        assertTrue("sokszor megáll: $pausesStarted", pausesStarted >= 15)
        assertTrue("változó sebesség: $minSpeed..$maxSpeed", maxSpeed - minSpeed > 0.25f * S)
        assertTrue("sokszor változik az irány", headingChanges > 500)
        assertTrue("folyamatosan mozog (${distance}px)", distance > 20 * S)
    }

    @Test
    fun pauseEndsWithSuddenBurst() {
        val cfg = GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f)
        val m = newMouse(cfg)
        m.beginPause(0.5f)
        assertEquals(PreyState.PAUSE, m.state)
        m.step(0.3f)
        assertTrue("megálláskor lassul (${m.speed})", m.speed < 0.05f * S)
        assertTrue(m.stepUntil(2f) { it.state == PreyState.RUN })
        // A megindulás pillanatában a sebesség a normál futásnál nagyobb.
        assertEquals(cfg.burstSpeed * S, m.speed, 1f)
        assertTrue(m.speed > cfg.walkSpeedMax * S)
    }

    @Test
    fun hidesAtTheEdgeThenReturnsLater() {
        val cfg = GameConfig(
            hideChance = 1f, coverChance = 0f, peekChance = 0f, hideFirstMin = 0f, hideFirstMax = 0f,
            hideCooldownMin = 100f, hideCooldownMax = 100f, awayMin = 2f, awayMax = 2f,
        )
        val m = newMouse(cfg, seed = 3)
        assertTrue("rejtőzni indul", m.stepUntil(30f) { it.state == PreyState.HIDING })
        assertTrue("eltűnik", m.stepUntil(15f) { it.state == PreyState.AWAY })
        assertFalse(m.visible)
        // A képernyőn kívül van, és ott nem is kapható el.
        assertTrue(m.x < 0f || m.x > W || m.y < 0f || m.y > H)
        assertEquals(TouchResult.IGNORED, m.onTouch(m.x, m.y))
        // A beállított ~2 mp eltűnés után visszatér.
        var away = 0f
        while (m.state == PreyState.AWAY && away < 10f) {
            m.update(DT); away += DT
        }
        assertEquals(2f, away, 0.1f)
        assertEquals(PreyState.RUN, m.state)
        assertTrue(m.visible)
        // Végül beér a képernyőre.
        assertTrue(m.stepUntil(8f) { it.x in 0f..W && it.y in 0f..H })
    }

    @Test
    fun touchInsideHitRadiusCatches_andHitAreaIsLargerThanVisibleShape() {
        val m = newMouse()
        m.placeAt(1000f, 500f)
        assertTrue(m.hitRadiusPx > m.visibleRadiusPx)
        // A látható alakon kívül, de a találati sugáron belül is találat.
        val d = (m.visibleRadiusPx + m.hitRadiusPx) / 2f
        assertEquals(TouchResult.HIT, m.onTouch(1000f + d, 500f))
        assertEquals(PreyState.CAUGHT, m.state)
        assertFalse(m.catchable)
    }

    @Test
    fun touchJustOutsideHitRadiusIsNotACatch() {
        val m = newMouse(GameConfig(fleeChance = 0f))
        m.placeAt(1000f, 500f)
        assertEquals(TouchResult.MISS, m.onTouch(1000f + m.hitRadiusPx + 5f, 500f))
        assertTrue(m.catchable)
    }

    @Test
    fun farTouchIsIgnored() {
        val m = newMouse()
        m.placeAt(500f, 500f)
        assertEquals(TouchResult.IGNORED, m.onTouch(1500f, 500f))
        assertTrue(m.catchable)
    }

    @Test
    fun nearMissMakesMouseFleeAwayFromTouch() {
        val m = newMouse(GameConfig(fleeChance = 1f, hideChance = 0f, coverChance = 0f, peekChance = 0f))
        m.beginRun(burst = false, newHeading = 0f)
        m.placeAt(1000f, 500f)
        val touchX = 800f // 200 px = 0.2 s: a találati és a menekülési sugár között
        assertEquals(TouchResult.FLEE, m.onTouch(touchX, 500f))
        assertEquals(PreyState.FLEE, m.state)
        val before = hypot(m.x - touchX, m.y - 500f)
        m.step(0.4f)
        val after = hypot(m.x - touchX, m.y - 500f)
        assertTrue("távolodik: $before -> $after", after > before + 100f)
        assertTrue(m.x > 1000f)
        assertTrue("menekülés közben gyorsabb a futásnál", m.speed > GameConfig().walkSpeedMax * S)
    }

    @Test
    fun notEveryNearMissMakesTheMouseFlee() {
        var flees = 0
        var misses = 0
        for (seed in 0 until 400) {
            val m = newMouse(seed = seed)
            m.placeAt(1000f, 500f)
            when (m.onTouch(800f, 500f)) {
                TouchResult.FLEE -> flees++
                TouchResult.MISS -> misses++
                else -> {}
            }
        }
        val rate = flees / 400f
        assertTrue("flee arány $rate", rate in 0.5f..0.8f)
        assertTrue("van, amikor nem menekül", misses > 50)
    }

    @Test
    fun mouseIsCatchableWhileFleeing_andDuringCooldownAfterwards() {
        val cfg = GameConfig(fleeChance = 1f, hideChance = 0f, coverChance = 0f, peekChance = 0f)
        val m = newMouse(cfg)
        m.beginRun(burst = false, newHeading = 0f)
        m.placeAt(700f, 500f)
        assertEquals(TouchResult.FLEE, m.onTouch(500f, 500f))
        m.step(0.1f)
        // Menekülés közben közeli érintés nem vált ki újabb menekülést...
        assertEquals(TouchResult.MISS, m.onTouch(m.x - 200f, m.y))
        // ...és pontos érintéssel elkapható.
        assertEquals(TouchResult.HIT, m.onTouch(m.x, m.y))
    }

    @Test
    fun fleeCooldownProtectsAfterFleeAndThenExpires() {
        val cfg = GameConfig(fleeChance = 1f, hideChance = 0f, coverChance = 0f, peekChance = 0f)
        val m = newMouse(cfg)
        m.beginRun(burst = false, newHeading = 0f)
        m.placeAt(700f, 500f)
        assertEquals(TouchResult.FLEE, m.onTouch(500f, 500f))
        assertTrue(m.stepUntil(3f) { it.state != PreyState.FLEE })
        // Rögtön a menekülés után védett időszak: nincs újabb menekülés.
        assertEquals(TouchResult.MISS, m.onTouch(m.x - 200f, m.y))
        m.step(cfg.fleeCooldown + 0.1f)
        assertTrue(m.state == PreyState.RUN || m.state == PreyState.PAUSE)
        assertEquals(TouchResult.FLEE, m.onTouch(m.x - 200f, m.y))
    }

    @Test
    fun caughtMouseReactsDisappearsThenReappearsElsewhere() {
        val cfg = GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f)
        val m = newMouse(cfg)
        m.placeAt(500f, 500f)
        assertEquals(TouchResult.HIT, m.onTouch(500f, 500f))
        val seen = mutableListOf(m.state)
        var waitTime = 0f
        var alphaOk = true
        var lastAlpha = m.alpha
        val limit = 60 * 10
        var i = 0
        while (i++ < limit && !(m.visible && m.state != PreyState.CAUGHT)) {
            m.update(DT)
            if (seen.last() != m.state) seen += m.state
            if (m.state == PreyState.CAUGHT) {
                if (m.alpha > lastAlpha + 1e-4f) alphaOk = false
                lastAlpha = m.alpha
            }
            if (m.state == PreyState.WAIT) waitTime += DT
        }
        assertEquals(listOf(PreyState.CAUGHT, PreyState.WAIT, PreyState.PAUSE), seen)
        assertTrue("az elkapás alatt halványul, nem villog", alphaOk)
        assertTrue("kis szünet: $waitTime", waitTime in (cfg.waitMin - 0.05f)..(cfg.waitMax + 0.05f))
        assertTrue("másik helyen jelenik meg", hypot(m.x - 500f, m.y - 500f) >= cfg.respawnMinDistance * S - 1f)
        assertTrue(m.catchable)
        // Az új megjelenés finoman erősödik.
        assertTrue(m.alpha < 0.2f)
        m.step(cfg.fadeInDuration + 0.1f)
        assertEquals(1f, m.alpha, 0.001f)
    }

    @Test
    fun caughtMouseCannotBeCaughtAgainUntilItIsBack() {
        val m = newMouse()
        m.placeAt(500f, 500f)
        assertEquals(TouchResult.HIT, m.onTouch(500f, 500f))
        assertEquals(TouchResult.IGNORED, m.onTouch(500f, 500f))
        m.step(0.3f) // még CAUGHT
        assertEquals(TouchResult.IGNORED, m.onTouch(500f, 500f))
        m.stepUntil(5f) { it.state == PreyState.WAIT }
        assertEquals(TouchResult.IGNORED, m.onTouch(500f, 500f))
    }

    @Test
    fun movementIsTimeBasedNotFrameBased() {
        fun travelled(dt: Float): Float {
            val cfg = straightRunConfig()
            val m = newMouse(cfg)
            m.placeAt(200f, 500f)
            m.beginRun(burst = false, newHeading = 0f)
            val x0 = m.x
            m.step(2f, dt)
            return m.x - x0
        }
        val d30 = travelled(1f / 30f)
        val d60 = travelled(1f / 60f)
        val d144 = travelled(1f / 144f)
        assertTrue("megtett út: $d60", d60 > 400f)
        assertEquals(d60, d30, d60 * 0.03f)
        assertEquals(d60, d144, d60 * 0.03f)
    }

    @Test
    fun speedSettingScalesMovement() {
        fun travelled(speed: Speed): Float {
            val m = newMouse(straightRunConfig().copy(speedFactor = speed.factor))
            m.placeAt(100f, 500f)
            m.beginRun(burst = false, newHeading = 0f)
            val x0 = m.x
            m.step(1.5f)
            return m.x - x0
        }
        val slow = travelled(Speed.SLOW)
        val medium = travelled(Speed.MEDIUM)
        val fast = travelled(Speed.FAST)
        assertTrue("$slow < $medium < $fast", slow < medium && medium < fast)
        assertEquals(Speed.FAST.factor / Speed.MEDIUM.factor, fast / medium, 0.08f)
        assertEquals(Speed.SLOW.factor / Speed.MEDIUM.factor, slow / medium, 0.08f)
    }

    @Test
    fun resizeKeepsMouseProportionallyInsideNewField() {
        val m = newMouse(GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f))
        m.step(5f)
        m.resize(1000f, 2000f)
        assertTrue(m.x in 0f..1000f && m.y in 0f..2000f)
        m.step(20f)
        assertTrue(m.x in 0f..1000f && m.y in 0f..2000f)
    }

    @Test
    fun staysInsideOnVariousScreenSizes() {
        val sizes = listOf(
            2400f to 1080f, 1280f to 720f, 2560f to 1600f, 1920f to 1200f, 800f to 480f,
        )
        for ((w, h) in sizes) {
            val m = Prey(GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f), Random(7))
            m.resize(w, h)
            repeat(60 * 60) {
                m.update(DT)
                assertTrue("$w x $h: ${m.x},${m.y}", m.x in 0f..w && m.y in 0f..h)
            }
            assertTrue(m.hitRadiusPx > m.visibleRadiusPx)
        }
    }

    @Test
    fun differentSeedsGiveDifferentPaths() {
        val a = newMouse(seed = 1)
        val b = newMouse(seed = 2)
        a.step(10f); b.step(10f)
        assertNotEquals(a.x, b.x)
    }

    /** Állandó sebességű, irányváltás nélküli futás a mérésekhez. */
    private fun straightRunConfig() = GameConfig(
        walkSpeedMin = 0.3f, walkSpeedMax = 0.3f,
        retargetMin = 1000f, retargetMax = 1000f,
        runMin = 1000f, runMax = 1000f,
        hideChance = 0f, coverChance = 0f, peekChance = 0f, edgeMargin = 0.01f,
    )
}
