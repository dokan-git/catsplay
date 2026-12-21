package hu.catplay.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private const val DT = 1f / 60f

private fun mixSession(cfg: GameConfig, seed: Int = 1, mode: PreyMode = PreyMode.MIX, priors: Map<PreyKind, Float> = emptyMap()) =
    GameSession(cfg, Random(seed), mode, priors).also { it.resize(2000f, 1000f) }

private fun GameSession.run(seconds: Float, onFrame: (GameSession) -> Unit = {}) {
    var t = 0f
    while (t < seconds && !finished) {
        update(DT); t += DT
        onFrame(this)
    }
}

class GameAdaptationTest {

    private val calm = GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f, finaleGraceSec = 0f)

    @Test
    fun mixModeRotatesPreyWithNewKindEveryTime() {
        val cfg = calm.copy(rotateMin = 8f, rotateMax = 8f, boredomSec = 1000f, gameDurationSec = 1000f)
        val s = mixSession(cfg, seed = 3)
        val kinds = ArrayList<PreyKind>()
        s.run(120f) { if (kinds.lastOrNull() != it.prey.kind) kinds += it.prey.kind }
        assertTrue("legalább 4 váltás: $kinds", kinds.size >= 5)
        for (i in 1 until kinds.size) assertNotEquals("egymás után ugyanaz: $kinds", kinds[i - 1], kinds[i])
        assertTrue(kinds.toSet().size >= 3)
    }

    @Test
    fun singlePreyModesNeverChangeKind() {
        for (mode in listOf(PreyMode.MOUSE, PreyMode.INSECT, PreyMode.FISH)) {
            val s = mixSession(calm.copy(rotateMin = 5f, rotateMax = 5f, boredomSec = 1000f, gameDurationSec = 1000f), mode = mode)
            s.run(120f) { assertEquals(mode.kinds.first(), it.prey.kind) }
        }
    }

    @Test
    fun boredomSwitchesPreyEarly_butActiveTouchingKeepsIt() {
        val cfg = calm.copy(rotateMin = 1000f, rotateMax = 1000f, boredomSec = 6f, gameDurationSec = 1000f)
        val bored = mixSession(cfg, seed = 2)
        val first = bored.prey.kind
        val seen = HashSet<PreyKind>()
        bored.run(25f) { seen += it.prey.kind }
        assertTrue("unalom után vált: $seen", seen.size >= 2)

        val active = mixSession(cfg, seed = 2)
        var t = 0f
        active.run(30f) {
            t += DT
            if (t >= 2f) { // 2 másodpercenként érintés messze a prédától
                t = 0f
                active.touchDown(5f, 5f)
            }
        }
        assertEquals("érintés közben marad", first, active.prey.kind)
    }

    @Test
    fun singleModeBoredomProvokesTheShyPreyToHideAndReturn() {
        val cfg = calm.copy(boredomSec = 5f, hideChance = 0f, gameDurationSec = 1000f)
        val s = mixSession(cfg, mode = PreyMode.MOUSE)
        val states = HashSet<PreyState>()
        s.run(20f) { states += it.prey.state }
        assertTrue(PreyState.HIDING in states && PreyState.AWAY in states)
    }

    @Test
    fun manyMissesTurnOnAssistAndItExpires() {
        val cfg = calm.copy(assistTouches = 3, assistSeconds = 5f, boredomSec = 1000f, gameDurationSec = 1000f)
        val s = mixSession(cfg, mode = PreyMode.MOUSE)
        assertFalse(s.prey.assist)
        repeat(3) { s.touchDown(5f, 5f) }
        assertTrue(s.prey.assist)
        s.run(5.5f)
        assertFalse(s.prey.assist)
    }

    @Test
    fun aCatchTurnsAssistOff() {
        val cfg = calm.copy(assistTouches = 2, assistSeconds = 50f, boredomSec = 1000f, gameDurationSec = 1000f)
        val s = mixSession(cfg, mode = PreyMode.MOUSE)
        repeat(2) { s.touchDown(5f, 5f) }
        assertTrue(s.prey.assist)
        assertEquals(TouchResult.HIT, s.touchDown(s.prey.x, s.prey.y))
        assertFalse(s.prey.assist)
    }

    @Test
    fun finaleWaitsForASuccessfulCatchAndEndsOnIt() {
        val cfg = calm.copy(gameDurationSec = 3f, finaleGraceSec = 30f)
        val s = mixSession(cfg, mode = PreyMode.MOUSE)
        s.run(3.2f)
        assertTrue(s.finale)
        assertFalse("nem ér véget fogás nélkül", s.finished)
        s.run(5f)
        assertFalse(s.finished)
        // A "macska" végre elkapja.
        var guard = 0
        while (!s.prey.catchable && guard++ < 600) s.update(DT)
        assertEquals(TouchResult.HIT, s.touchDown(s.prey.x, s.prey.y))
        assertFalse("a reakció még lejátszódik", s.finished)
        s.run(cfg.caughtDuration + 0.1f)
        assertTrue(s.finished)
        assertTrue(s.elapsed < cfg.gameDurationSec + cfg.finaleGraceSec)
        assertEquals(1, s.catches)
    }

    @Test
    fun finaleEndsAfterGraceEvenWithoutACatch() {
        val cfg = calm.copy(gameDurationSec = 3f, finaleGraceSec = 5f)
        val s = mixSession(cfg, mode = PreyMode.MOUSE)
        s.run(20f)
        assertTrue(s.finished)
        assertEquals(8f, s.elapsed, 0.05f)
    }

    @Test
    fun statsCountTouchesAndCatchesPerKind() {
        val cfg = calm.copy(rotateMin = 1000f, rotateMax = 1000f, boredomSec = 1000f, gameDurationSec = 1000f)
        val s = mixSession(cfg, mode = PreyMode.FISH)
        s.touchDown(5f, 5f)
        s.touchDown(5f, 6f)
        s.touchDown(s.prey.x, s.prey.y)
        val fish = s.stats.getValue(PreyKind.FISH)
        assertEquals(3, fish.touches)
        assertEquals(1, fish.catches)
        assertEquals(0, s.stats.getValue(PreyKind.MOUSE).touches)
        assertEquals(PreyKind.FISH, s.favoriteKind())
        s.run(60f)
        assertTrue(s.engagementRates().getValue(PreyKind.FISH) > 0f)
        assertNull(mixSession(cfg).favoriteKind())
    }

    @Test
    fun earlierEngagementMakesAFavouriteKindMoreLikely() {
        var insect = 0
        var mouse = 0
        for (seed in 0 until 300) {
            val s = mixSession(calm, seed, priors = mapOf(PreyKind.INSECT to 100f))
            when (s.prey.kind) {
                PreyKind.INSECT -> insect++
                PreyKind.MOUSE -> mouse++
                else -> {}
            }
        }
        assertTrue("rovar $insect / egér $mouse", insect > 150 && insect > 2 * mouse)
    }

    @Test
    fun aFullMixedSessionWithATappingCatPlaysThroughAndStaysInsideTheField() {
        val cfg = GameConfig(rotateMin = 40f, rotateMax = 60f)
        val s = mixSession(cfg, seed = 21)
        val kinds = HashSet<PreyKind>()
        var switches = 0
        var lastKind = s.prey.kind
        val states = HashSet<PreyState>()
        var lastTap = -10f
        var t = 0f
        val cat = Random(99)
        while (!s.finished && t < 400f) {
            s.update(DT); t += DT
            kinds += s.prey.kind
            if (s.prey.kind != lastKind) { switches++; lastKind = s.prey.kind }
            states += s.prey.state
            val slack = 2f * s.prey.bodyLengthPx
            assertTrue("${s.prey.x},${s.prey.y} ${s.prey.state}", s.prey.x in -slack..(2000f + slack) && s.prey.y in -slack..(1000f + slack))
            if (t - lastTap > 1.2f && s.prey.catchable) {
                // A macska nagyjából a préda helyére üt, de gyakran mellé (0-260 px).
                val a = cat.nextFloat() * 6.28f
                val r = cat.nextFloat() * 260f
                s.touchDown(s.prey.x + kotlin.math.cos(a) * r, s.prey.y + kotlin.math.sin(a) * r)
                lastTap = t
            }
        }
        assertTrue(s.finished)
        assertTrue("a végső elkapás után ér véget (${s.elapsed})", s.elapsed >= 300f && s.elapsed < 330.5f)
        assertTrue("sok elkapás: ${s.catches}", s.catches >= 8)
        assertTrue("fajtaváltások: $switches", switches >= 3 && kinds.size >= 2)
        assertTrue("állapotok: $states", PreyState.FLEE in states && PreyState.HIDING in states)
        assertEquals(s.touches, s.stats.values.sumOf { it.touches })
    }

    @Test
    fun anIdleSessionShowsEveryBehaviourAndAllKinds() {
        val s = mixSession(GameConfig(gameDurationSec = 2000f, rotateMin = 50f, rotateMax = 70f), seed = 12)
        val states = HashSet<PreyState>()
        val kinds = HashSet<PreyKind>()
        s.run(400f) {
            states += it.prey.state
            kinds += it.prey.kind
        }
        for (st in listOf(PreyState.RUN, PreyState.PAUSE, PreyState.HIDING, PreyState.AWAY, PreyState.UNDER, PreyState.PEEK)) {
            assertTrue("$st hiányzik: $states", st in states)
        }
        assertEquals(PreyKind.entries.size, kinds.size)
    }
}
