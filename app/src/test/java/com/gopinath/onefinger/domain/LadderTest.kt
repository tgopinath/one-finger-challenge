package com.gopinath.onefinger.domain

import com.gopinath.onefinger.core.engine.RunStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LadderTest {
    /** Common phone canvas sizes (portrait, in pixels). */
    private val screens = listOf(1080f to 2200f, 720f to 1400f, 1440f to 2960f)

    @Test fun ladderHasOneThousandDeterministicLevels() {
        val a = (1..Ladder.SIZE).map { Ladder.level(it) }
        val b = (1..Ladder.SIZE).map { Ladder.level(it) }
        assertEquals(1000, a.size)
        assertEquals(a, b)
        assertEquals(a.size, a.map { it.seed }.toSet().size)
        for (i in 1 until a.size) assertNotEquals("levels ${i} and ${i + 1} repeat a game", a[i - 1].game, a[i].game)
        Ladder.games.forEach { g -> assertTrue("$g appears", a.count { it.game == g } > 120) }
    }

    @Test fun everyLevelIsBeatableOnEveryScreenAndNeedsRealPlay() {
        for ((w, h) in screens) {
            for (n in 1..Ladder.SIZE) {
                val level = Ladder.level(n)
                val t = Ladder.targets(level, w, h)
                assertTrue("level $n target must be positive", t.one > 0)
                assertTrue("level $n stars ordered", t.one <= t.two && t.two <= t.three)
                // Verified: an independent replay of the reference run reaches 3 stars (so also 1 and 2).
                val replay = LadderBot.play(level, w, h)
                assertEquals("level $n on ${w}x$h", 3, t.stars(replay))
                // Not free: doing nothing never clears a level.
                assertEquals("idle run clears level $n", 0, t.stars(idleScore(level, w, h)))
            }
        }
    }

    @Test fun oneStarShareRisesAcrossTheLadder() {
        assertEquals(0.45f, Ladder.oneStarShare(1), 1e-4f)
        assertEquals(0.90f, Ladder.oneStarShare(1000), 1e-4f)
        assertTrue(Ladder.oneStarShare(500) > Ladder.oneStarShare(100))
    }

    @Test fun clearedCountsConsecutiveLevels() {
        assertEquals(0, Ladder.cleared(emptyMap()))
        assertEquals(2, Ladder.cleared(mapOf("1" to 1, "2" to 3, "4" to 2)))
    }

    private fun idleScore(level: Ladder.Level, w: Float, h: Float): Int {
        val g = Ladder.create(level.game)
        g.start(w, h, level.config)
        var guard = 0
        while (g.status == RunStatus.Running && guard++ < 200_000) g.update(16)
        return g.result().score
    }
}
