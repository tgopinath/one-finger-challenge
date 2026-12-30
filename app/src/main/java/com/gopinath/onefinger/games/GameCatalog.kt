package com.gopinath.onefinger.games

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameLogic
import com.gopinath.onefinger.games.ballescape.BallEscapeLogic
import com.gopinath.onefinger.games.ballescape.BallEscapeRenderer
import com.gopinath.onefinger.games.dontouchred.DontTouchRedLogic
import com.gopinath.onefinger.games.dontouchred.DontTouchRedRenderer
import com.gopinath.onefinger.games.jumpordie.JumpOrDieLogic
import com.gopinath.onefinger.games.jumpordie.JumpOrDieRenderer
import com.gopinath.onefinger.games.lastsecond.LastSecondLogic
import com.gopinath.onefinger.games.lastsecond.LastSecondRenderer
import com.gopinath.onefinger.games.numberblitz.NumberBlitzLogic
import com.gopinath.onefinger.games.numberblitz.NumberBlitzRenderer
import com.gopinath.onefinger.games.perfectdrop.PerfectDropLogic
import com.gopinath.onefinger.games.perfectdrop.PerfectDropRenderer
import com.gopinath.onefinger.games.prismhop.PrismHopLogic
import com.gopinath.onefinger.games.prismhop.PrismHopRenderer
import com.gopinath.onefinger.games.reaction.ReactionMasterLogic
import com.gopinath.onefinger.games.reaction.ReactionMasterRenderer
import com.gopinath.onefinger.games.stackmaster.StackMasterLogic
import com.gopinath.onefinger.games.stackmaster.StackMasterRenderer
import com.gopinath.onefinger.games.taprush.TapRushLogic
import com.gopinath.onefinger.games.taprush.TapRushRenderer
import com.gopinath.onefinger.games.chaipour.ChaiPourLogic
import com.gopinath.onefinger.games.chaipour.ChaiPourRenderer
import com.gopinath.onefinger.games.hitsix.HitSixLogic
import com.gopinath.onefinger.games.hitsix.HitSixRenderer
import com.gopinath.onefinger.games.ladoocatch.LadooCatchLogic
import com.gopinath.onefinger.games.ladoocatch.LadooCatchRenderer
import com.gopinath.onefinger.games.phonebalance.PhoneBalanceLogic
import com.gopinath.onefinger.games.phonebalance.PhoneBalanceRenderer
import com.gopinath.onefinger.games.rangolidots.RangoliDotsLogic
import com.gopinath.onefinger.games.rangolidots.RangoliDotsRenderer
import com.gopinath.onefinger.games.reelrush.ReelRushLogic
import com.gopinath.onefinger.games.reelrush.ReelRushRenderer
import com.gopinath.onefinger.games.rickshawrush.RickshawRushLogic
import com.gopinath.onefinger.games.rickshawrush.RickshawRushRenderer
import com.gopinath.onefinger.games.signalgo.SignalGoLogic
import com.gopinath.onefinger.games.signalgo.SignalGoRenderer

enum class Category(val label: String) { Reflex("Reflex"), Precision("Precision"), Survival("Survival"), Brain("Brain"), Trending("Trending") }

class GameInfo(
    val id: GameId,
    val title: String,
    val tagline: String,
    val instructions: List<String>,
    val category: Category,
    val difficulty: Int, // 1–3
    val averageSeconds: Int,
    val accent: Color,
    val accent2: Color,
    val isNew: Boolean = false,
    val popular: Boolean = false,
    val scoreUnit: String = "pts",
    val create: () -> GameLogic,
    val render: DrawScope.(GameLogic, TextMeasurer) -> Unit,
    val thumbnail: DrawScope.(Float) -> Unit,
)

object GameCatalog {
    val all: List<GameInfo> = listOf(
        GameInfo(
            GameId.TAP_RUSH, "Tap Rush", "Hit every target. Skip the skulls.",
            listOf("Tap targets before their ring runs out.", "Chain hits for a combo bonus.", "Skulls cost 15 points; missed targets cost 5.", "Classic lasts 30 seconds."),
            Category.Reflex, 1, 30, Color(0xFF22D3EE), Color(0xFFE879F9), popular = true,
            create = { TapRushLogic() }, render = { g, t -> with(TapRushRenderer) { render(g as TapRushLogic, t) } },
            thumbnail = { with(TapRushRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.DONT_TOUCH_RED, "Don't Touch Red", "Green and blue only. Red ends it all.",
            listOf("Tap green and blue circles before they fade.", "Small circles are worth double.", "Let a circle fade and you lose a life.", "Touch red once and the run is over."),
            Category.Reflex, 2, 40, Color(0xFF22C55E), Color(0xFFEF4444), popular = true,
            create = { DontTouchRedLogic() }, render = { g, t -> with(DontTouchRedRenderer) { render(g as DontTouchRedLogic, t) } },
            thumbnail = { with(DontTouchRedRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.PERFECT_DROP, "Perfect Drop", "Release the block. Land it clean.",
            listOf("A block rides the crane. Tap to drop it.", "Anything hanging over the edge is sliced off.", "Perfect drops multiply your points up to ×5.", "Miss the stack and it's over."),
            Category.Precision, 2, 45, Color(0xFFF59E0B), Color(0xFF7C3AED),
            create = { PerfectDropLogic() }, render = { g, t -> with(PerfectDropRenderer) { render(g as PerfectDropLogic, t) } },
            thumbnail = { with(PerfectDropRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.PRISM_HOP, "Prism Hop", "Hop through your colour only.",
            listOf("Tap to hop upward.", "Pass gates only through the band that matches your ball.", "Grab a prism to change colour.", "Clear 5 gates in a row with 1 or 2 hops each and your ball blazes white: it smashes the next wrong gate.", "Wrong colour or falling off the bottom ends the run."),
            Category.Survival, 3, 40, Color(0xFFF472B6), Color(0xFF22D3EE), isNew = true, popular = true,
            create = { PrismHopLogic() }, render = { g, t -> with(PrismHopRenderer) { render(g as PrismHopLogic, t) } },
            thumbnail = { with(PrismHopRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.REACTION_MASTER, "Reaction Master", "Wait for green. Then be faster than everyone.",
            listOf("Wait while the screen is red.", "Tap the instant it turns green.", "Tapping early is a false start and scores 0.", "Five rounds; faster means more points."),
            Category.Reflex, 1, 25, Color(0xFF16A34A), Color(0xFF991B1B),
            scoreUnit = "pts",
            create = { ReactionMasterLogic() }, render = { g, t -> with(ReactionMasterRenderer) { render(g as ReactionMasterLogic, t) } },
            thumbnail = { with(ReactionMasterRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.STACK_MASTER, "Stack Master", "Lock every layer. Build to the sky.",
            listOf("Platforms slide in from alternating sides.", "Tap to lock the platform on the tower.", "Misaligned parts break off.", "Four perfect locks in a row regrow the platform."),
            Category.Precision, 2, 50, Color(0xFF2DD4BF), Color(0xFF6366F1), popular = true,
            create = { StackMasterLogic() }, render = { g, t -> with(StackMasterRenderer) { render(g as StackMasterLogic, t) } },
            thumbnail = { with(StackMasterRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.BALL_ESCAPE, "Ball Escape", "Zig-zag out of the maze.",
            listOf("The ball climbs on its own.", "Tap to flip its direction.", "Avoid walls and blocks.", "Coins are worth 5 points each."),
            Category.Survival, 2, 45, Color(0xFFA3E635), Color(0xFF059669), isNew = true,
            create = { BallEscapeLogic() }, render = { g, t -> with(BallEscapeRenderer) { render(g as BallEscapeLogic, t) } },
            thumbnail = { with(BallEscapeRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.NUMBER_BLITZ, "Number Blitz", "1, 2, 3… as fast as you can.",
            listOf("Tap the numbers in ascending order.", "Each board adds numbers and shrinks the clock.", "Wrong taps cost 15 points and a second.", "Clear boards for a 50-point bonus."),
            Category.Brain, 2, 45, Color(0xFF818CF8), Color(0xFF22D3EE), isNew = true,
            create = { NumberBlitzLogic() }, render = { g, t -> with(NumberBlitzRenderer) { render(g as NumberBlitzLogic, t) } },
            thumbnail = { with(NumberBlitzRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.JUMP_OR_DIE, "Jump or Die", "One tap. One jump. Keep running.",
            listOf("You run automatically.", "Tap once to jump spikes, crates and pits.", "Stay on the ground under red bars.", "Your score is the distance you cover."),
            Category.Survival, 2, 50, Color(0xFFFB923C), Color(0xFFF43F5E), popular = true, scoreUnit = "m",
            create = { JumpOrDieLogic() }, render = { g, t -> with(JumpOrDieRenderer) { render(g as JumpOrDieLogic, t) } },
            thumbnail = { with(JumpOrDieRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.LAST_SECOND, "Last Second", "Stop the clock on the dot.",
            listOf("Tap to stop the clock at the target time.", "The digits disappear after a few seconds.", "Every millisecond off costs a point.", "Three rounds: 5.00, a surprise, then 10.00."),
            Category.Precision, 3, 35, Color(0xFFFBBF24), Color(0xFF52525B),
            create = { LastSecondLogic() }, render = { g, t -> with(LastSecondRenderer) { render(g as LastSecondLogic, t) } },
            thumbnail = { with(LastSecondRenderer) { thumbnail(it) } },
        ),
        // Trending pack: original games on everyday Indian internet culture. Unlocks: domain.TrendingPack.
        GameInfo(
            GameId.CHAI_POUR, "Chai Pour", "Pour the perfect cutting chai.",
            listOf("Tap once to start pouring, tap again to stop.", "Stop on the yellow line for a perfect pour.", "Perfect pours in a row are worth more.", "Too little, too much or a spill costs a life."),
            Category.Trending, 1, 40, Color(0xFFD97706), Color(0xFFFDE68A),
            create = { ChaiPourLogic() }, render = { g, t -> with(ChaiPourRenderer) { render(g as ChaiPourLogic, t) } },
            thumbnail = { with(ChaiPourRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.HIT_SIX, "Sixer Time", "Time the swing. Clear the rope.",
            listOf("Tap as the ball reaches the white ring.", "Spot on is a six, close is a four, a little off is a single.", "A bad swing or no swing loses a wicket.", "Three wickets and the innings is over."),
            Category.Trending, 2, 45, Color(0xFF16A34A), Color(0xFF38BDF8), scoreUnit = "runs",
            create = { HitSixLogic() }, render = { g, t -> with(HitSixRenderer) { render(g as HitSixLogic, t) } },
            thumbnail = { with(HitSixRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.REEL_RUSH, "Reel Rush", "Like what's trending. Skip the rest.",
            listOf("The banner shows what's trending now.", "Tap every reel with that topic before it scrolls away.", "Liking the wrong topic or missing a trending reel costs a life.", "The trend changes every few reels."),
            Category.Trending, 2, 45, Color(0xFFF43F5E), Color(0xFF8B5CF6),
            create = { ReelRushLogic() }, render = { g, t -> with(ReelRushRenderer) { render(g as ReelRushLogic, t) } },
            thumbnail = { with(ReelRushRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.LADOO_CATCH, "Ladoo Catch", "Catch the sweets. Dodge the chillies.",
            listOf("Tap a column to slide the plate there.", "Catch every ladoo; golden ones are worth 10.", "Dropping a ladoo or catching a chilli costs a life.", "Catch streaks add bonus points."),
            Category.Trending, 1, 45, Color(0xFFF59E0B), Color(0xFFF472B6),
            create = { LadooCatchLogic() }, render = { g, t -> with(LadooCatchRenderer) { render(g as LadooCatchLogic, t) } },
            thumbnail = { with(LadooCatchRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.SIGNAL_GO, "Signal Go", "First off the line when it turns green.",
            listOf("Tap the moment the signal turns green.", "Tapping on red or on an amber flicker jumps the signal.", "When the walk sign lights up, don't tap until it ends.", "The green window shrinks every round."),
            Category.Trending, 2, 40, Color(0xFF22C55E), Color(0xFFEF4444),
            create = { SignalGoLogic() }, render = { g, t -> with(SignalGoRenderer) { render(g as SignalGoLogic, t) } },
            thumbnail = { with(SignalGoRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.RICKSHAW_RUSH, "Rickshaw Rush", "Weave through traffic. Don't bump.",
            listOf("Tap the left half to swerve left, the right half to swerve right.", "Dodge cows, potholes and buses.", "Grab tokens for 5 points each.", "The road keeps getting faster. One bump ends the ride."),
            Category.Trending, 2, 50, Color(0xFFFACC15), Color(0xFF15803D), scoreUnit = "m",
            create = { RickshawRushLogic() }, render = { g, t -> with(RickshawRushRenderer) { render(g as RickshawRushLogic, t) } },
            thumbnail = { with(RickshawRushRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.PHONE_BALANCE, "Don't Drop the Phone", "Keep it standing on one finger.",
            listOf("The phone keeps tipping over.", "Tap the side it leans towards to push it back.", "Notifications buzz it off balance: ride them out for +3.", "10 points a second. Past 55° it drops."),
            Category.Trending, 3, 40, Color(0xFF8B5CF6), Color(0xFF22C55E),
            create = { PhoneBalanceLogic() }, render = { g, t -> with(PhoneBalanceRenderer) { render(g as PhoneBalanceLogic, t) } },
            thumbnail = { with(PhoneBalanceRenderer) { thumbnail(it) } },
        ),
        GameInfo(
            GameId.RANGOLI_DOTS, "Rangoli Dots", "Watch the pattern. Draw it back.",
            listOf("Dots light up one after another.", "Tap them back in the same order to draw the rangoli.", "Each finished pattern adds a dot and shows a little faster.", "A wrong dot or a long pause costs a life."),
            Category.Trending, 3, 60, Color(0xFFEC4899), Color(0xFFFDE047),
            create = { RangoliDotsLogic() }, render = { g, t -> with(RangoliDotsRenderer) { render(g as RangoliDotsLogic, t) } },
            thumbnail = { with(RangoliDotsRenderer) { thumbnail(it) } },
        ),
    )

    private val byId = all.associateBy { it.id }
    operator fun get(id: GameId): GameInfo = byId.getValue(id)
    fun byKey(key: String): GameInfo? = GameId.fromKey(key)?.let { byId[it] }
}
