package com.gopinath.onefinger.games

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Box
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameConfig
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameLogic
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.Geometry
import com.gopinath.onefinger.core.engine.Rng
import com.gopinath.onefinger.core.engine.RunStatus
import com.gopinath.onefinger.games.ballescape.BallEscapeLogic
import com.gopinath.onefinger.games.dontouchred.DontTouchRedLogic
import com.gopinath.onefinger.games.jumpordie.JumpOrDieLogic
import com.gopinath.onefinger.games.lastsecond.LastSecondLogic
import com.gopinath.onefinger.games.numberblitz.NumberBlitzLogic
import com.gopinath.onefinger.games.perfectdrop.PerfectDropLogic
import com.gopinath.onefinger.games.prismhop.PrismHopLogic
import com.gopinath.onefinger.games.reaction.ReactionMasterLogic
import com.gopinath.onefinger.games.stackmaster.StackMasterLogic
import com.gopinath.onefinger.games.taprush.TapRushLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val W = 1080f
private const val H = 2200f

private fun GameLogic.advance(ms: Long, step: Long = 16) {
    var left = ms
    while (left > 0 && status == RunStatus.Running) {
        val d = minOf(step, left)
        update(d)
        left -= d
    }
}

private fun <T : GameLogic> T.started(mode: GameMode = GameMode.CLASSIC, seed: Long = 42): T = apply { start(W, H, GameConfig(mode, seed)) }

class EngineTest {
    @Test fun rngIsDeterministicPerSeed() {
        val a = Rng(7); val b = Rng(7); val c = Rng(8)
        val sa = List(20) { a.nextLong() }
        assertEquals(sa, List(20) { b.nextLong() })
        assertFalse(sa == List(20) { c.nextLong() })
    }

    @Test fun rngRangesStayInBounds() {
        val r = Rng(1)
        repeat(10_000) {
            val f = r.nextFloat(); assertTrue(f >= 0f && f < 1f)
            val i = r.int(3, 9); assertTrue(i in 3..8)
        }
    }

    @Test fun difficultyCurvesAreMonotonicAndBounded() {
        assertEquals(750f, Difficulty.linear(0, 750f, 300f, 30_000), 0.01f)
        assertEquals(300f, Difficulty.linear(60_000, 750f, 300f, 30_000), 0.01f)
        var prev = Float.MAX_VALUE
        for (p in 0..100) {
            val v = Difficulty.asymptotic(p / 10f, 900f, 280f, 1.4f)
            assertTrue(v <= prev && v >= 280f)
            prev = v
        }
        assertEquals(20f, Difficulty.stepped(25, 10f, 5f, 10, 20f), 0.01f)
    }

    @Test fun collisionHelpers() {
        assertTrue(Geometry.pointInCircle(5f, 5f, 0f, 0f, 8f))
        assertFalse(Geometry.pointInCircle(6f, 6f, 0f, 0f, 8f))
        assertTrue(Geometry.circleIntersectsBox(10f, 10f, 3f, Box(12f, 0f, 20f, 20f)))
        assertFalse(Geometry.circleIntersectsBox(5f, 10f, 3f, Box(12f, 0f, 20f, 20f)))
        assertEquals(5f to 8f, Geometry.overlap(0f, 8f, 5f, 12f))
        assertNull(Geometry.overlap(0f, 4f, 5f, 12f))
    }

    @Test fun timeAttackClockEndsRunExactlyAtLimit() {
        val g = TapRushLogic().started(GameMode.TIME_ATTACK_60)
        g.advance(59_990)
        assertEquals(RunStatus.Running, g.status)
        g.advance(1_000)
        assertEquals(RunStatus.Over, g.status)
        assertEquals(60_000, g.elapsedMs)
        assertEquals(0L, g.hud.timeLeftMs)
    }

    @Test fun largeFrameStepsAreClamped() {
        val g = TapRushLogic().started()
        g.update(5_000) // e.g. after a hitch; must not skip 5 s of gameplay
        assertEquals(BaseGame.MAX_STEP_MS, g.elapsedMs)
    }

    @Test fun sameSeedGivesSameRun() {
        fun run(): List<Pair<Float, Float>> {
            val g = TapRushLogic().started(GameMode.DAILY, seed = 99)
            g.advance(5_000)
            return g.targets.map { it.x to it.y }
        }
        assertEquals(run(), run())
    }
}

class TapRushTest {
    @Test fun classicLastsThirtySeconds() {
        val g = TapRushLogic().started()
        g.advance(31_000)
        assertEquals(RunStatus.Over, g.status)
        assertEquals(30_000, g.elapsedMs)
    }

    @Test fun hitScoresWithComboAndSkullPenalises() {
        val g = TapRushLogic().started()
        assertEquals(10, TapRushLogic.pointsFor(0))
        assertEquals(30, TapRushLogic.pointsFor(15))
        var hits = 0
        var guard = 0
        val gains = ArrayList<Int>()
        while (hits < 3 && guard++ < 2000) {
            g.advance(16)
            val t = g.targets.firstOrNull { !it.danger } ?: continue
            val before = g.hud.score
            g.onTap(t.x, t.y)
            gains += g.hud.score - before
            hits++
        }
        assertEquals(3, g.combo)
        assertEquals(listOf(10, 12, 14), gains)
        // Tap a skull when one appears.
        guard = 0
        while (guard++ < 5000) {
            g.advance(16)
            val s = g.targets.firstOrNull { it.danger } ?: continue
            val before = g.hud.score
            g.onTap(s.x, s.y)
            assertEquals(0, g.combo)
            assertEquals((before - TapRushLogic.SKULL_PENALTY).coerceAtLeast(0), g.hud.score)
            assertTrue(g.drainEvents().contains(GameEvent.Fail))
            break
        }
    }

    @Test fun difficultyRampsSpawnAndLifetime() {
        val g = TapRushLogic().started()
        val early = g.spawnIntervalMs() to g.lifetimeMs()
        g.advance(25_000)
        assertTrue(g.spawnIntervalMs() < early.first)
        assertTrue(g.lifetimeMs() < early.second)
    }

    @Test fun endlessUsesLivesForMisses() {
        val g = TapRushLogic().started(GameMode.ENDLESS)
        assertEquals(3, g.hud.lives)
        assertNull(g.hud.timeLeftMs)
        g.advance(120_000)
        assertEquals(RunStatus.Over, g.status) // never tapped → three expiries end it
        assertTrue(g.misses >= 3)
    }
}

class DontTouchRedTest {
    @Test fun redTapEndsRunImmediately() {
        val g = DontTouchRedLogic().started()
        var guard = 0
        while (guard++ < 5000) {
            g.advance(16)
            val red = g.circles.firstOrNull { it.kind == DontTouchRedLogic.Kind.Red } ?: continue
            g.onTap(red.x, red.y)
            break
        }
        assertEquals(RunStatus.Over, g.status)
    }

    @Test fun goodTapsScoreAndFadedCirclesCostLives() {
        val g = DontTouchRedLogic().started()
        var guard = 0
        while (g.tapped < 5 && guard++ < 5000) {
            g.advance(16)
            val c = g.circles.firstOrNull { it.kind != DontTouchRedLogic.Kind.Red } ?: continue
            g.onTap(c.x, c.y)
        }
        assertEquals(5, g.tapped)
        assertTrue(g.hud.score in 5..10)
        assertEquals(2, DontTouchRedLogic.pointsFor(0.06f))
        assertEquals(1, DontTouchRedLogic.pointsFor(0.1f))
        g.advance(60_000)
        assertEquals(RunStatus.Over, g.status)
        assertEquals(0, g.hud.lives)
    }

    @Test fun getsFasterOverTime() {
        val g = DontTouchRedLogic().started()
        val i0 = g.spawnIntervalMs(); val r0 = g.redChance()
        g.advance(30_000)
        if (g.status == RunStatus.Running) {
            assertTrue(g.spawnIntervalMs() < i0)
            assertTrue(g.redChance() > r0)
        }
    }
}

class PerfectDropTest {
    @Test fun perfectDropKeepsWidthAndMultiplies() {
        val g = PerfectDropLogic().started()
        val top = g.stack.last()
        val pts1 = g.resolveLanding(top.left, top.width)
        assertEquals(1 + 2 * 1, pts1)
        val pts2 = g.resolveLanding(g.stack.last().left, g.stack.last().width)
        assertEquals(1 + 2 * 2, pts2)
        assertEquals(top.width, g.stack.last().width, 0.01f)
        repeat(5) { g.resolveLanding(g.stack.last().left, g.stack.last().width) }
        assertEquals(PerfectDropLogic.pointsFor(true, 7), 1 + 2 * 5) // multiplier caps at ×5
    }

    @Test fun offsetDropSlicesOverhang() {
        val g = PerfectDropLogic().started()
        val top = g.stack.last()
        val shift = top.width * 0.25f
        val pts = g.resolveLanding(top.left + shift, top.width)
        assertEquals(1, pts)
        assertEquals(top.width - shift, g.stack.last().width, 0.5f)
        assertEquals(1, g.debris.size)
        assertEquals(0, g.perfectStreak)
    }

    @Test fun missingTheStackEndsTheGame() {
        val g = PerfectDropLogic().started()
        val top = g.stack.last()
        assertEquals(-1, g.resolveLanding(top.right + 10f, top.width))
    }

    @Test fun tapDropsBlockWhichFallsAndLands() {
        val g = PerfectDropLogic().started()
        g.advance(300)
        g.onTap(0f, 0f)
        assertEquals(PerfectDropLogic.Phase.Falling, g.phase)
        g.advance(3_000)
        assertTrue(g.status == RunStatus.Over || g.placed >= 1)
    }
}

class StackMasterTest {
    @Test fun perfectLockScoresBonusAndRegrows() {
        val g = StackMasterLogic().started()
        val base = g.layers.last()
        // Narrow first, then 4 perfects should regrow.
        assertEquals(1, g.lock(base.left + base.width * 0.3f, base.width))
        val narrow = g.layers.last().width
        repeat(3) { assertEquals(1 + StackMasterLogic.PERFECT_BONUS, g.lock(g.layers.last().left, g.layers.last().width)) }
        assertEquals(narrow, g.layers.last().width, 0.01f)
        g.lock(g.layers.last().left, g.layers.last().width)
        assertTrue(g.layers.last().width > narrow)
        assertEquals(4, g.perfectRun)
    }

    @Test fun missEndsRunViaTap() {
        val g = StackMasterLogic().started()
        // The slider starts off-screen; tapping immediately misses the tower.
        g.onTap(0f, 0f)
        assertEquals(RunStatus.Over, g.status)
    }

    @Test fun speedIncreasesWithHeight() {
        val g = StackMasterLogic().started()
        val s0 = g.speed()
        repeat(20) { g.lock(g.layers.last().left, g.layers.last().width) }
        assertTrue(g.speed() > s0)
        assertEquals(20, g.towerHeight)
    }
}

class PrismHopTest {
    @Test fun gateColourLookupWraps() {
        val gate = PrismHopLogic.Gate(100f, 10f, intArrayOf(0, 1, 2, 3), 0f, 0f)
        val bandW = W / 4 * 2
        assertEquals(0, gate.colorAt(bandW * 0.5f, W))
        assertEquals(1, gate.colorAt(bandW * 1.5f, W))
        assertEquals(3, gate.colorAt(-bandW * 0.5f, W))
    }

    @Test fun wrongColourEndsRunMatchingColourPasses() {
        val g = PrismHopLogic().started()
        val gate = g.gates.first()
        val bandW = W / 4 * 2
        val x = ((gate.offset % (bandW * 4)) + bandW * 0.5f + bandW * 4) % (bandW * 4)
        val colourAtX = gate.colorAt(x, W)
        g.placeBall(x, gate.y, colourAtX)
        g.checkCollisions()
        assertEquals(RunStatus.Running, g.status)
        val other = PrismHopLogic().started()
        val og = other.gates.first()
        other.placeBall(x, og.y, (og.colorAt(x, W) + 1) % 4)
        other.checkCollisions()
        assertEquals(RunStatus.Over, other.status)
    }

    @Test fun blazeSmashesOneWrongGateThenEnds() {
        val g = PrismHopLogic().started()
        g.igniteBlaze()
        val gate = g.gates.first()
        val x = W / 2
        g.placeBall(x, gate.y, (gate.colorAt(x, W) + 1) % 4)
        g.checkCollisions()
        assertEquals(RunStatus.Running, g.status)
        assertTrue(gate.smashed)
        assertFalse(g.blazing)
        assertEquals(1, g.smashes)
        val next = g.gates.first { !it.smashed }
        g.placeBall(x, next.y, (next.colorAt(x, W) + 1) % 4)
        g.checkCollisions()
        assertEquals(RunStatus.Over, g.status)
    }

    @Test fun cleanStreakIgnitesBlaze() {
        val g = PrismHopLogic().started()
        val x = W / 2
        repeat(PrismHopLogic.BLAZE_STREAK) {
            val gate = g.gates.first { !it.passed }
            g.setTapsSinceGate(1)
            g.placeBall(x, gate.y + gate.thickness + g.ballRadius * 2, 0)
            g.checkCollisions()
        }
        assertTrue(g.blazing)
        assertEquals(0, g.streak)
    }

    @Test fun messyPassResetsStreak() {
        val g = PrismHopLogic().started()
        val x = W / 2
        val a = g.gates.first { !it.passed }
        g.setTapsSinceGate(1); g.placeBall(x, a.y + a.thickness + g.ballRadius * 2, 0); g.checkCollisions()
        assertEquals(1, g.streak)
        val b = g.gates.first { !it.passed }
        g.setTapsSinceGate(PrismHopLogic.CLEAN_TAPS + 1); g.placeBall(x, b.y + b.thickness + g.ballRadius * 2, 0); g.checkCollisions()
        assertEquals(0, g.streak)
    }

    @Test fun fallingOffTheBottomEndsRun() {
        val g = PrismHopLogic().started()
        g.onTap(0f, 0f)
        g.advance(5_000)
        assertEquals(RunStatus.Over, g.status)
    }

    @Test fun ballWaitsUntilFirstTap() {
        val g = PrismHopLogic().started()
        val y = g.ballY
        g.advance(2_000)
        assertEquals(y, g.ballY, 0.001f)
        assertEquals(RunStatus.Running, g.status)
    }
}

class ReactionMasterTest {
    private fun ReactionMasterLogic.waitForSignal() {
        var guard = 0
        while (phase != ReactionMasterLogic.Phase.Signal && guard++ < 1000) advance(10, 10)
    }

    @Test fun reactionTimeIsMeasuredFromSignal() {
        val g = ReactionMasterLogic().started()
        g.waitForSignal()
        g.advance(240, 10)
        g.onTap(0f, 0f)
        assertEquals(240L, g.lastMs)
        assertEquals(760, g.hud.score)
    }

    @Test fun earlyTapIsFalseStart() {
        val g = ReactionMasterLogic().started()
        g.advance(100, 10)
        g.onTap(0f, 0f)
        assertEquals(ReactionMasterLogic.Phase.FalseStart, g.phase)
        assertEquals(1, g.falseStarts)
        assertEquals(0, g.hud.score)
    }

    @Test fun inhumanTapCountsAsFalseStart() {
        val g = ReactionMasterLogic().started()
        g.waitForSignal()
        g.advance(50, 10)
        g.onTap(0f, 0f)
        assertEquals(1, g.falseStarts)
        assertTrue(g.times.isEmpty())
    }

    @Test fun fiveRoundsThenAverageAndBest() {
        val g = ReactionMasterLogic().started()
        val delays = listOf(200L, 300L, 250L, 400L, 350L)
        for (d in delays) {
            g.waitForSignal()
            g.advance(d, 10)
            g.onTap(0f, 0f)
            g.advance(ReactionMasterLogic.RESULT_MS + 20, 10)
        }
        assertEquals(RunStatus.Over, g.status)
        assertEquals(200L, g.bestMs)
        assertEquals(300L, g.averageMs)
        assertEquals(delays.sumOf { 1000 - it }.toInt(), g.result().score)
        assertEquals(200L, g.result().stats["bestMs"])
    }

    @Test fun pointsFormula() {
        assertEquals(1000, ReactionMasterLogic.pointsFor(0))
        assertEquals(0, ReactionMasterLogic.pointsFor(1500))
        assertEquals(785, ReactionMasterLogic.pointsFor(215))
    }
}

class BallEscapeTest {
    @Test fun wallCollisionEndsRun() {
        val g = BallEscapeLogic().started()
        g.placeBall(g.wallAt(g.ballY, true) - 1f, g.ballY)
        assertTrue(g.collides())
        g.placeBall((g.wallAt(g.ballY, true) + g.wallAt(g.ballY, false)) / 2, g.ballY)
        assertFalse(g.collides())
    }

    @Test fun withoutTappingTheBallCrashes() {
        val g = BallEscapeLogic().started()
        g.advance(20_000)
        assertEquals(RunStatus.Over, g.status)
        assertNotNull(g.crashedAt)
    }

    @Test fun tapFlipsDirection() {
        val g = BallEscapeLogic().started()
        val d = g.dir
        g.onTap(0f, 0f)
        assertEquals(-d, g.dir)
    }

    @Test fun corridorNarrowsWithDistance() {
        val g = BallEscapeLogic().started()
        assertTrue(g.corridorWidth(g.ballY + H * 20) < g.corridorWidth(g.ballY))
    }

    @Test fun scoreIsMetresPlusCoins() {
        val g = BallEscapeLogic().started()
        g.advance(500)
        assertEquals(g.metres + g.coinsTaken * BallEscapeLogic.COIN_POINTS, g.hud.score)
    }
}

class NumberBlitzTest {
    private fun NumberBlitzLogic.tapValue(v: Int) {
        val t = tiles.first { it.value == v }
        onTap(t.x, t.y)
    }

    @Test fun ascendingOrderScoresAndClearsBoard() {
        val g = NumberBlitzLogic().started()
        g.advance(2_000)
        val n = g.tiles.size
        assertEquals(5, n)
        for (v in 1..n) g.tapValue(v)
        assertEquals(n * NumberBlitzLogic.NUMBER_POINTS + NumberBlitzLogic.BOARD_BONUS, g.hud.score)
        assertEquals(2, g.board)
        assertEquals(6, g.tiles.size)
    }

    @Test fun wrongTapPenalises() {
        val g = NumberBlitzLogic().started()
        g.advance(2_000)
        g.tapValue(1)
        val before = g.boardTimeLeftMs!!
        g.tapValue(3)
        assertEquals(1, g.wrongTaps)
        assertEquals(0, g.hud.score) // 10 − 15 clamps at 0
        assertTrue(g.boardTimeLeftMs!! <= before - NumberBlitzLogic.WRONG_TIME_PENALTY_MS)
    }

    @Test fun boardTimeoutEndsClassicButNotTimeAttack() {
        val g = NumberBlitzLogic().started()
        g.advance(30_000)
        assertEquals(RunStatus.Over, g.status)
        val t = NumberBlitzLogic().started(GameMode.TIME_ATTACK_30)
        assertNull(t.boardTimeLeftMs)
        t.advance(20_000)
        assertEquals(RunStatus.Running, t.status)
    }

    @Test fun boardsGetTighter() {
        val g = NumberBlitzLogic()
        assertTrue(g.msPerNumber(10) < g.msPerNumber(1))
        assertEquals(16, g.countFor(40))
    }
}

class JumpOrDieTest {
    @Test fun jumpClearsSpikeAndIdleRunnerCrashes() {
        val g = JumpOrDieLogic().started()
        g.clearObstacles()
        val s = g.runnerSize
        val spikeX = g.distance + g.runnerX + s * 2
        g.addObstacle(JumpOrDieLogic.Obstacle(JumpOrDieLogic.Kind.Spike, Box(spikeX, g.groundY - s * 0.8f, spikeX + s * 0.8f, g.groundY)))
        g.advance(2_000)
        assertEquals(RunStatus.Over, g.status)

        val j = JumpOrDieLogic().started()
        j.clearObstacles()
        val sx = j.distance + j.runnerX + s * 3
        j.addObstacle(JumpOrDieLogic.Obstacle(JumpOrDieLogic.Kind.Spike, Box(sx, j.groundY - s * 0.8f, sx + s * 0.8f, j.groundY)))
        // Jump when the spike is about one third of a jump length ahead.
        var guard = 0
        while (guard++ < 500 && (sx - (j.distance + j.runnerX)) > j.jumpLength() * 0.35f) j.advance(16)
        j.onTap(0f, 0f)
        j.advance(1_500)
        assertEquals(RunStatus.Running, j.status)
        assertEquals(1, j.jumps)
    }

    @Test fun oneTapIsOneFixedJump() {
        val g = JumpOrDieLogic().started()
        g.clearObstacles()
        g.onTap(0f, 0f)
        g.onTap(0f, 0f) // mid-air tap is only buffered
        var peak = 0f
        repeat(100) { g.advance(10, 10); peak = maxOf(peak, g.runnerLift) }
        val expectedPeak = (g.runnerSize / 0.07f) * 1.55f * 1.55f / (2 * 5.2f)
        assertEquals(expectedPeak, peak, expectedPeak * 0.08f)
    }

    @Test fun pitKillsGroundedRunner() {
        val g = JumpOrDieLogic().started()
        g.clearObstacles()
        val x = g.distance + g.runnerX - g.runnerSize
        g.addObstacle(JumpOrDieLogic.Obstacle(JumpOrDieLogic.Kind.Pit, Box(x, g.groundY, x + g.runnerSize * 3, H)))
        assertTrue(g.checkCrash())
        assertTrue(g.fellInPit)
    }

    @Test fun speedRampsAndScoreIsDistance() {
        val g = JumpOrDieLogic().started()
        g.clearObstacles()
        val s0 = g.speed()
        g.advance(30_000)
        assertTrue(g.speed() > s0)
        assertEquals(g.metres, g.hud.score)
    }
}

class LastSecondTest {
    @Test fun scoringByDistanceFromTarget() {
        val g = LastSecondLogic().started()
        assertEquals(5_000L, g.targetMs)
        g.advance(4_960, 10)
        g.onTap(0f, 0f)
        assertEquals(40L, g.lastDiffMs)
        assertEquals(960, g.hud.score)
    }

    @Test fun digitsHideAfterThreshold() {
        val g = LastSecondLogic().started()
        g.advance(2_000, 10)
        assertTrue(g.digitsVisible)
        g.advance(1_500, 10)
        assertFalse(g.digitsVisible)
    }

    @Test fun overrunStopsAutomaticallyWithZero() {
        val g = LastSecondLogic().started()
        g.advance(5_000 + LastSecondLogic.OVERRUN_MS + 50, 10)
        assertEquals(LastSecondLogic.Phase.Result, g.phase)
        assertEquals(0, g.hud.score)
    }

    @Test fun threeRoundsEndWithTenSecondTarget() {
        val g = LastSecondLogic().started()
        repeat(3) { r ->
            if (r == 2) assertEquals(10_000L, g.targetMs)
            g.advance(g.targetMs, 10)
            g.onTap(0f, 0f)
            g.advance(LastSecondLogic.RESULT_MS + 20, 10)
        }
        assertEquals(RunStatus.Over, g.status)
        assertEquals(3, g.diffs.size)
        assertTrue(g.result().score >= 2_900)
    }

    @Test fun timerFormatting() {
        assertEquals("10.00", LastSecondLogic.format(10_000))
        assertEquals("4.96", LastSecondLogic.format(4_960))
        assertEquals(1000, LastSecondLogic.pointsFor(0))
        assertEquals(0, LastSecondLogic.pointsFor(2_000))
    }
}

class ContinueRulesTest {
    @Test fun continueOnlyOnceAndNotForRoundGames() {
        val g = DontTouchRedLogic().started(GameMode.ENDLESS)
        g.advance(120_000)
        assertTrue(g.canContinue)
        g.continueRun()
        assertEquals(RunStatus.Running, g.status)
        g.advance(120_000)
        assertFalse(g.canContinue)
        assertTrue(g.result().continued)

        val r = ReactionMasterLogic().started()
        r.advance(60_000)
        assertFalse(r.canContinue)
    }

    @Test fun noContinueInDaily() {
        val g = DontTouchRedLogic().started(GameMode.DAILY)
        g.advance(120_000)
        assertFalse(g.canContinue)
    }
}
