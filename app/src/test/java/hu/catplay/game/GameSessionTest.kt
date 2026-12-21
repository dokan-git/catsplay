package hu.catplay.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameSessionTest {

    private fun session(cfg: GameConfig = GameConfig(), seed: Int = 1) =
        GameSession(cfg, Random(seed)).also { it.resize(2000f, 1000f) }

    @Test
    fun gameEndsAtConfiguredDuration_independentOfFrameRate() {
        for (dt in listOf(1f / 30f, 1f / 60f, 1f / 144f)) {
            val s = session(GameConfig(finaleGraceSec = 0f))
            var t = 0.0
            var frames = 0
            while (!s.finished && frames < 100_000) {
                s.update(dt); t += dt; frames++
            }
            assertTrue("dt=$dt", s.finished)
            assertEquals(300f, s.elapsed, 0.001f)
            // Legfeljebb egy képkockányit tér el a valós (összegzett) időtől.
            assertEquals(300.0, t, dt + 0.01)
        }
    }

    @Test
    fun irregularFramesStillEndAtDuration() {
        val s = session(GameConfig(gameDurationSec = 20f, finaleGraceSec = 0f))
        val r = Random(5)
        var t = 0.0
        while (!s.finished) {
            val dt = 0.004f + r.nextFloat() * 0.08f
            s.update(dt); t += dt
        }
        assertEquals(20.0, t, 0.09)
        assertEquals(20f, s.elapsed, 0.001f)
    }

    @Test
    fun defaultDurationIsFiveMinutes() {
        assertEquals(300f, GameConfig().gameDurationSec, 0f)
    }

    @Test
    fun finishedSessionIgnoresUpdatesAndTouches() {
        val s = session(GameConfig(gameDurationSec = 1f, finaleGraceSec = 0f))
        s.update(1.5f)
        assertTrue(s.finished)
        assertEquals(1f, s.elapsed, 1e-4f)
        val x = s.prey.x
        s.update(1f)
        assertEquals(x, s.prey.x, 0f)
        s.prey.placeAt(500f, 500f)
        assertEquals(TouchResult.IGNORED, s.touchDown(500f, 500f))
        assertEquals(0, s.catches)
    }

    @Test
    fun hugeFrameIsSplitIntoStableSteps() {
        val s = session(GameConfig(hideChance = 0f, coverChance = 0f, peekChance = 0f))
        s.update(5f)
        assertEquals(5f, s.elapsed, 1e-3f)
        assertTrue(s.prey.x in 0f..2000f && s.prey.y in 0f..1000f)
    }

    @Test
    fun simultaneousMultiTouchCountsASingleCatch() {
        val s = session(GameConfig(finaleGraceSec = 0f))
        s.prey.placeAt(1000f, 500f)
        val results = listOf(
            s.touchDown(1000f, 500f),
            s.touchDown(1010f, 505f),
            s.touchDown(990f, 495f),
        )
        assertEquals(TouchResult.HIT, results[0])
        assertEquals(TouchResult.IGNORED, results[1])
        assertEquals(TouchResult.IGNORED, results[2])
        assertEquals(1, s.catches)
        // Később, amikor az egér újra megjelent, új elkapás számít.
        var guard = 0
        while (!(s.prey.catchable) && guard++ < 60 * 20) s.update(1f / 60f)
        assertTrue(s.prey.catchable)
        assertEquals(TouchResult.HIT, s.touchDown(s.prey.x, s.prey.y))
        assertEquals(2, s.catches)
    }

    @Test
    fun missesAndFleesDoNotCountAsCatches() {
        val s = session(GameConfig(fleeChance = 1f))
        s.prey.placeAt(1000f, 500f)
        assertEquals(TouchResult.FLEE, s.touchDown(800f, 500f))
        assertEquals(TouchResult.IGNORED, s.touchDown(0f, 0f))
        assertEquals(0, s.catches)
    }

    @Test
    fun mouseIsActuallyCatchableByTappingItRepeatedly() {
        // A "macska" mindig az egér aktuális helyére koppint 20 mp alatt.
        val s = session(seed = 11)
        var t = 0f
        var lastTap = -10f
        while (t < 60f) {
            s.update(1f / 60f)
            t += 1f / 60f
            if (t - lastTap > 0.7f && s.prey.catchable) {
                s.touchDown(s.prey.x, s.prey.y)
                lastTap = t
            }
        }
        assertTrue("elkapások: ${s.catches}", s.catches >= 8)
    }

    @Test
    fun speedConfigurationFromSpeedEnum() {
        assertEquals(0.6f, GameConfig.forSpeed(Speed.SLOW).speedFactor, 0f)
        assertEquals(1.0f, GameConfig.forSpeed(Speed.MEDIUM).speedFactor, 0f)
        assertEquals(1.5f, GameConfig.forSpeed(Speed.FAST).speedFactor, 0f)
    }

    @Test
    fun defaultConfigIsValidAndBadConfigIsRejected() {
        GameConfig().validate()
        assertThrows(IllegalArgumentException::class.java) { GameConfig(hitRadius = 0.05f).validate() }
        assertThrows(IllegalArgumentException::class.java) { GameConfig(pauseMin = 3f, pauseMax = 1f).validate() }
        assertThrows(IllegalArgumentException::class.java) { GameConfig(fleeChance = 1.5f).validate() }
        assertThrows(IllegalArgumentException::class.java) { GameSession(GameConfig(gameDurationSec = 0f)) }
    }

    @Test
    fun playTimeIsFormatted() {
        assertEquals("5:00", formatPlayTime(300f))
        assertEquals("0:00", formatPlayTime(0f))
        assertEquals("1:05", formatPlayTime(65.4f))
        assertEquals("12:34", formatPlayTime(754f))
        assertFalse(formatPlayTime(-3f).startsWith("-"))
    }
}
