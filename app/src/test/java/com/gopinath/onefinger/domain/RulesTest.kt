package com.gopinath.onefinger.domain

import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.model.AdCounters
import com.gopinath.onefinger.data.repo.AccountRepository
import com.gopinath.onefinger.data.repo.ChallengeLinks
import com.gopinath.onefinger.monetization.AdPolicy
import com.gopinath.onefinger.monetization.Entitlement
import com.android.billingclient.api.Purchase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeedsAndPeriodsTest {
    @Test fun fnvMatchesServerVectors() {
        assertEquals(2166136261L, Seeds.fnv1a32(""))
        assertEquals(3826002220L, Seeds.fnv1a32("a"))
    }

    @Test fun dailySeedIsStableAndPerDay() {
        val a = Seeds.seedFor(GameId.TAP_RUSH, GameMode.DAILY, "2026-12-08")
        assertEquals(a, Seeds.seedFor(GameId.TAP_RUSH, GameMode.DAILY, "2026-12-08"))
        assertNotEquals(a, Seeds.seedFor(GameId.TAP_RUSH, GameMode.DAILY, "2026-12-09"))
    }

    @Test fun isoWeekEdgeCasesMatchServer() {
        assertEquals("2026-W53", Periods.week(LocalDate.of(2026, 12, 31)))
        assertEquals("2026-W53", Periods.week(LocalDate.of(2027, 1, 1)))
        assertEquals("2020-W53", Periods.week(LocalDate.of(2021, 1, 3)))
        assertEquals("2026-12", Periods.month(LocalDate.of(2026, 12, 8)))
    }

    @Test fun boardIds() {
        val d = LocalDate.of(2026, 12, 8)
        assertEquals("tap_rush__classic__weekly__2026-W50", Periods.boardId(GameId.TAP_RUSH, GameMode.CLASSIC, Periods.Period.WEEKLY, d))
        assertEquals("last_second__endless__alltime__all", Periods.boardId(GameId.LAST_SECOND, GameMode.ENDLESS, Periods.Period.ALL_TIME, d))
        assertEquals("number_blitz__daily__daily__2026-12-08", Periods.boardId(GameId.NUMBER_BLITZ, GameMode.DAILY, Periods.Period.DAILY, d))
    }

    @Test fun dailyResetCountdown() {
        val ms = Periods.msUntilNextDay(LocalDate.of(2026, 12, 8).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() + 3_600_000)
        assertEquals(23 * 3_600_000L, ms)
    }
}

class DailyChallengeTest {
    @Test fun rotationFollowsGameOrderFromEpoch() {
        assertEquals(GameId.TAP_RUSH, DailyChallengeRules.forDate(LocalDate.of(2026, 1, 1)).game)
        assertEquals(GameId.DONT_TOUCH_RED, DailyChallengeRules.forDate(LocalDate.of(2026, 1, 2)).game)
        assertEquals(GameId.TAP_RUSH, DailyChallengeRules.forDate(LocalDate.of(2026, 1, 11)).game)
        assertEquals(GameId.LAST_SECOND, DailyChallengeRules.forDate(LocalDate.of(2025, 12, 31)).game)
    }

    @Test fun everyoneGetsTheSameSeed() {
        val d = LocalDate.of(2026, 12, 8)
        val c = DailyChallengeRules.forDate(d)
        assertEquals(Seeds.seedFor(c.game, GameMode.DAILY, "2026-12-08"), c.seed)
        assertEquals(50, c.rewardCoins)
    }
}

class ScoreRulesTest {
    @Test fun capsScaleWithDuration() {
        assertEquals(50 + 60 * 30, ScoreRules.maxScore(GameId.TAP_RUSH, GameMode.TIME_ATTACK_30, 30_000))
        assertEquals(1850, ScoreRules.maxScore(GameId.TAP_RUSH, GameMode.CLASSIC, 30_000))
        assertEquals(5_000, ScoreRules.maxScore(GameId.REACTION_MASTER, GameMode.CLASSIC, 60_000))
        assertEquals(1000 * (60_000 / 1_400).toInt(), ScoreRules.maxScore(GameId.REACTION_MASTER, GameMode.ENDLESS, 60_000))
        assertEquals(3_000, ScoreRules.maxScore(GameId.LAST_SECOND, GameMode.DAILY, 40_000))
    }

    @Test fun validationVerdicts() {
        assertEquals(ScoreRules.Verdict.Ok, ScoreRules.check(GameId.TAP_RUSH, GameMode.CLASSIC, 900, 30_000, emptyMap()))
        assertEquals(ScoreRules.Verdict.Reject("over_cap"), ScoreRules.check(GameId.TAP_RUSH, GameMode.CLASSIC, 9_000, 30_000, emptyMap()))
        assertEquals(ScoreRules.Verdict.Reject("too_short"), ScoreRules.check(GameId.NUMBER_BLITZ, GameMode.CLASSIC, 10, 500, emptyMap()))
        assertEquals(ScoreRules.Verdict.Reject("negative"), ScoreRules.check(GameId.JUMP_OR_DIE, GameMode.CLASSIC, -1, 5_000, emptyMap()))
        assertEquals(
            ScoreRules.Verdict.Reject("inhuman_reaction"),
            ScoreRules.check(GameId.REACTION_MASTER, GameMode.CLASSIC, 4_500, 15_000, mapOf("rounds" to 5L, "bestMs" to 60L)),
        )
        assertEquals(ScoreRules.Verdict.Ok, ScoreRules.check(GameId.REACTION_MASTER, GameMode.CLASSIC, 3_900, 15_000, mapOf("rounds" to 5L, "bestMs" to 180L)))
    }
}

class PersonalBestAndRankingTest {
    @Test fun personalBest() {
        assertEquals(PersonalBest.Outcome(120, true, 120), PersonalBest.apply(null, 120))
        assertEquals(PersonalBest.Outcome(150, true, 30), PersonalBest.apply(120, 150))
        assertEquals(PersonalBest.Outcome(150, false, 0), PersonalBest.apply(150, 100))
        assertEquals(PersonalBest.Outcome(150, false, 0), PersonalBest.apply(150, 150))
    }

    @Test fun rankingUsesBestPerUserAndEarliestTieBreak() {
        val entries = listOf(
            Ranking.Entry("a", "A", 100, 5), Ranking.Entry("a", "A", 300, 9),
            Ranking.Entry("b", "B", 300, 4), Ranking.Entry("c", "C", 200, 1),
        )
        val ranked = Ranking.rank(entries)
        assertEquals(listOf("b", "a", "c"), ranked.map { it.second.uid })
        assertEquals(listOf(1, 2, 3), ranked.map { it.first })
        assertEquals(300, ranked[1].second.score)
        assertEquals(2, Ranking.rankOf(250, listOf(300, 200, 100)))
        assertEquals(1, Ranking.rankOf(500, listOf(300, 500)))
    }
}

class StreakAndAchievementsTest {
    private val d = LocalDate.of(2026, 12, 8)

    @Test fun streakExtendsKeepsAndRestarts() {
        val s1 = Streak.onPlay(Streak.State(0, null), d)
        assertEquals(1, s1.days)
        assertEquals(1, Streak.onPlay(s1, d).days)
        val s2 = Streak.onPlay(s1, d.plusDays(1))
        assertEquals(2, s2.days)
        assertEquals(1, Streak.onPlay(s2, d.plusDays(3)).days)
    }

    @Test fun streakRewardMatchesServer() {
        assertEquals(20, Streak.rewardFor(1))
        assertEquals(25, Streak.rewardFor(2))
        assertEquals(60, Streak.rewardFor(30))
    }

    @Test fun achievementsUnlockOnceFromContext() {
        val ctx = AchievementRules.Context(totalRuns = 10, perfectsInRun = 10, bestReactionMs = 190, bestGlobalRank = 42, dailyRankOne = false, streakDays = 7)
        val earned = AchievementRules.earned(ctx)
        assertEquals(
            setOf(Achievement.FIRST_GAME, Achievement.TEN_GAMES, Achievement.PERFECT_10, Achievement.SPEED_DEMON, Achievement.TOP_100, Achievement.WINNING_STREAK),
            earned,
        )
        assertEquals(setOf(Achievement.SPEED_DEMON), AchievementRules.newlyUnlocked(ctx, earned - Achievement.SPEED_DEMON))
        assertTrue(AchievementRules.newlyUnlocked(ctx, earned).isEmpty())
    }
}

class ChallengeLinksTest {
    @Test fun roundTripHttpsAndCustomScheme() {
        val link = ChallengeLinks.build("onefinger.example.com", "abc123", "tap_rush", 99L, 420, "Gopi T")
        assertEquals(ChallengeLinks.Parsed("abc123", "tap_rush", 99L, 420, "Gopi T"), ChallengeLinks.parse(link))
        assertEquals(ChallengeLinks.Parsed("x9", "last_second", -5L, 10, "A"), ChallengeLinks.parse("onefinger://challenge/x9?g=last_second&s=-5&t=10&n=A"))
    }

    @Test fun rejectsBadLinks() {
        assertNull(ChallengeLinks.parse("https://evil.example.com/other/abc?g=tap_rush&s=1"))
        assertNull(ChallengeLinks.parse("https://h/c/abc?g=tap_rush"))
        assertNull(ChallengeLinks.parse("not a link"))
        assertEquals("ABCD12", ChallengeLinks.parseInvite("https://h/i/ABCD12"))
        assertNull(ChallengeLinks.parseInvite("https://h/i/../../x"))
    }
}

class MonetizationRulesTest {
    @Test fun interstitialFrequencyCaps() {
        var c = AdCounters()
        val now = 10_000_000L
        repeat(2) { c = AdPolicy.onRunFinished(c) }
        assertFalse(AdPolicy.shouldShowInterstitial(c, now, premium = false, competitiveFlow = false))
        c = AdPolicy.onRunFinished(c)
        assertTrue(AdPolicy.shouldShowInterstitial(c, now, premium = false, competitiveFlow = false))
        assertFalse(AdPolicy.shouldShowInterstitial(c, now, premium = true, competitiveFlow = false))
        assertFalse(AdPolicy.shouldShowInterstitial(c, now, premium = false, competitiveFlow = true))
        c = AdPolicy.onInterstitialShown(c, now)
        repeat(3) { c = AdPolicy.onRunFinished(c) }
        assertFalse(AdPolicy.shouldShowInterstitial(c, now + 60_000, false, false)) // 4-minute gap
        assertTrue(AdPolicy.shouldShowInterstitial(c, now + AdPolicy.MIN_GAP_MS, false, false))
    }

    @Test fun quickRetriesGetAGracePeriod() {
        var c = AdCounters(runsSinceInterstitial = 5)
        c = AdPolicy.onRetry(c, msOnGameOver = 3_000)
        assertFalse(AdPolicy.shouldShowInterstitial(c, Long.MAX_VALUE, false, false))
        c = AdPolicy.consumeGrace(c); c = AdPolicy.consumeGrace(c)
        assertTrue(AdPolicy.shouldShowInterstitial(c, Long.MAX_VALUE, false, false))
        assertEquals(0, AdPolicy.onRetry(AdCounters(), 20_000).quickRetries)
    }

    @Test fun entitlementAndPurchaseValidation() {
        assertTrue(Entitlement.isPremium("active", 0, 5))
        assertTrue(Entitlement.isPremium("grace", 10, 5))
        assertFalse(Entitlement.isPremium("active", 4, 5))
        assertFalse(Entitlement.isPremium("expired", 0, 5))
        assertTrue(Entitlement.shouldVerify(Purchase.PurchaseState.PURCHASED, acknowledged = false))
        assertFalse(Entitlement.shouldVerify(Purchase.PurchaseState.PENDING, acknowledged = false))
        assertFalse(Entitlement.shouldVerify(Purchase.PurchaseState.PURCHASED, acknowledged = true))
    }
}

class UsernameRuleTest {
    @Test fun usernames() {
        assertTrue("Gopi_42".matches(AccountRepository.USERNAME))
        assertFalse("ab".matches(AccountRepository.USERNAME))
        assertFalse("has space".matches(AccountRepository.USERNAME))
        assertFalse("x".repeat(17).matches(AccountRepository.USERNAME))
        repeat(50) { assertTrue(AccountRepository.randomName().matches(AccountRepository.USERNAME)) }
    }
}
