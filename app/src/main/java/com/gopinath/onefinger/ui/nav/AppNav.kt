package com.gopinath.onefinger.ui.nav

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.ui.screens.challenges.ChallengesScreen
import com.gopinath.onefinger.ui.screens.challenges.DailyScreen
import com.gopinath.onefinger.ui.screens.home.GameDetailScreen
import com.gopinath.onefinger.ui.screens.home.GamesScreen
import com.gopinath.onefinger.ui.screens.home.HomeScreen
import com.gopinath.onefinger.ui.screens.intro.AuthScreen
import com.gopinath.onefinger.ui.screens.intro.OnboardingScreen
import com.gopinath.onefinger.ui.screens.intro.SplashScreen
import com.gopinath.onefinger.ui.screens.leaderboard.LeaderboardScreen
import com.gopinath.onefinger.ui.screens.ladder.CharactersScreen
import com.gopinath.onefinger.ui.screens.ladder.LadderScreen
import com.gopinath.onefinger.domain.Ladder
import com.gopinath.onefinger.ui.screens.leaderboard.LeaderboardViewModel
import com.gopinath.onefinger.ui.screens.play.PlayScreen
import com.gopinath.onefinger.ui.screens.play.PlayViewModel
import com.gopinath.onefinger.ui.screens.profile.AchievementsScreen
import com.gopinath.onefinger.ui.screens.profile.NotificationsScreen
import com.gopinath.onefinger.ui.screens.profile.ProfileScreen
import com.gopinath.onefinger.ui.screens.profile.SettingsScreen
import com.gopinath.onefinger.ui.screens.profile.ShopScreen
import com.gopinath.onefinger.ui.theme.Palette

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val Tabs = listOf(
    Tab("home", "Home", Icons.Rounded.Home),
    Tab("games", "Games", Icons.Rounded.SportsEsports),
    Tab("leaderboard", "Leaderboard", Icons.Rounded.EmojiEvents),
    Tab("challenges", "Challenges", Icons.Rounded.Flag),
    Tab("profile", "Profile", Icons.Rounded.Person),
)

fun NavHostController.play(game: GameId, mode: GameMode, challenge: String? = null, tournament: String? = null, tseed: Long? = null, level: Int? = null) {
    val q = buildList {
        level?.let { add("level=$it") }
        challenge?.let { add("challenge=$it") }
        tournament?.let { add("tournament=$it") }
        tseed?.let { add("tseed=$it") }
    }.joinToString("&")
    navigate("play/${game.key}/${mode.key}" + if (q.isNotEmpty()) "?$q" else "")
}

/** A link opened from outside the app, resolved by [MainActivity]. */
sealed interface PendingLink {
    data class Challenge(val gameKey: String, val challengeId: String) : PendingLink
}

@Composable
fun AppNav(c: AppContainer, pendingLink: PendingLink?, onLinkHandled: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore('?')
    val showBar = Tabs.any { it.route == route }

    LaunchedEffect(pendingLink, route) {
        val link = pendingLink ?: return@LaunchedEffect
        if (route == null || route == "splash" || route == "onboarding" || route == "auth") return@LaunchedEffect
        if (link is PendingLink.Challenge) {
            GameId.fromKey(link.gameKey)?.let { nav.play(it, GameMode.FRIEND, challenge = link.challengeId) }
        }
        onLinkHandled()
    }

    fun goTab(r: String) = nav.navigate(r) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        containerColor = Palette.Background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) NavigationBar(containerColor = Palette.Surface) {
                Tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = { goTab(t.route) },
                        icon = { Icon(t.icon, t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Palette.Primary.copy(alpha = 0.25f), selectedIconColor = Palette.Text, unselectedIconColor = Palette.TextMuted, selectedTextColor = Palette.Text, unselectedTextColor = Palette.TextMuted),
                    )
                }
            }
        },
    ) { pad ->
        NavHost(
            nav, startDestination = "splash", modifier = Modifier.fillMaxSize().background(Palette.Background).padding(pad),
            enterTransition = { fadeIn() + slideInHorizontally { it / 12 } },
            exitTransition = { fadeOut() },
            popEnterTransition = { fadeIn() },
            popExitTransition = { fadeOut() + slideOutHorizontally { it / 12 } },
        ) {
            composable("splash") {
                SplashScreen {
                    val s = c.store.current
                    val next = when { !s.onboarded -> "onboarding"; !s.authChosen -> "auth"; else -> "home" }
                    nav.navigate(next) { popUpTo("splash") { inclusive = true } }
                }
            }
            composable("onboarding") {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                OnboardingScreen {
                    scope.launch {
                        c.account.markOnboarded()
                        nav.navigate("auth") { popUpTo("onboarding") { inclusive = true } }
                    }
                }
            }
            composable("auth") {
                AuthScreen(c) { nav.navigate("home") { popUpTo(0) { inclusive = true } } }
            }
            composable("home") {
                Box(Modifier.statusBarsPadding()) {
                    HomeScreen(
                        c,
                        onGame = { nav.navigate("game/${it.key}") },
                        onPlay = { g, m -> nav.play(g, m) },
                        onDaily = { nav.navigate("daily") },
                        onNotifications = { nav.navigate("notifications") },
                        onProfile = { goTab("profile") },
                        onShop = { nav.navigate("shop") },
                        onLadder = { nav.navigate("ladder") },
                    )
                }
            }
            composable("games") {
                Box(Modifier.statusBarsPadding()) { GamesScreen(c, onGame = { nav.navigate("game/${it.key}") }, onPlay = { g, m -> nav.play(g, m) }) }
            }
            composable("leaderboard?game={game}", arguments = listOf(navArgument("game") { type = NavType.StringType; nullable = true })) { e ->
                val g = e.arguments?.getString("game")?.let(GameId::fromKey) ?: GameId.TAP_RUSH
                val vm: LeaderboardViewModel = viewModel(key = "lb") { LeaderboardViewModel(c, g) }
                Box(Modifier.statusBarsPadding()) { LeaderboardScreen(vm, c.store.current.profile.username) }
            }
            composable("challenges") {
                Box(Modifier.statusBarsPadding()) {
                    ChallengesScreen(
                        c,
                        onDaily = { nav.navigate("daily") },
                        onPlayChallenge = { g, id -> GameId.fromKey(g)?.let { nav.play(it, GameMode.FRIEND, challenge = id) } },
                        onPlayTournament = { t -> GameId.fromKey(t.game)?.let { nav.play(it, GameMode.TOURNAMENT, tournament = t.id, tseed = t.seed) } },
                    )
                }
            }
            composable("profile") {
                Box(Modifier.statusBarsPadding()) {
                    ProfileScreen(c, onAchievements = { nav.navigate("achievements") }, onSettings = { nav.navigate("settings") }, onShop = { nav.navigate("shop") }, onSignIn = { nav.navigate("auth") })
                }
            }
            composable("game/{id}") { e ->
                val id = GameId.fromKey(e.arguments?.getString("id").orEmpty()) ?: GameId.TAP_RUSH
                GameDetailScreen(c, id, onBack = { nav.popBackStack() }, onPlay = { g, m -> nav.play(g, m) }, onLeaderboard = { nav.navigate("leaderboard?game=${it.key}") })
            }
            composable(
                "play/{id}/{mode}?challenge={challenge}&tournament={tournament}&tseed={tseed}&level={level}",
                arguments = listOf(
                    navArgument("level") { type = NavType.StringType; nullable = true },
                    navArgument("challenge") { type = NavType.StringType; nullable = true },
                    navArgument("tournament") { type = NavType.StringType; nullable = true },
                    navArgument("tseed") { type = NavType.StringType; nullable = true },
                ),
            ) { e ->
                val id = GameId.fromKey(e.arguments?.getString("id").orEmpty()) ?: GameId.TAP_RUSH
                val mode = GameMode.fromKey(e.arguments?.getString("mode").orEmpty()) ?: GameMode.CLASSIC
                val challenge = e.arguments?.getString("challenge")
                val tournament = e.arguments?.getString("tournament")
                val tseed = e.arguments?.getString("tseed")?.toLongOrNull()
                val level = e.arguments?.getString("level")?.toIntOrNull()
                val vm: PlayViewModel = viewModel { PlayViewModel(c, id, mode, challenge, tournament, tseed, level) }
                PlayScreen(
                    c, vm,
                    onHome = { if (level != null) nav.popBackStack() else nav.popBackStack("home", inclusive = false) || nav.popBackStack() },
                    onLeaderboard = { nav.navigate("leaderboard?game=${id.key}") { popUpTo("home") } },
                    onNextLevel = { n ->
                        val lv = Ladder.level(n)
                        nav.popBackStack()
                        nav.play(lv.game, GameMode.LADDER, level = n)
                    },
                )
            }
            composable("daily") {
                DailyScreen(c, onBack = { nav.popBackStack() }, onPlay = { nav.play(it, GameMode.DAILY) }, onLeaderboard = { nav.navigate("leaderboard?game=${it.key}") })
            }
            composable("ladder") {
                Box(Modifier.statusBarsPadding()) {
                    LadderScreen(c, onBack = { nav.popBackStack() }, onPlayLevel = { nav.play(it.game, GameMode.LADDER, level = it.number) }, onCharacters = { nav.navigate("characters") })
                }
            }
            composable("characters") { Box(Modifier.statusBarsPadding()) { CharactersScreen(c) { nav.popBackStack() } } }
            composable("achievements") { Box(Modifier.statusBarsPadding()) { AchievementsScreen(c) { nav.popBackStack() } } }
            composable("settings") {
                Box(Modifier.statusBarsPadding()) { SettingsScreen(c, onBack = { nav.popBackStack() }, onSignedOut = { nav.navigate("auth") { popUpTo(0) { inclusive = true } } }) }
            }
            composable("shop") { Box(Modifier.statusBarsPadding()) { ShopScreen(c) { nav.popBackStack() } } }
            composable("notifications") { Box(Modifier.statusBarsPadding()) { NotificationsScreen(c) { nav.popBackStack() } } }
        }
    }
}
