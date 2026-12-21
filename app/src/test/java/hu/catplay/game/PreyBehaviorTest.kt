package hu.catplay.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

private const val W = 2000f
private const val H = 1000f
private const val S = 1000f
private const val DT = 1f / 60f

private fun newPrey(cfg: GameConfig = GameConfig(), seed: Int = 1, kind: PreyKind = PreyKind.MOUSE): Prey =
    Prey(cfg, Random(seed), kind).also { it.resize(W, H) }

private fun Prey.step(seconds: Float) {
    var t = 0f
    while (t < seconds) {
        update(DT); t += DT
    }
}

private fun Prey.stepUntil(maxSeconds: Float, cond: (Prey) -> Boolean): Boolean {
    var t = 0f
    while (t < maxSeconds) {
        if (cond(this)) return true
        update(DT); t += DT
    }
    return cond(this)
}

class PreyKindTest {
    @Test
    fun everyKindHasAValidConfigAtEverySpeed() {
        for (speed in Speed.entries) for (kind in PreyKind.entries) {
            GameConfig.forSpeed(speed).forKind(kind).validate()
        }
    }

    @Test
    fun kindsDifferInSizeAndMovementPattern() {
        val mouse = GameConfig()
        val insect = mouse.forKind(PreyKind.INSECT)
        val fish = mouse.forKind(PreyKind.FISH)
        assertTrue(insect.bodyLength >= mouse.bodyLength && mouse.bodyLength < fish.bodyLength)
        assertTrue(insect.runMax < mouse.runMax && mouse.runMax < fish.runMax)
        assertTrue(insect.walkSpeedMax > mouse.walkSpeedMax && mouse.walkSpeedMax > fish.walkSpeedMax)
        assertTrue(insect.turnRate > mouse.turnRate && mouse.turnRate > fish.turnRate)
        for (c in listOf(mouse, insect, fish)) assertTrue(c.hitRadius > c.visibleRadius)
    }

    @Test
    fun insectMakesShorterRunsAndMoreStopsThanFish() {
        fun pauses(kind: PreyKind): Int {
            val p = newPrey(GameConfig(hideChance = 0f, coverChance = 0f), seed = 4, kind = kind)
            var n = 0
            var prev = p.state
            repeat(60 * 60) {
                p.update(DT)
                if (p.state == PreyState.PAUSE && prev != PreyState.PAUSE) n++
                prev = p.state
            }
            return n
        }
        val insect = pauses(PreyKind.INSECT)
        val fish = pauses(PreyKind.FISH)
        assertTrue("rovar $insect, hal $fish", insect > 2 * fish)
    }
}

class PreyBehaviorTest {

    private val coverCfg = GameConfig(
        coverChance = 1f, coverCooldownMin = 0f, coverCooldownMax = 0f, hideChance = 0f,
        underMin = 3f, underMax = 3f, fleeChance = 1f,
    )

    @Test
    fun hidesUnderCover_isNotVisibleButCanBePounced() {
        val p = newPrey(coverCfg)
        assertTrue("takarások vannak", p.covers.size == 2)
        assertTrue("takarás alá bújik", p.stepUntil(40f) { it.state == PreyState.UNDER })
        assertEquals(false, p.visible)
        assertTrue(p.catchable)
        val c = p.underCover
        assertNotNull(c)
        assertTrue("a takarás alatt van", hypot(p.x - c!!.x, p.y - c.y) <= c.r)
        // Ráugrás a mozgó dudorra: találat.
        assertEquals(TouchResult.HIT, p.onTouch(p.x, p.y))
        assertEquals(PreyState.CAUGHT, p.state)
    }

    @Test
    fun underCoverTheBumpMovesAround_andPreyDashesOutSuddenly() {
        val p = newPrey(coverCfg)
        assertTrue(p.stepUntil(40f) { it.state == PreyState.UNDER })
        val c = p.underCover!!
        val x0 = p.x
        val y0 = p.y
        var travelled = 0f
        var lx = p.x
        var ly = p.y
        val dashes = p.dashCount
        while (p.state == PreyState.UNDER) {
            p.update(DT)
            travelled += hypot(p.x - lx, p.y - ly)
            lx = p.x; ly = p.y
            assertTrue("a takarás alatt marad", hypot(p.x - c.x, p.y - c.y) <= c.r)
        }
        assertTrue("matat a takarás alatt: $travelled", travelled > 0.1f * c.r)
        assertNotEquals(x0 to y0, p.x to p.y)
        // Váratlan kiugrás: hirtelen nagy sebesség.
        assertEquals(PreyState.RUN, p.state)
        assertEquals(coverCfg.burstSpeed * S, p.speed, 1f)
        assertEquals(dashes + 1, p.dashCount)
        assertTrue(p.visible)
    }

    @Test
    fun nearMissOnCoverStartlesPreyOut() {
        val p = newPrey(coverCfg)
        assertTrue(p.stepUntil(40f) { it.state == PreyState.UNDER })
        assertEquals(TouchResult.FLEE, p.onTouch(p.x - 200f, p.y))
        assertEquals(PreyState.FLEE, p.state)
        assertTrue(p.visible)
    }

    @Test
    fun peeksAtTheEdgeThenDashesInside() {
        val cfg = GameConfig(
            hideChance = 1f, coverChance = 0f, hideFirstMin = 0f, hideFirstMax = 0f,
            awayMin = 1f, awayMax = 1f, peekChance = 1f, peekRetreatChance = 0f, peekMin = 1f, peekMax = 1f,
        )
        val p = newPrey(cfg, seed = 5)
        assertTrue(p.stepUntil(40f) { it.state == PreyState.AWAY })
        assertTrue(p.stepUntil(3f) { it.state == PreyState.PEEK })
        assertTrue(p.visible && p.catchable)
        // Csak az orra lóg be: a közepe a képen kívül van, az orra bent.
        val outside = p.x < 0f || p.x > W || p.y < 0f || p.y > H
        assertTrue("a közepe kívül van", outside)
        assertEquals(TouchResult.HIT, newPeekHit(cfg))
        assertTrue(p.stepUntil(3f) { it.state == PreyState.RUN })
        assertEquals(cfg.burstSpeed * S, p.speed, 1f) // bevágtat
        assertTrue(p.stepUntil(8f) { it.x in 0f..W && it.y in 0f..H })
    }

    /** A kikukucskáló préda orrára koppintás találat. */
    private fun newPeekHit(cfg: GameConfig): TouchResult {
        val p = newPrey(cfg, seed = 5)
        p.stepUntil(40f) { it.state == PreyState.PEEK }
        val nx = p.x + kotlin.math.cos(p.heading) * 0.45f * p.bodyLengthPx
        val ny = p.y + kotlin.math.sin(p.heading) * 0.45f * p.bodyLengthPx
        return p.onTouch(nx, ny)
    }

    @Test
    fun peekCanEndWithRetreat_andTheNextReturnDoesNotPeekAgain() {
        val cfg = GameConfig(
            hideChance = 1f, coverChance = 0f, hideFirstMin = 0f, hideFirstMax = 0f,
            hideCooldownMin = 500f, hideCooldownMax = 500f,
            awayMin = 1f, awayMax = 1f, peekChance = 1f, peekRetreatChance = 1f, peekMin = 1f, peekMax = 1f,
        )
        val p = newPrey(cfg, seed = 6)
        val seen = ArrayList<PreyState>()
        var prev: PreyState? = null
        repeat(60 * 40) {
            p.update(DT)
            if (p.state != prev) seen += p.state
            prev = p.state
            if (seen.count { it == PreyState.PEEK } > 0 && p.state == PreyState.RUN && p.visible) return@repeat
        }
        val i = seen.indexOf(PreyState.PEEK)
        assertTrue("volt kukucskálás", i >= 0)
        // PEEK -> AWAY (visszahúzódik) -> RUN (másodszor már nem kukucskál).
        assertEquals(PreyState.AWAY, seen[i + 1])
        assertEquals(PreyState.RUN, seen[i + 2])
        assertEquals(1, seen.count { it == PreyState.PEEK })
    }

    @Test
    fun kindChangeHidesThePreyAndReturnsAsTheNewKindWithNewCovers() {
        val cfg = GameConfig(coverChance = 0f, peekChance = 0f, hideChance = 0f)
        val p = newPrey(cfg, seed = 8)
        val coversBefore = p.covers
        val mouseLen = p.bodyLengthPx
        p.requestKind(PreyKind.FISH)
        assertTrue(p.switching)
        assertEquals(PreyState.HIDING, p.state)
        assertEquals(PreyKind.MOUSE, p.kind)
        assertTrue("elbújik", p.stepUntil(20f) { it.state == PreyState.AWAY })
        assertEquals("a háttér a rejtőzés alatt vált", PreyKind.FISH, p.themeKind)
        assertTrue("új fajtaként tér vissza", p.stepUntil(10f) { it.kind == PreyKind.FISH })
        assertTrue(p.bodyLengthPx > mouseLen)
        assertNotEquals(coversBefore, p.covers)
        assertTrue(!p.switching)
    }

    @Test
    fun finalePreyIsSlowerAndEasierAndNeverFleesOrHides() {
        val cfg = GameConfig(fleeChance = 1f, hideChance = 1f, hideFirstMin = 0f, hideFirstMax = 0f, coverChance = 1f)
        val p = newPrey(cfg)
        val before = p.hitRadiusPx
        p.startFinale()
        assertTrue(p.hitRadiusPx > before)
        p.placeAt(1000f, 500f)
        assertEquals(TouchResult.MISS, p.onTouch(800f, 500f)) // nem menekül
        val states = HashSet<PreyState>()
        repeat(60 * 90) {
            p.update(DT); states += p.state
        }
        assertTrue(PreyState.HIDING !in states && PreyState.AWAY !in states && PreyState.UNDER !in states)
        // Lassabb a normálnál.
        p.step(2f)
        assertTrue(p.speed <= cfg.burstSpeed * S * cfg.finaleSpeedFactor + 1f)
    }

    @Test
    fun finaleBringsOutAPreyThatIsUnderCoverOrPeeking() {
        val p = newPrey(GameConfig(coverChance = 1f, coverCooldownMin = 0f, coverCooldownMax = 0f, hideChance = 0f))
        assertTrue(p.stepUntil(40f) { it.state == PreyState.UNDER })
        p.startFinale()
        assertEquals(PreyState.RUN, p.state)
        assertTrue(p.visible)
    }

    @Test
    fun assistEnlargesHitAreaAndReducesFlee() {
        val p = newPrey(GameConfig(fleeChance = 1f, assistFleeFactor = 0f, hideChance = 0f, coverChance = 0f))
        val before = p.hitRadiusPx
        p.assist = true
        assertEquals(before * GameConfig().assistHitBoost, p.hitRadiusPx, 0.01f)
        p.placeAt(1000f, 500f)
        assertEquals(TouchResult.MISS, p.onTouch(800f, 500f))
    }

    @Test
    fun caughtPreyShrinksFadesAndDoesNotFlicker() {
        val p = newPrey()
        p.placeAt(500f, 500f)
        assertEquals(TouchResult.HIT, p.onTouch(500f, 500f))
        var last = 1f
        var monotonic = true
        while (p.state == PreyState.CAUGHT) {
            p.update(DT)
            if (p.alpha > last + 1e-4f) monotonic = false
            last = p.alpha
        }
        assertTrue(monotonic)
        assertTrue(p.drawScale > 0.3f)
    }
}
