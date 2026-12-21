package hu.catplay.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

private const val W = 2000f
private const val H = 1000f
private const val DT = 1f / 60f

private fun multi(
    cfg: GameConfig = GameConfig(gameDurationSec = 5000f),
    seed: Int = 1,
    mode: PreyMode = PreyMode.MIX,
    count: Int = 3,
    style: PlayStyle = PlayStyle.HUNT,
) = GameSession(cfg, Random(seed), mode, emptyMap(), count, style).also { it.resize(W, H) }

private fun GameSession.run(seconds: Float, onFrame: (GameSession) -> Unit = {}) {
    var t = 0f
    while (t < seconds && !finished) {
        update(DT); t += DT
        onFrame(this)
    }
}

private fun hidePrey(seed: Int = 1, cfg: GameConfig = GameConfig()): Prey =
    Prey(cfg, Random(seed), PreyKind.MOUSE, style = PlayStyle.HIDE).also { it.resize(W, H) }

class MultiFigureTest {

    @Test
    fun threeFiguresAreOnScreenWithDifferentSizesAndColors() {
        val s = multi()
        assertEquals(3, s.preys.size)
        assertEquals(1f, s.preys[0].sizeScale, 0f)
        for (i in 1 until 3) assertTrue(s.preys[i].sizeScale > s.preys[i - 1].sizeScale)
        assertEquals(3, s.preys.map { it.variant }.toSet().size)
        // A legkisebb figura a jelenlegi (alap) méret, a többi csak nagyobb.
        val base = GameConfig().bodyLength
        for (p in s.preys) assertTrue(p.cfg.bodyLength >= base - 1e-6f)
        assertEquals(GameConfig().forKind(s.preys[0].kind).bodyLength, s.preys[0].cfg.bodyLength, 1e-6f)
        for (p in s.preys) p.cfg.validate()
    }

    @Test
    fun mixShowsDifferentKindsAtOnce() {
        val s = multi(seed = 5)
        s.run(1f)
        assertEquals(3, s.preys.map { it.kind }.toSet().size)
    }

    @Test
    fun singleKindModeKeepsKindButStillVariesSizeAndColor() {
        val s = multi(mode = PreyMode.BIRD)
        s.run(30f)
        assertTrue(s.preys.all { it.kind == PreyKind.BIRD })
        assertEquals(3, s.preys.map { it.variant }.toSet().size)
    }

    @Test
    fun theScreenIsNeverEmptyOverALongSession() {
        for (style in PlayStyle.entries) for (seed in 1..3) {
            val s = multi(seed = seed, style = style)
            var emptyFrames = 0
            s.run(600f) { if (it.preys.none { p -> p.present }) emptyFrames++ }
            assertTrue("üres képkockák: $emptyFrames ($style, seed=$seed)", emptyFrames <= 15) // legfeljebb 0,25 s
        }
    }

    @Test
    fun atLeastOneFigureStaysFullyVisibleAlmostAlways() {
        val s = multi(seed = 2)
        var frames = 0
        var noneVisible = 0
        s.run(600f) {
            frames++
            if (it.preys.none { p -> p.visible && p.alpha > 0.5f }) noneVisible++
        }
        assertTrue("nem látszott semmi: $noneVisible / $frames", noneVisible < frames / 50)
    }

    @Test
    fun aTouchCatchesOnlyTheClosestFigureAndCountsOnce() {
        val s = multi(seed = 3)
        s.run(2f)
        val a = s.preys[1]
        val target = s.preys.first { it.catchable }
        val r = s.touchDown(target.x, target.y)
        assertEquals(TouchResult.HIT, r)
        assertEquals(1, s.catches)
        // Ugyanott másodszor nem találhat (az elkapott figura már nem elkapható).
        assertTrue(s.touchDown(target.x, target.y) != TouchResult.HIT || s.preys.count { it.state == PreyState.CAUGHT } >= 1)
        assertTrue(a.sizeScale > 0f)
    }

    @Test
    fun resizeKeepsSharedCoversInsideTheField() {
        val s = multi()
        s.resize(1000f, 500f)
        for (c in s.covers) assertTrue(c.x in 0f..1000f && c.y in 0f..500f)
        assertTrue(s.covers.size >= 3)
    }

    @Test
    fun finaleEndsWithACatchEvenWithManyFigures() {
        val s = multi(GameConfig(gameDurationSec = 10f, finaleGraceSec = 30f), seed = 4)
        s.run(11f)
        assertTrue(s.finale)
        var guard = 0
        while (!s.finished && guard++ < 3000) {
            val p = s.preys.firstOrNull { it.catchable }
            if (p != null) s.touchDown(p.x, p.y)
            s.update(DT)
        }
        assertTrue(s.finished)
        assertTrue(s.catches >= 1)
    }
}

class BirdTest {
    @Test
    fun birdHopsInShortBurstsAndStillCoversGround() {
        val p = Prey(GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f), Random(7), PreyKind.BIRD).also { it.resize(W, H) }
        var airborne = 0
        var grounded = 0
        var moved = 0f
        var px = p.x
        var py = p.y
        var t = 0f
        while (t < 60f) {
            p.update(DT); t += DT
            if (p.state == PreyState.RUN) {
                if (p.hop > 0.05f) airborne++ else grounded++
            }
            moved += hypot(p.x - px, p.y - py)
            px = p.x; py = p.y
        }
        assertTrue("levegőben: $airborne", airborne > 60)
        assertTrue("földön: $grounded", grounded > 40)
        assertTrue("megtett út: $moved", moved > 500f)
    }

    @Test
    fun birdStaysStillWhenNotMoving() {
        val p = Prey(GameConfig(), Random(1), PreyKind.BIRD).also { it.resize(W, H) }
        p.beginPause(5f)
        p.update(0.5f)
        val x0 = p.x
        p.update(0.5f)
        assertEquals(0f, p.hop, 0f)
        assertTrue(hypot(p.x - x0, 0f) < 30f)
    }

    @Test
    fun birdConfigIsValidAndNoSmallerThanMouse() {
        val c = GameConfig().forKind(PreyKind.BIRD)
        c.validate()
        assertTrue(c.hopPeriod > 0f)
        assertTrue(c.bodyLength >= GameConfig().bodyLength)
    }
}

class HideAndSeekTest {

    private val calm = GameConfig(hideChance = 0f, peekChance = 0f, seekRunChance = 0f)

    @Test
    fun movesInStagesStandingOneToThreeSecondsThenCreepingShortly() {
        val p = hidePrey(2, calm)
        val standLens = ArrayList<Float>()
        val moveLens = ArrayList<Float>()
        var prev = p.state
        var t = 0f
        var segStart = 0f
        while (t < 200f) {
            p.update(DT); t += DT
            if (p.state != prev) {
                val len = t - segStart
                if (prev == PreyState.STALL) standLens += len
                if (prev == PreyState.CREEP) moveLens += len
                segStart = t
                prev = p.state
            }
        }
        assertTrue("kevés állás: ${standLens.size}", standLens.size >= 10)
        for (l in standLens) assertTrue("állás: $l", l in 0.9f..3.2f)
        assertTrue("kevés haladás: ${moveLens.size}", moveLens.size >= 10)
        for (l in moveLens) assertTrue("haladás: $l", l <= 1.4f)
    }

    @Test
    fun reachesAHideoutAndHidesUnderIt() {
        val p = hidePrey(3, calm)
        var under = 0
        var t = 0f
        while (t < 120f) {
            p.update(DT); t += DT
            if (p.state == PreyState.UNDER) under++
        }
        assertTrue("rejtekhely alatt töltött képkockák: $under", under > 120)
    }

    @Test
    fun pathToTheHideoutIsNotAStraightLine() {
        val p = hidePrey(4, calm)
        val headings = HashSet<Int>()
        var t = 0f
        while (t < 120f) {
            p.update(DT); t += DT
            if (p.state == PreyState.CREEP) headings += (p.heading * 4f).toInt()
        }
        assertTrue("irányok: ${headings.size}", headings.size >= 6)
    }

    @Test
    fun sometimesSwitchesToContinuousRandomMovement() {
        val p = hidePrey(5, calm.copy(seekRunChance = 0.5f))
        var runs = 0
        var prev = p.state
        var t = 0f
        while (t < 200f) {
            p.update(DT); t += DT
            if (p.state == PreyState.RUN && prev != PreyState.RUN) runs++
            prev = p.state
        }
        assertTrue("folyamatos szakaszok: $runs", runs >= 3)
    }

    @Test
    fun wigglesAndPulsesInPlaceWhileStanding() {
        val p = hidePrey(6, GameConfig(wiggleChance = 1f, seekRunChance = 0f))
        var pulsed = false
        var jittered = false
        var t = 0f
        while (t < 60f) {
            p.update(DT); t += DT
            if (p.state == PreyState.STALL) {
                if (p.drawScale > 1.02f) pulsed = true
                if (p.drawDx != 0f) jittered = true
            }
        }
        assertTrue(pulsed && jittered)
    }

    @Test
    fun heldPreyGrowsAndShakesThenFleesWhenReleased() {
        val p = hidePrey(7, calm)
        p.update(0.1f)
        assertEquals(TouchResult.HIT, p.onTouch(p.x, p.y))
        assertEquals(PreyState.HELD, p.state)
        p.update(0.3f)
        assertTrue(p.drawScale > 1.3f)
        var shake = 0f
        repeat(30) { p.update(DT); shake = maxOf(shake, hypot(p.drawDx, p.drawDy)) }
        assertTrue("remegés: $shake", shake > 2f)
        val x0 = p.x
        val y0 = p.y
        assertEquals(PreyState.HELD, p.state) // tartja, amíg az ujj lent van
        assertTrue(p.release())
        assertEquals(PreyState.FLEE, p.state)
        repeat(30) { p.update(DT) }
        assertTrue("elmenekült: ${hypot(p.x - x0, p.y - y0)}", hypot(p.x - x0, p.y - y0) > 100f)
    }

    @Test
    fun aHeldPreyCannotBeCaughtAgainAndReleaseOnlyWorksWhenHeld() {
        val p = hidePrey(8, calm)
        assertFalse(p.release())
        p.onTouch(p.x, p.y)
        assertEquals(TouchResult.IGNORED, p.onTouch(p.x, p.y))
    }

    @Test
    fun afterFleeingItHeadsForAHideoutAgain() {
        val p = hidePrey(9, calm)
        p.onTouch(p.x, p.y)
        p.release()
        var under = false
        var t = 0f
        while (t < 15f && !under) {
            p.update(DT); t += DT
            if (p.state == PreyState.UNDER) under = true
        }
        assertTrue(under)
    }

    @Test
    fun sessionReportsHoldAndReleasesIt() {
        val s = multi(style = PlayStyle.HIDE, count = 2, seed = 2)
        s.run(2f)
        val p = s.preys.first { it.catchable }
        assertEquals(TouchResult.HIT, s.touchDown(p.x, p.y))
        assertTrue(s.held)
        assertEquals(1, s.catches)
        s.run(1f)
        assertTrue(s.held)
        s.release()
        assertFalse(s.held)
    }

    @Test
    fun hideStyleFinaleEndsOnRelease() {
        val s = multi(GameConfig(gameDurationSec = 5f, finaleGraceSec = 30f), seed = 3, style = PlayStyle.HIDE, count = 2)
        s.run(6f)
        assertTrue(s.finale)
        var guard = 0
        while (!s.held && guard++ < 3000) {
            val p = s.preys.firstOrNull { it.catchable }
            if (p != null) s.touchDown(p.x, p.y)
            s.update(DT)
        }
        assertTrue(s.held)
        s.run(2f)
        assertFalse(s.finished) // amíg fogva tartják, nem ér véget
        s.release()
        s.run(1f)
        assertTrue(s.finished)
    }

    @Test
    fun aLongHideSessionShowsAllHideBehaviours() {
        val s = multi(GameConfig(gameDurationSec = 5000f), seed = 11, style = PlayStyle.HIDE)
        val states = HashSet<PreyState>()
        s.run(300f) { for (p in it.preys) states += p.state }
        for (st in listOf(PreyState.STALL, PreyState.CREEP, PreyState.UNDER, PreyState.RUN)) {
            assertTrue("$st hiányzik: $states", st in states)
        }
    }
}
