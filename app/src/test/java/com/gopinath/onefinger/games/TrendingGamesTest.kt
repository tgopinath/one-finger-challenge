package com.gopinath.onefinger.games

import com.gopinath.onefinger.core.engine.GameConfig
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameLogic
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.Rng
import com.gopinath.onefinger.core.engine.RunStatus
import com.gopinath.onefinger.domain.DailyChallengeRules
import com.gopinath.onefinger.domain.ScoreRules
import com.gopinath.onefinger.domain.TrendingPack
import com.gopinath.onefinger.games.chaipour.ChaiPourLogic
import com.gopinath.onefinger.games.chaipour.ChaiPourLogic.Verdict
import com.gopinath.onefinger.games.hitsix.HitSixLogic
import com.gopinath.onefinger.games.hitsix.HitSixLogic.Shot
import com.gopinath.onefinger.games.ladoocatch.LadooCatchLogic
import com.gopinath.onefinger.games.phonebalance.PhoneBalanceLogic
import com.gopinath.onefinger.games.rangolidots.RangoliDotsLogic
import com.gopinath.onefinger.games.reelrush.ReelRushLogic
import com.gopinath.onefinger.games.rickshawrush.RickshawRushLogic
import com.gopinath.onefinger.games.rickshawrush.RickshawRushLogic.Kind
import com.gopinath.onefinger.games.signalgo.SignalGoLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

private const val W = 1080f
private const val H = 2200f

/** Small phone, tall phone, tablet and a landscape window. */
private val SCREENS = listOf(720f to 1280f, 1080f to 2400f, 1600f to 2560f, 2400f to 1080f)

private val MODES = listOf(GameMode.CLASSIC, GameMode.TIME_ATTACK_30, GameMode.TIME_ATTACK_60, GameMode.ENDLESS)

private fun GameLogic.advance(ms: Long, step: Long = 16) {
    var left = ms
    while (left > 0 && status == RunStatus.Running) {
        val d = minOf(step, left)
        update(d)
        left -= d
    }
}

private fun <T : GameLogic> T.started(mode: GameMode = GameMode.CLASSIC, seed: Long = 42, w: Float = W, h: Float = H): T =
    apply { start(w, h, GameConfig(mode, seed)) }

/** Runs [bot] every 16 ms frame until the run ends or [maxMs] passes. */
private fun <T : GameLogic> T.play(maxMs: Long, bot: T.() -> Unit): T {
    while (status == RunStatus.Running && elapsedMs < maxMs) {
        update(16)
        if (status == RunStatus.Running) bot()
    }
    return this
}

private fun assertWithinCaps(g: GameLogic, mode: GameMode) {
    val r = g.result()
    val verdict = ScoreRules.check(r.gameId, mode, r.score, r.durationMs, r.stats)
    assertEquals("${r.gameId} $mode score ${r.score} in ${r.durationMs} ms", ScoreRules.Verdict.Ok, verdict)
}

// ---------- Strong reference players (prove the games are beatable and the caps are fair) ----------

private fun ChaiPourLogic.perfectBot() {
    when (phase) {
        ChaiPourLogic.Phase.Ready -> onTap(0f, 0f)
        ChaiPourLogic.Phase.Pouring -> if (fill >= target - pourRate() * 0.008f) onTap(0f, 0f)
        else -> Unit
    }
}

private fun HitSixLogic.perfectBot() {
    if (phase == HitSixLogic.Phase.Delivery && elapsedMs - phaseStartMs >= (HitSixLogic.SWEET * deliveryMs).toLong()) onTap(0f, 0f)
}

private fun ReelRushLogic.perfectBot() {
    val c = cards.firstOrNull { !it.handled && it.topic == trend && it.top + cardHeight > feedTop } ?: return
    onTap(width / 2, maxOf(c.top, feedTop) + 1f)
}

private fun LadooCatchLogic.greedyBot() {
    val next = drops.filter { it.kind != LadooCatchLogic.Kind.Chilli && it.y < plateY }.maxByOrNull { it.y } ?: return
    if (next.column != column) onTap(columnCenter(next.column), plateY)
}

private fun SignalGoLogic.politeBot() {
    if (phase == SignalGoLogic.Phase.Green && elapsedMs - signalAtMs >= 120) onTap(0f, 0f)
}

private fun RangoliDotsLogic.memoryBot() {
    if (phase == RangoliDotsLogic.Phase.Input) {
        val d = dots[pattern[entered]]
        onTap(d.x, d.y)
    }
}

private var lastPhoneTap = -1_000L
private fun PhoneBalanceLogic.balanceBot() {
    if (elapsedMs - lastPhoneTap < 120) return
    val predicted = angle + spin * 0.25f
    if (abs(predicted) > 2f) {
        onTap(if (predicted > 0) width * 0.75f else width * 0.25f, height / 2)
        lastPhoneTap = elapsedMs
    }
}

/** Steers to the neighbouring lane with the most clear road ahead. */
private fun RickshawRushLogic.driverBot() {
    if (abs(playerX - laneCenter(lane)) > 1f) return // finish the current swerve first
    val pb = playerBox()
    fun clearance(l: Int): Float {
        val ahead = things.filter { it.lane == l && it.kind != Kind.Token }.map { box(it) }.filter { it.top < pb.bottom + laneWidth * 0.1f }
        if (ahead.any { it.bottom > pb.top - laneWidth * 0.05f }) return -1f // beside or just in front: blocked
        return ahead.minOfOrNull { pb.top - it.bottom } ?: Float.MAX_VALUE
    }
    val options = listOf(lane, lane - 1, lane + 1).filter { it in 0 until RickshawRushLogic.LANES }
    val best = options.maxByOrNull { clearance(it) }!!
    if (best != lane && clearance(best) > clearance(lane)) onTap(if (best < lane) 1f else width - 1f, height / 2)
}

class ChaiPourTest {
    @Test fun judgingAndPoints() {
        assertEquals(Verdict.Perfect, ChaiPourLogic.judge(0.70f, 0.70f, 0.05f))
        assertEquals(Verdict.Good, ChaiPourLogic.judge(0.74f, 0.70f, 0.05f))
        assertEquals(Verdict.Under, ChaiPourLogic.judge(0.60f, 0.70f, 0.05f))
        assertEquals(Verdict.Over, ChaiPourLogic.judge(0.80f, 0.70f, 0.05f))
        assertEquals(Verdict.Spill, ChaiPourLogic.judge(1f, 0.70f, 0.05f))
        assertEquals(10, ChaiPourLogic.pointsFor(Verdict.Perfect, 0f, 0.05f, 0))
        assertEquals(20, ChaiPourLogic.pointsFor(Verdict.Perfect, 0f, 0.05f, 9)) // streak bonus caps at +10
        assertEquals(9, ChaiPourLogic.pointsFor(Verdict.Good, 0.0f, 0.05f, 0))
        assertEquals(3, ChaiPourLogic.pointsFor(Verdict.Good, 0.05f, 0.05f, 0))
        assertEquals(0, ChaiPourLogic.pointsFor(Verdict.Over, 0.2f, 0.05f, 3))
    }

    @Test fun pourGetsFasterAndBandNarrower() {
        var rate = 0f; var tol = 1f
        for (a in 0..40) {
            assertTrue(ChaiPourLogic.pourRate(a) >= rate); rate = ChaiPourLogic.pourRate(a)
            assertTrue(ChaiPourLogic.tolerance(a) <= tol); tol = ChaiPourLogic.tolerance(a)
        }
        assertTrue(rate <= 0.9f && tol >= 0.035f && tol > ChaiPourLogic.PERFECT)
    }

    @Test fun stoppingOnTheLineIsPerfect() {
        val g = ChaiPourLogic().started()
        g.onTap(0f, 0f)
        assertEquals(ChaiPourLogic.Phase.Pouring, g.phase)
        while (g.fill < g.target - 0.004f) g.advance(4, 4)
        g.onTap(0f, 0f)
        assertEquals(Verdict.Perfect, g.lastVerdict)
        assertEquals(10, g.hud.score)
        g.advance(ChaiPourLogic.RESULT_MS + 20)
        assertEquals(ChaiPourLogic.Phase.Ready, g.phase)
        assertEquals(1, g.attempt)
    }

    @Test fun overflowSpillsALifeAndTimedModesHaveNoLives() {
        val g = ChaiPourLogic().started()
        g.onTap(0f, 0f)
        g.advance(5_000)
        assertEquals(Verdict.Spill, g.lastVerdict)
        assertEquals(2, g.hud.lives)
        val t = ChaiPourLogic().started(GameMode.TIME_ATTACK_30)
        assertNull(t.hud.lives)
        t.onTap(0f, 0f); t.advance(5_000)
        assertEquals(RunStatus.Running, t.status)
    }

    @Test fun perfectPlayerStaysUnderTheCap() {
        for (m in MODES) {
            val g = ChaiPourLogic().started(m).play(120_000) { perfectBot() }
            assertTrue(g.hud.score >= TrendingPack.goal(GameId.CHAI_POUR))
            assertWithinCaps(g, m)
        }
    }
}

class HitSixTest {
    @Test fun timingWindows() {
        assertEquals(Shot.Six, HitSixLogic.shotFor(0))
        assertEquals(Shot.Six, HitSixLogic.shotFor(-35))
        assertEquals(Shot.Four, HitSixLogic.shotFor(60))
        assertEquals(Shot.Single, HitSixLogic.shotFor(-120))
        assertEquals(Shot.Out, HitSixLogic.shotFor(200))
        assertEquals(Shot.Out, HitSixLogic.shotFor(-500))
    }

    @Test fun deliveriesGetQuickerAndSlowerBallsAreSlower() {
        var prev = Long.MAX_VALUE
        for (b in 0..60) { val d = HitSixLogic.deliveryMs(b, false); assertTrue(d <= prev); prev = d }
        assertTrue(prev >= 700)
        assertTrue(HitSixLogic.deliveryMs(10, true) > HitSixLogic.deliveryMs(10, false))
    }

    @Test fun perfectSwingIsASixAndNoSwingIsAWicket() {
        val g = HitSixLogic().started()
        g.advance(HitSixLogic.RUNUP_MS + 16)
        assertEquals(HitSixLogic.Phase.Delivery, g.phase)
        g.advance((HitSixLogic.SWEET * g.deliveryMs).toLong() - (g.elapsedMs - g.phaseStartMs), 1)
        g.onTap(0f, 0f)
        assertEquals(Shot.Six, g.lastShot)
        assertEquals(6, g.hud.score)
        // Next ball: leave it.
        g.advance(HitSixLogic.RESULT_MS + HitSixLogic.RUNUP_MS + 3_000)
        assertEquals(Shot.Out, g.lastShot)
        assertEquals(2, g.hud.lives)
    }

    @Test fun threeWicketsEndTheInnings() {
        val g = HitSixLogic().started()
        g.advance(60_000)
        assertEquals(RunStatus.Over, g.status)
        assertEquals(3, g.outs)
        assertEquals(0, g.hud.score)
    }

    @Test fun perfectBatterStaysUnderTheCap() {
        for (m in MODES) {
            val g = HitSixLogic().started(m).play(120_000) { perfectBot() }
            assertTrue(g.hud.score >= TrendingPack.goal(GameId.HIT_SIX))
            assertWithinCaps(g, m)
        }
    }
}

class RickshawRushTest {
    @Test fun tapsSwerveOneLaneWithinTheRoad() {
        assertEquals(0, RickshawRushLogic.laneAfterTap(1, 10f, W))
        assertEquals(2, RickshawRushLogic.laneAfterTap(1, W - 10f, W))
        assertEquals(0, RickshawRushLogic.laneAfterTap(0, 10f, W))
        assertEquals(2, RickshawRushLogic.laneAfterTap(2, W - 10f, W))
    }

    @Test fun fairnessRule() {
        // Never block all three lanes.
        assertFalse(RickshawRushLogic.isFair(emptyMap(), mapOf(0 to Kind.Cow, 1 to Kind.Cow, 2 to Kind.Cow)))
        // From an open road, a row that leaves only an edge lane strands the far edge.
        assertFalse(RickshawRushLogic.isFair(emptyMap(), mapOf(0 to Kind.Cow, 1 to Kind.Cow)))
        assertTrue(RickshawRushLogic.isFair(emptyMap(), mapOf(0 to Kind.Cow, 2 to Kind.Pothole)))
        // Can't squeeze past a bus into its lane.
        assertFalse(RickshawRushLogic.isFair(mapOf(1 to Kind.Bus, 2 to Kind.Cow), mapOf(0 to Kind.Cow, 2 to Kind.Cow)))
        assertTrue(RickshawRushLogic.isFair(mapOf(1 to Kind.Cow, 2 to Kind.Cow), mapOf(0 to Kind.Cow, 2 to Kind.Cow)))
    }

    @Test fun everyGeneratedRowIsFair() {
        for (seed in 1L..5L) {
            val g = RickshawRushLogic().started(GameMode.ENDLESS, seed)
            var previous = emptyMap<Int, Kind>()
            var seen = 0
            repeat(15_000) {
                g.update(16)
                if (g.rowsSpawned != seen) {
                    assertTrue("seed $seed row ${g.lastRow} after $previous", RickshawRushLogic.isFair(previous, g.lastRow))
                    previous = g.lastRow
                    seen = g.rowsSpawned
                }
                // Keep the observer alive: clear anything about to reach it.
                g.things.removeAll { it.kind != Kind.Token && it.y > g.playerY - g.laneWidth * 2 }
            }
            assertTrue(seen > 100)
            assertTrue(g.status == RunStatus.Running)
        }
    }

    @Test fun speedRampsAndScoreIsMetresPlusTokens() {
        assertTrue(RickshawRushLogic.speedFactor(60_000) > RickshawRushLogic.speedFactor(0))
        assertTrue(RickshawRushLogic.rowGapFactor(60_000) < RickshawRushLogic.rowGapFactor(0))
        assertEquals(10, RickshawRushLogic.metres(H, H))
        assertEquals(25, RickshawRushLogic.scoreFor(H * 1.5f, H, 2))
    }

    @Test fun bumpingAnObstacleEndsTheRide() {
        val g = RickshawRushLogic().started()
        g.things += RickshawRushLogic.Thing(999, g.lane, g.playerY - g.laneWidth * 2, Kind.Cow)
        g.advance(3_000)
        assertEquals(RunStatus.Over, g.status)
        assertEquals(Kind.Cow, g.crashedInto)
    }

    @Test fun tokensScoreFive() {
        val g = RickshawRushLogic().started()
        g.things += RickshawRushLogic.Thing(999, g.lane, g.playerY - g.laneWidth, Kind.Token)
        g.advance(800)
        assertEquals(1, g.tokens)
        assertEquals(RickshawRushLogic.scoreFor(g.distance, H, 1), g.hud.score)
    }

    @Test fun aCarefulDriverSurvivesAndStaysUnderTheCap() {
        for ((i, m) in MODES.withIndex()) for (seed in 1L..3L) {
            val (w, h) = SCREENS[(i + seed.toInt()) % SCREENS.size]
            val g = RickshawRushLogic().started(m, seed, w, h).play(60_000) { driverBot() }
            assertTrue("$m seed $seed ${w}x$h crashed at ${g.elapsedMs} ms", g.elapsedMs >= minOf(30_000L, m.timeLimitMs ?: 30_000L))
            assertWithinCaps(g, m)
        }
    }
}

class PhoneBalanceTest {
    @Test fun tapsPushBackFromTheTappedSide() {
        assertTrue(PhoneBalanceLogic.nudgeFor(1) < 0)
        assertTrue(PhoneBalanceLogic.nudgeFor(-1) > 0)
        val g = PhoneBalanceLogic().started()
        val before = g.spin
        g.onTap(W * 0.9f, H / 2)
        assertEquals(before - PhoneBalanceLogic.NUDGE, g.spin, 0.001f)
    }

    @Test fun leftAloneItDrops() {
        val g = PhoneBalanceLogic().started()
        g.advance(20_000)
        assertEquals(RunStatus.Over, g.status)
        assertTrue(g.elapsedMs < 8_000)
    }

    @Test fun getsWobblierAndBuzziesHarder() {
        assertTrue(PhoneBalanceLogic.stiffness(60_000) > PhoneBalanceLogic.stiffness(0))
        assertTrue(PhoneBalanceLogic.buzzInterval(60_000) < PhoneBalanceLogic.buzzInterval(0))
        assertTrue(PhoneBalanceLogic.buzzStrength(60_000) > PhoneBalanceLogic.buzzStrength(0))
        assertEquals(103, PhoneBalanceLogic.scoreFor(10_000, 1))
    }

    @Test fun aSteadyHandSurvivesAndStaysUnderTheCap() {
        for (m in MODES) for ((w, h) in SCREENS) {
            lastPhoneTap = -1_000
            val g = PhoneBalanceLogic().started(m, 7, w, h).play(60_000) { balanceBot() }
            assertTrue("$m dropped at ${g.elapsedMs}", g.elapsedMs >= minOf(30_000L, m.timeLimitMs ?: 30_000L))
            assertTrue(g.buzzesSurvived > 0)
            assertWithinCaps(g, m)
        }
    }
}

class ReelRushTest {
    @Test fun pointsAndSpeed() {
        assertEquals(10, ReelRushLogic.pointsFor(0))
        assertEquals(30, ReelRushLogic.pointsFor(25))
        assertTrue(ReelRushLogic.speedFactor(60_000) > ReelRushLogic.speedFactor(0))
    }

    private fun ReelRushLogic.waitForCard(matching: Boolean): ReelRushLogic.Card {
        repeat(2_000) {
            cards.firstOrNull { !it.handled && (it.topic == trend) == matching && it.top > feedTop && it.top + cardHeight < height }?.let { return it }
            update(16)
        }
        error("no card")
    }

    @Test fun likingTheTrendScoresAndWrongTopicCostsALife() {
        val g = ReelRushLogic().started(seed = 3)
        val hot = g.waitForCard(true)
        g.onTap(W / 2, hot.top + 5f)
        assertTrue(hot.likedAtMs >= 0)
        assertEquals(10, g.hud.score)
        val cold = g.waitForCard(false)
        if (!g.inGrace(cold.topic)) {
            g.onTap(W / 2, cold.top + 5f)
            assertEquals(2, g.hud.lives)
            assertEquals(0, g.combo)
        }
    }

    @Test fun lettingATrendingReelScrollAwayCostsALife() {
        val g = ReelRushLogic().started(seed = 5)
        g.advance(120_000)
        assertEquals(RunStatus.Over, g.status)
        assertEquals(3, g.mistakes)
    }

    @Test fun trendKeepsChanging() {
        val g = ReelRushLogic().started(GameMode.TIME_ATTACK_60, seed = 9)
        val seen = HashSet<ReelRushLogic.Topic>()
        g.play(60_000) { seen += trend; perfectBot() }
        assertTrue(seen.size >= 3)
    }

    @Test fun perfectScrollerStaysUnderTheCap() {
        for (m in MODES) for ((w, h) in SCREENS) {
            val g = ReelRushLogic().started(m, 11, w, h).play(90_000) { perfectBot() }
            assertTrue(g.hud.score >= TrendingPack.goal(GameId.REEL_RUSH))
            assertWithinCaps(g, m)
        }
    }
}

class LadooCatchTest {
    @Test fun columnsAndPoints() {
        assertEquals(0, LadooCatchLogic.columnFor(0f, W))
        assertEquals(4, LadooCatchLogic.columnFor(W, W))
        assertEquals(2, LadooCatchLogic.columnFor(W / 2, W))
        assertEquals(2, LadooCatchLogic.pointsFor(LadooCatchLogic.Kind.Ladoo, 0))
        assertEquals(5, LadooCatchLogic.pointsFor(LadooCatchLogic.Kind.Ladoo, 40))
        assertEquals(10, LadooCatchLogic.pointsFor(LadooCatchLogic.Kind.Golden, 0))
        assertEquals(0, LadooCatchLogic.pointsFor(LadooCatchLogic.Kind.Chilli, 0))
    }

    @Test fun rampsUp() {
        assertTrue(LadooCatchLogic.fallFactor(60_000) > LadooCatchLogic.fallFactor(0))
        assertTrue(LadooCatchLogic.spawnIntervalMs(60_000) < LadooCatchLogic.spawnIntervalMs(0))
        assertTrue(LadooCatchLogic.chilliChance(60_000) > LadooCatchLogic.chilliChance(0))
    }

    @Test fun catchingDroppingAndChillies() {
        val g = LadooCatchLogic().started()
        g.drops.clear()
        g.drops += LadooCatchLogic.Drop(900, 0, g.plateY - H * 0.2f, LadooCatchLogic.Kind.Ladoo)
        g.onTap(g.columnCenter(0), 0f)
        g.advance(500)
        assertEquals(1, g.caught)
        assertEquals(2, g.hud.score)
        // A chilli straight onto the plate costs a life.
        g.drops.clear()
        g.drops += LadooCatchLogic.Drop(901, 0, g.plateY - H * 0.1f, LadooCatchLogic.Kind.Chilli)
        g.advance(400)
        assertEquals(2, g.hud.lives)
        // A ladoo in another column falls past.
        g.drops.clear()
        g.drops += LadooCatchLogic.Drop(902, 4, g.plateY, LadooCatchLogic.Kind.Ladoo)
        g.advance(800)
        assertEquals(1, g.dropped)
        assertEquals(1, g.hud.lives)
    }

    @Test fun greedyCatcherStaysUnderTheCap() {
        for (m in MODES) for ((w, h) in SCREENS) {
            val g = LadooCatchLogic().started(m, 4, w, h).play(90_000) { greedyBot() }
            assertTrue(g.caught > 10)
            assertWithinCaps(g, m)
        }
    }
}

class SignalGoTest {
    @Test fun pointsAndWindow() {
        assertEquals(100, SignalGoLogic.pointsFor(0, 900))
        assertEquals(10, SignalGoLogic.pointsFor(900, 900))
        assertEquals(55, SignalGoLogic.pointsFor(450, 900))
        var prev = Long.MAX_VALUE
        for (r in 0..50) { val w = SignalGoLogic.windowMs(r); assertTrue(w <= prev); prev = w }
        assertTrue(prev >= 420)
    }

    @Test fun jumpingTheSignalCostsALife() {
        val g = SignalGoLogic().started()
        g.onTap(0f, 0f)
        assertEquals(SignalGoLogic.Outcome.Jumped, g.lastOutcome)
        assertEquals(2, g.hud.lives)
    }

    @Test fun reactingOnGreenScoresAndWaitingTooLongHonks() {
        val g = SignalGoLogic().started()
        while (g.phase == SignalGoLogic.Phase.Red) g.update(16)
        assertEquals(SignalGoLogic.Phase.Green, g.phase) // round 0 is never a walk round
        g.advance(200, 1)
        g.onTap(0f, 0f)
        assertEquals(SignalGoLogic.Outcome.Go, g.lastOutcome)
        assertEquals(SignalGoLogic.pointsFor(g.lastReactionMs, SignalGoLogic.windowMs(0)), g.hud.score)
        g.advance(SignalGoLogic.RESULT_MS + 20)
        while (g.phase == SignalGoLogic.Phase.Red) g.update(16)
        g.advance(1_200)
        assertEquals(SignalGoLogic.Outcome.Honked, g.lastOutcome)
        assertEquals(2, g.hud.lives)
    }

    @Test fun inhumanReactionCountsAsJump() {
        val g = SignalGoLogic().started()
        while (g.phase == SignalGoLogic.Phase.Red) g.update(1)
        g.onTap(0f, 0f)
        assertEquals(SignalGoLogic.Outcome.Jumped, g.lastOutcome)
    }

    @Test fun holdingThroughTheWalkSignEarnsABonus() {
        val g = SignalGoLogic().started(GameMode.ENDLESS, seed = 2)
        var walked = false
        g.play(120_000) {
            if (phase == SignalGoLogic.Phase.Walk) walked = true
            politeBot()
        }
        assertTrue(walked)
        assertTrue(g.status == RunStatus.Running) // the polite driver never loses a life
        assertEquals(3, g.hud.lives)
    }

    @Test fun fastStarterStaysUnderTheCap() {
        for (m in MODES) {
            val g = SignalGoLogic().started(m).play(120_000) { if (phase == SignalGoLogic.Phase.Green && elapsedMs - signalAtMs >= SignalGoLogic.MIN_HUMAN_MS) onTap(0f, 0f) }
            assertTrue(g.hud.score >= TrendingPack.goal(GameId.SIGNAL_GO))
            assertWithinCaps(g, m)
        }
    }
}

class RangoliDotsTest {
    @Test fun lengthGridAndPace() {
        assertEquals(3, RangoliDotsLogic.lengthFor(0))
        assertEquals(8, RangoliDotsLogic.lengthFor(5))
        assertEquals(RangoliDotsLogic.MAX_LENGTH, RangoliDotsLogic.lengthFor(100))
        assertEquals(3, RangoliDotsLogic.gridFor(4))
        assertEquals(4, RangoliDotsLogic.gridFor(5))
        assertEquals(5, RangoliDotsLogic.gridFor(8))
        assertTrue(RangoliDotsLogic.showMs(10) < RangoliDotsLogic.showMs(0))
        assertEquals(15, RangoliDotsLogic.bonusFor(3))
    }

    @Test fun repeatingThePatternScoresAndGrows() {
        val g = RangoliDotsLogic().started()
        assertEquals(3, g.pattern.size)
        while (g.phase == RangoliDotsLogic.Phase.Show) g.update(16)
        for (i in g.pattern) { val d = g.dots[i]; g.onTap(d.x, d.y) }
        assertEquals(3 * RangoliDotsLogic.DOT_POINTS + RangoliDotsLogic.bonusFor(3), g.hud.score)
        g.advance(RangoliDotsLogic.SUCCESS_MS + 20)
        assertEquals(4, g.pattern.size)
    }

    @Test fun wrongDotAndTimeoutCostLives() {
        val g = RangoliDotsLogic().started()
        while (g.phase == RangoliDotsLogic.Phase.Show) g.update(16)
        val wrong = g.dots.indices.first { it != g.pattern[0] }
        g.onTap(g.dots[wrong].x, g.dots[wrong].y)
        assertEquals(2, g.hud.lives)
        g.advance(RangoliDotsLogic.FAIL_MS + 20)
        assertEquals(3, g.pattern.size) // same length again
        while (g.phase == RangoliDotsLogic.Phase.Show) g.update(16)
        g.advance(RangoliDotsLogic.INPUT_TIMEOUT_MS + 20)
        assertEquals(1, g.hud.lives)
    }

    @Test fun tapsBetweenDotsAreIgnored() {
        val g = RangoliDotsLogic().started()
        while (g.phase == RangoliDotsLogic.Phase.Show) g.update(16)
        g.onTap(1f, 1f)
        assertEquals(3, g.hud.lives)
        assertEquals(0, g.entered)
    }

    @Test fun gridFitsEveryScreenWithoutOverlappingTargets() {
        for ((w, h) in SCREENS) for (n in 3..5) {
            val s = RangoliDotsLogic.gridSpacing(w, h, n)
            val half = (n - 1) * s * 1.4142f / 2
            assertTrue("${w}x$h n=$n", half <= w / 2 && h * 0.56f - half >= h * 0.25f && h * 0.56f + half <= h)
            assertTrue(s * 0.42f * 2 < s) // hit circles never overlap
        }
    }

    @Test fun perfectMemoryStaysUnderTheCap() {
        for (m in MODES) {
            val g = RangoliDotsLogic().started(m).play(120_000) { memoryBot() }
            assertTrue(g.cleared >= 5)
            assertWithinCaps(g, m)
        }
    }
}

class TrendingPackTest {
    private fun bests(vararg pairs: Pair<GameId, Int>) = pairs.associate { "${it.first.key}|classic" to it.second }

    @Test fun packHasEightGamesWithGoalsAndRules() {
        assertEquals(8, TrendingPack.games.size)
        assertEquals(TrendingPack.games.toSet(), TrendingPack.goals.keys)
        for (g in TrendingPack.games) assertNotNull(ScoreRules.rules[g])
        for (g in GameId.entries) assertNotNull("$g has no score rule", ScoreRules.rules[g])
        for (g in GameId.entries) assertEquals(g, GameId.fromKey(g.key))
    }

    @Test fun firstThreeOpenAndEachGoalOpensTheNext() {
        val none = emptyMap<String, Int>()
        assertEquals(3, TrendingPack.unlockedCount(none))
        assertTrue(TrendingPack.isUnlocked(GameId.CHAI_POUR, none))
        assertTrue(TrendingPack.isUnlocked(GameId.REEL_RUSH, none))
        assertFalse(TrendingPack.isUnlocked(GameId.LADOO_CATCH, none))
        assertTrue(TrendingPack.isUnlocked(GameId.TAP_RUSH, none)) // classic games never lock
        assertEquals(GameId.LADOO_CATCH, TrendingPack.nextLocked(none))
        assertEquals(1, TrendingPack.goalsToUnlock(GameId.LADOO_CATCH, none))
        assertEquals(5, TrendingPack.goalsToUnlock(GameId.RANGOLI_DOTS, none))

        // Below the goal doesn't count; reaching it in any game does.
        val almost = bests(GameId.HIT_SIX to TrendingPack.goal(GameId.HIT_SIX) - 1)
        assertEquals(3, TrendingPack.unlockedCount(almost))
        val one = bests(GameId.HIT_SIX to TrendingPack.goal(GameId.HIT_SIX))
        assertEquals(4, TrendingPack.unlockedCount(one))
        assertEquals(listOf(GameId.LADOO_CATCH), TrendingPack.newlyUnlocked(none, one))
        assertTrue(TrendingPack.newlyUnlocked(one, one).isEmpty())
        assertEquals("Reach 1 more Trending goal to open", TrendingPack.lockHint(GameId.SIGNAL_GO, one))

        // Any mode counts.
        val ta = mapOf("${GameId.CHAI_POUR.key}|time_attack_60" to 999)
        assertTrue(TrendingPack.isCleared(ta, GameId.CHAI_POUR))

        val all = TrendingPack.games.associate { "${it.key}|endless" to TrendingPack.goal(it) }
        assertEquals(8, TrendingPack.unlockedCount(all))
        assertNull(TrendingPack.nextLocked(all))
    }

    @Test fun dailyRotationNeverPicksAPackGameAndIsUnchanged() {
        assertEquals(10, DailyChallengeRules.ORDER.size)
        assertEquals(GameId.LAST_SECOND, DailyChallengeRules.ORDER.last())
        var d = LocalDate.of(2026, 1, 1)
        repeat(1000) {
            assertFalse(DailyChallengeRules.forDate(d).game in TrendingPack)
            d = d.plusDays(1)
        }
        assertEquals(GameId.TAP_RUSH, DailyChallengeRules.forDate(LocalDate.of(2027, 1, 1).minusDays(365)).game)
    }

    /** Random tapping on every screen size and mode: never crashes, always ends or keeps a clock. */
    @Test fun fuzzEveryTrendingGame() {
        val makers: List<() -> GameLogic> = listOf(
            ::ChaiPourLogic, ::HitSixLogic, ::RickshawRushLogic, ::PhoneBalanceLogic,
            ::ReelRushLogic, ::LadooCatchLogic, ::SignalGoLogic, ::RangoliDotsLogic,
        )
        for (make in makers) for (m in MODES) for ((w, h) in SCREENS) {
            val g = make().started(m, 77, w, h)
            val r = Rng(w.toLong() * 31 + m.ordinal)
            var guard = 0
            while (g.status == RunStatus.Running && g.elapsedMs < 180_000 && guard++ < 50_000) {
                g.update(r.int(1, 40).toLong())
                if (r.chance(0.08f)) g.onTap(r.range(0f, w), r.range(0f, h))
                g.drainEvents()
            }
            assertTrue(g.hud.score >= 0)
            m.timeLimitMs?.let { assertTrue(g.elapsedMs <= it) }
            assertWithinCaps(g, m)
            if (g.status == RunStatus.Over && g.canContinue) {
                g.continueRun()
                assertEquals(RunStatus.Running, g.status)
                g.advance(500)
            }
        }
    }

    @Test fun sameSeedSameRun() {
        fun run(seed: Long) = ReelRushLogic().started(GameMode.TIME_ATTACK_30, seed).play(30_000) { perfectBot() }.hud.score
        assertEquals(run(5), run(5))
        fun ride(seed: Long) = RickshawRushLogic().started(GameMode.ENDLESS, seed).let { g -> g.advance(4_000); g.things.map { it.lane to it.kind } }
        assertEquals(ride(8), ride(8))
    }
}

