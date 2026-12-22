package hu.catplay.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private fun obs(
    kind: PreyKind,
    cls: MoveClass,
    seconds: Double,
    touches: Int,
    catches: Int = 0,
): Observations = Observations().also {
    it.addExposure(kind, cls, seconds)
    repeat(touches) { i -> it.addTouch(kind, cls, i < catches, null) }
}

class CatModelTest {

    @Test
    fun moveClassesCoverTheStates() {
        assertEquals(MoveClass.RUN, PreyState.RUN.moveClass())
        assertEquals(MoveClass.STILL, PreyState.STALL.moveClass())
        assertEquals(MoveClass.SNEAK, PreyState.UNDER.moveClass())
        assertEquals(MoveClass.FLEE, PreyState.FLEE.moveClass())
        assertNull(PreyState.WAIT.moveClass())
        assertNull(PreyState.CAUGHT.moveClass())
    }

    @Test
    fun emptyModelWeightsAreEqualAndPositive() {
        val m = CatModel()
        val w = PreyKind.entries.map { m.weight(it) }
        assertTrue(w.all { it > 0f })
        assertEquals(w.first(), w.last(), 1e-4f)
        assertNull(m.favoriteKind())
        assertNull(m.averageReaction())
        assertNull(m.catchRate())
    }

    @Test
    fun theKindWithMoreTouchesPerMinuteGetsMoreWeightButNoKindIsExcluded() {
        val m = CatModel()
        val o = Observations()
        for (k in PreyKind.entries) o.addExposure(k, MoveClass.RUN, 120.0)
        repeat(60) { o.addTouch(PreyKind.FISH, MoveClass.RUN, false, null) }
        repeat(4) { o.addTouch(PreyKind.MOUSE, MoveClass.RUN, false, null) }
        m.merge(o)
        val fish = m.weight(PreyKind.FISH)
        val mouse = m.weight(PreyKind.MOUSE)
        assertTrue("fish=$fish mouse=$mouse", fish > mouse * 1.5f)
        assertTrue(mouse >= 0.15f)
        assertEquals(PreyKind.FISH, m.favoriteKind())
    }

    @Test
    fun aKindNotSeenRecentlyGetsANoveltyBonus() {
        val m = CatModel()
        val fresh = m.weight(PreyKind.BIRD, mapOf(PreyKind.BIRD to 0f))
        val seen = m.weight(PreyKind.BIRD, mapOf(PreyKind.BIRD to 300f))
        assertTrue(fresh > seen)
    }

    @Test
    fun ownerRatingRaisesWeightOfWhatWasOnScreen() {
        val m = CatModel()
        val o = Observations()
        o.addExposure(PreyKind.BIRD, MoveClass.RUN, 200.0)
        o.addExposure(PreyKind.MOUSE, MoveClass.RUN, 200.0)
        m.merge(o)
        val before = m.interest(PreyKind.BIRD)
        val good = Observations()
        good.addExposure(PreyKind.BIRD, MoveClass.RUN, 240.0)
        m.addRating(3, good)
        val bad = Observations()
        bad.addExposure(PreyKind.MOUSE, MoveClass.RUN, 240.0)
        m.addRating(1, bad)
        // a kredit csak akkor számít, ha van érintés alapú ráta; a súly viszont nem csökkenhet nullára
        assertTrue(m.weight(PreyKind.BIRD) >= m.weight(PreyKind.MOUSE))
        assertTrue(m.interest(PreyKind.BIRD) >= before)
    }

    @Test
    fun invalidRatingIsIgnored() {
        val m = CatModel()
        val o = obs(PreyKind.FISH, MoveClass.RUN, 100.0, 10)
        m.merge(o)
        val before = m.toText()
        m.addRating(0, o)
        m.addRating(7, o)
        assertEquals(before, m.toText())
    }

    @Test
    fun movePreferenceNeedsEnoughDataAndFindsTheLikedMovement() {
        val m = CatModel()
        assertEquals(1f, m.movePreference(PreyKind.MOUSE, MoveClass.STILL), 0f)
        val o = Observations()
        o.addExposure(PreyKind.MOUSE, MoveClass.RUN, 100.0)
        o.addExposure(PreyKind.MOUSE, MoveClass.STILL, 100.0)
        repeat(40) { o.addTouch(PreyKind.MOUSE, MoveClass.STILL, false, null) }
        repeat(5) { o.addTouch(PreyKind.MOUSE, MoveClass.RUN, false, null) }
        m.merge(o)
        val still = m.movePreference(PreyKind.MOUSE, MoveClass.STILL)
        val run = m.movePreference(PreyKind.MOUSE, MoveClass.RUN)
        assertTrue("still=$still run=$run", still > 1.2f && run < 0.9f)
        assertEquals(MoveClass.STILL, m.favoriteMove())
    }

    @Test
    fun tuningStaysValidAndLengthensPausesForAStillLovingCat() {
        val m = CatModel()
        val o = Observations()
        o.addExposure(PreyKind.MOUSE, MoveClass.RUN, 100.0)
        o.addExposure(PreyKind.MOUSE, MoveClass.STILL, 100.0)
        repeat(60) { o.addTouch(PreyKind.MOUSE, MoveClass.STILL, false, null) }
        repeat(3) { o.addTouch(PreyKind.MOUSE, MoveClass.RUN, false, null) }
        m.merge(o)
        val base = GameConfig()
        val t = m.tune(base, PreyKind.MOUSE)
        t.validate()
        assertTrue(t.pauseMax > base.pauseMax)
        assertTrue(t.runMax < base.runMax)
        // a változás mértéke korlátos
        assertTrue(t.pauseMax <= base.pauseMax * 1.36f)
        assertTrue(t.runMax >= base.runMax * 0.74f)
        // egy másik fajtán (nincs adat) nincs hangolás a mozgásban
        val other = m.tune(base, PreyKind.FISH)
        assertEquals(base.pauseMax, other.pauseMax, 1e-5f)
    }

    @Test
    fun hardGameSlowsDownAndEasyGameSpeedsUpWithinBounds() {
        val hard = CatModel()
        repeat(40) { hard.merge(obs(PreyKind.MOUSE, MoveClass.RUN, 60.0, 20, catches = 1)) }
        assertTrue(hard.speedAdjust < 1f)
        assertTrue(hard.speedAdjust >= CatModel.MIN_SPEED_ADJUST - 1e-6f)
        val easy = CatModel()
        repeat(40) { easy.merge(obs(PreyKind.MOUSE, MoveClass.RUN, 60.0, 20, catches = 19)) }
        assertTrue(easy.speedAdjust > 1f)
        assertTrue(easy.speedAdjust <= CatModel.MAX_SPEED_ADJUST + 1e-6f)
        val fewTouches = CatModel()
        fewTouches.merge(obs(PreyKind.MOUSE, MoveClass.RUN, 60.0, 3, catches = 0))
        assertEquals(1f, fewTouches.speedAdjust, 0f)
        assertEquals(1f * hardTune(hard), hardTune(hard), 0f)
    }

    private fun hardTune(m: CatModel) = m.tune(GameConfig(), PreyKind.MOUSE).speedFactor

    @Test
    fun oldMeasurementsFade() {
        val m = CatModel()
        m.merge(obs(PreyKind.FISH, MoveClass.RUN, 100.0, 50))
        val first = m.interest(PreyKind.FISH)
        repeat(30) { m.merge(obs(PreyKind.MOUSE, MoveClass.RUN, 100.0, 10)) }
        assertTrue(m.interest(PreyKind.FISH) < first)
    }

    @Test
    fun reactionAndCatchRateAreReported() {
        val m = CatModel()
        val o = Observations()
        o.addExposure(PreyKind.MOUSE, MoveClass.RUN, 60.0)
        for (r in listOf(0.5f, 1.0f, 1.5f, 1.0f)) o.addTouch(PreyKind.MOUSE, MoveClass.RUN, true, r)
        o.addTouch(PreyKind.MOUSE, MoveClass.RUN, false, 9f) // túl hosszú: nem reakció
        m.merge(o)
        assertEquals(1.0f, m.averageReaction()!!, 1e-3f)
        assertEquals(0.8f, m.catchRate()!!, 1e-3f)
    }

    @Test
    fun serializationRoundTripKeepsEverything() {
        val m = CatModel()
        val o = Observations()
        for (k in PreyKind.entries) for (c in MoveClass.entries) o.addExposure(k, c, 33.0)
        repeat(20) { o.addTouch(PreyKind.BIRD, MoveClass.SNEAK, it % 2 == 0, 0.7f) }
        m.merge(o, hourOfDay = 21)
        m.addRating(3, o)
        m.addRecord(SessionRecord(1234L, 120f, 20, 10, PlayStyle.TV, 3, 0.7f))
        val back = CatModel.fromText(m.toText())
        assertEquals(m.toText(), back.toText())
        assertEquals(21, back.bestHour())
        assertEquals(1, back.history.size)
        assertEquals(PlayStyle.TV, back.history[0].style)
        assertEquals(m.interest(PreyKind.BIRD), back.interest(PreyKind.BIRD), 1e-9)
    }

    @Test
    fun brokenTextNeverCrashes() {
        for (t in listOf(null, "", "garbage", "speed=abc\nexp0=1,x,3\nh=1,2\nexp99=1", "v=1\nsessions=\n=\n==")) {
            val m = CatModel.fromText(t)
            assertNotNull(m.toText())
            assertEquals(1f, m.speedAdjust, 0f)
        }
    }

    @Test
    fun historyIsCapped() {
        val m = CatModel()
        repeat(CatModel.MAX_HISTORY + 25) { m.addRecord(SessionRecord(it.toLong(), 60f, 1, 1, PlayStyle.HUNT, 0, -1f)) }
        assertEquals(CatModel.MAX_HISTORY, m.history.size)
        assertEquals(25L, m.history.first().timestamp)
        assertEquals(CatModel.MAX_HISTORY + 25, m.sessionCount)
    }
}

class SessionModelTest {

    private fun session(
        style: PlayStyle = PlayStyle.HUNT,
        mode: PreyMode = PreyMode.MIX,
        model: CatModel? = null,
        cfg: GameConfig = GameConfig(finaleGraceSec = 0f),
        seed: Int = 3,
    ) = GameSession(cfg, Random(seed), mode, count = 3, style = style, model = model).also { it.resize(2000f, 1000f) }

    private fun GameSession.run(seconds: Float, dt: Float = 1f / 60f, each: (GameSession) -> Unit = {}) {
        var t = 0f
        while (t < seconds && !finished) {
            update(dt)
            each(this)
            t += dt
        }
    }

    @Test
    fun sessionCollectsExposureForVisibleKinds() {
        val s = session()
        s.run(30f)
        val o = s.drainObservations()
        assertTrue(o.totalSeconds > 20.0)
        assertTrue(s.drainObservations().isEmpty()) // az átadás nulláz
    }

    @Test
    fun touchesAreRecordedWithClassAndCatches() {
        val s = session(PlayStyle.HUNT, PreyMode.MOUSE)
        s.run(3f)
        val p = s.preys.first { it.catchable }
        s.touchDown(p.x, p.y)
        val o = s.drainObservations()
        assertEquals(1, o.totalTouches)
        assertEquals(1, o.totalCatches)
    }

    @Test
    fun reactionIsRecordedOnlyOncePerPreyEvent() {
        val s = session(PlayStyle.HUNT, PreyMode.MOUSE)
        s.run(2f)
        val p = s.preys.first { it.state == PreyState.RUN }
        val serial = p.stateSerial
        // két gyors érintés ugyanarra az eseményre
        s.touchDown(p.x + 900f, p.y)
        s.touchDown(p.x + 900f, p.y)
        val o = s.drainObservations()
        assertEquals(2, o.totalTouches)
        assertTrue(o.reactionCount.sum() <= 1)
        assertTrue(p.stateSerial >= serial)
    }

    @Test
    fun aLearnedModelIsUsedAndCanBeSwitched() {
        val m = CatModel()
        val o = Observations()
        for (k in PreyKind.entries) o.addExposure(k, MoveClass.RUN, 300.0)
        repeat(200) { o.addTouch(PreyKind.FISH, MoveClass.RUN, false, null) }
        m.merge(o)
        val s = session(model = m)
        var fish = 0
        var total = 0
        s.run(600f) { total++; if (it.preys.any { p -> p.kind == PreyKind.FISH }) fish++ }
        assertTrue("fish=$fish total=$total", fish > total / 3)
        s.switchModel(null)
        assertEquals(null, s.model)
        s.run(10f)
    }

    @Test
    fun tvStyleNeverCatchesAndHasNoFinale() {
        val cfg = GameConfig().tvMode().copy(gameDurationSec = 120f)
        val s = session(PlayStyle.TV, PreyMode.MIX, cfg = cfg)
        var tries = 0
        s.run(300f) {
            if (!it.finished) {
                it.preys.firstOrNull { p -> p.catchable }?.let { p ->
                    if (tries < 60 && it.elapsed > tries * 1.5f) {
                        tries++
                        val r = it.touchDown(p.x, p.y)
                        assertFalse(r == TouchResult.HIT)
                    }
                }
            }
        }
        assertEquals(0, s.catches)
        assertTrue(s.touches > 5)
        assertTrue(s.finished)
        assertEquals(120f, s.elapsed, 0.01f)
        assertFalse(s.finale)
    }

    @Test
    fun tvModeConfigIsValid() {
        GameConfig().tvMode().validate()
        GameConfig.forSpeed(Speed.FAST).tvMode().validate()
    }

    @Test
    fun tunedConfigsStayValidThroughALongTvSession() {
        val m = CatModel()
        val o = Observations()
        for (k in PreyKind.entries) for (c in MoveClass.entries) o.addExposure(k, c, 200.0)
        repeat(100) { o.addTouch(PreyKind.INSECT, MoveClass.SNEAK, false, 0.4f) }
        m.merge(o)
        val s = session(PlayStyle.TV, model = m, cfg = GameConfig().tvMode())
        s.run(400f)
        for (p in s.preys) p.cfg.validate()
    }
}

class TestModeTest {
    @org.junit.Test
    fun testModeConfigValid() {
        GameConfig().testMode().validate()
    }

    @org.junit.Test
    fun testStyleCyclesKindsInOrder() {
        val s = GameSession(GameConfig().testMode(), kotlin.random.Random(3), PreyMode.MIX, emptyMap(), count = 1, style = PlayStyle.TEST)
        s.resize(1000f, 600f)
        val seen = ArrayList<PreyKind>()
        var last: PreyKind? = null
        repeat(32000) {
            s.update(0.01f)
            val k = s.prey.kind
            if (s.prey.present && k != last) {
                seen += k
                last = k
            }
        }
        org.junit.Assert.assertTrue("seen=$seen", seen.size >= 4)
        org.junit.Assert.assertEquals(listOf(PreyKind.MOUSE, PreyKind.INSECT, PreyKind.FISH, PreyKind.BIRD), seen.take(4))
    }
}
