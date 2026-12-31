package com.gopinath.onefinger.ui.screens.intro

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.BuildConfig
import com.gopinath.onefinger.ui.components.GhostButton
import com.gopinath.onefinger.ui.components.GradientButton
import com.gopinath.onefinger.ui.theme.Palette
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The brand mark: a fingertip tapping a ripple. [t] in 0..1 animates the tap. */
fun DrawScope.fingerMark(t: Float, scale: Float = 1f) {
    val u = size.minDimension * scale
    val c = Offset(size.width / 2, size.height / 2)
    val press = if (t < 0.5f) t * 2 else (1 - t) * 2
    // Ripples
    for (i in 0..2) {
        val p = ((t + i / 3f) % 1f)
        drawCircle(Palette.Secondary.copy(alpha = (1 - p) * 0.5f), u * (0.12f + p * 0.32f), c + Offset(0f, u * 0.28f), style = Stroke(u * 0.012f))
    }
    translate(0f, press * u * 0.04f) {
        val path = Path().apply {
            val l = c.x - u * 0.08f
            val r = c.x + u * 0.08f
            val top = c.y - u * 0.34f
            val bottom = c.y + u * 0.22f
            moveTo(l, bottom)
            lineTo(l, top + u * 0.08f)
            cubicTo(l, top - u * 0.02f, r, top - u * 0.02f, r, top + u * 0.08f)
            lineTo(r, bottom)
            close()
        }
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFA78BFA), Palette.Primary, Palette.PrimaryDeep), startY = c.y - u * 0.34f, endY = c.y + u * 0.22f))
        drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(c.x - u * 0.05f, c.y - u * 0.31f), Size(u * 0.1f, u * 0.1f), androidx.compose.ui.geometry.CornerRadius(u * 0.04f))
    }
}

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val t by rememberInfiniteTransition(label = "s").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        delay(900)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(Palette.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(180.dp)) { fingerMark(t) }
            Spacer(Modifier.height(20.dp))
            Text("ONE FINGER", style = MaterialTheme.typography.displaySmall, color = Color.White.copy(alpha = alpha.value))
            Text("CHALLENGE", style = MaterialTheme.typography.titleLarge, color = Palette.Secondary.copy(alpha = alpha.value))
            Spacer(Modifier.height(10.dp))
            Text("One Finger. One Chance. One Champion.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted.copy(alpha = alpha.value))
        }
    }
}

private data class Slide(val title: String, val body: String, val art: DrawScope.(Float) -> Unit)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val slides = remember {
        listOf(
            Slide("One finger is all you need", "Ten arcade games. Every one is played with a single tap. Learn it in three seconds.") { fingerMark(it) },
            Slide("Challenge yourself and your friends", "Beat your records, then send a link. Your friend plays the exact same layout.") { t ->
                val c = Offset(size.width / 2, size.height / 2)
                val u = size.minDimension
                drawCircle(Palette.Primary, u * 0.17f, c - Offset(u * 0.17f, 0f))
                drawCircle(Palette.Secondary, u * 0.17f, c + Offset(u * 0.17f, 0f))
                drawCircle(Palette.Background, u * 0.06f, c + Offset(0f, kotlin.math.sin(t * 6.28f) * u * 0.05f))
                drawCircle(Palette.Accent, u * 0.045f, c + Offset(0f, kotlin.math.sin(t * 6.28f) * u * 0.05f))
            },
            Slide("Become the global champion", "Climb daily, weekly and all-time leaderboards. Fair play only — no pay-to-win.") { t ->
                val u = size.minDimension
                val base = size.height * 0.78f
                val bars = listOf(0.34f to Palette.Silver, 0.5f to Palette.Gold, 0.24f to Palette.Bronze)
                bars.forEachIndexed { i, (h, col) ->
                    val grow = ((t * 3 - i * 0.2f).coerceIn(0f, 1f))
                    val x = size.width / 2 + (i - 1) * u * 0.24f - u * 0.1f
                    drawRoundRect(col, Offset(x, base - h * u * grow), Size(u * 0.2f, h * u * grow), androidx.compose.ui.geometry.CornerRadius(u * 0.03f))
                }
                drawCircle(Palette.Gold, u * 0.06f, Offset(size.width / 2, base - u * 0.62f))
            },
        )
    }
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val t by rememberInfiniteTransition(label = "o").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "t")
    Column(Modifier.fillMaxSize().background(Palette.Background).statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text("Skip", color = Palette.TextMuted) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val s = slides[page]
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.fillMaxWidth(0.8f).aspectRatio(1f).clip(RoundedCornerShape(40.dp)).background(Palette.Surface)) {
                    Canvas(Modifier.fillMaxSize()) { s.art(this, t) }
                }
                Spacer(Modifier.height(32.dp))
                Text(s.title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(s.body, style = MaterialTheme.typography.bodyLarge, color = Palette.TextMuted, textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.Center) {
            repeat(slides.size) { i ->
                Box(Modifier.padding(4.dp).height(8.dp).width(if (pager.currentPage == i) 24.dp else 8.dp).clip(CircleShape).background(if (pager.currentPage == i) Palette.Primary else Palette.Outline))
            }
        }
        val last = pager.currentPage == slides.lastIndex
        GradientButton(if (last) "Get Started" else "Next", { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, Modifier.fillMaxWidth())
    }
}

@Composable
fun AuthScreen(c: AppContainer, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var emailMode by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val online = c.account.onlineAvailable
    val googleReady = online && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    fun run(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            runCatching { block() }.onSuccess { onDone() }.onFailure { error = it.message ?: "Something went wrong" }
            busy = false
        }
    }

    // Someone who used Google here before is signed in without a tap; a new player sees Google's one-tap sheet once.
    LaunchedEffect(Unit) {
        if (!googleReady) return@LaunchedEffect
        val token = com.baniantree.signin.autoGoogleIdToken(context, BuildConfig.GOOGLE_WEB_CLIENT_ID)
        if (token != null && !busy) run { c.account.signInWithGoogle(token) }
    }

    Column(
        Modifier.fillMaxSize().background(Palette.Background).statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        val t by rememberInfiniteTransition(label = "a").animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "t")
        Canvas(Modifier.size(140.dp)) { fingerMark(t) }
        Spacer(Modifier.height(12.dp))
        Text("Ready to play?", style = MaterialTheme.typography.headlineLarge)
        Text("Play right away as a guest. Sign in to keep your progress on every device.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        GradientButton("Continue as Guest", { run { c.account.continueAsGuest() } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Person, enabled = !busy)
        Spacer(Modifier.height(12.dp))
        GhostButton("Continue with Google", {
            run {
                val option = GetGoogleIdOption.Builder().setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID).setFilterByAuthorizedAccounts(false).build()
                val res = CredentialManager.create(context).getCredential(context as Activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
                val token = GoogleIdTokenCredential.createFrom(res.credential.data).idToken
                c.account.signInWithGoogle(token)
            }
        }, Modifier.fillMaxWidth(), enabled = googleReady && !busy)
        Spacer(Modifier.height(12.dp))
        GhostButton("Continue with Email", { emailMode = !emailMode }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Email, enabled = online && !busy)
        if (!online) {
            Spacer(Modifier.height(10.dp))
            Text("Accounts need online features, which are off in this build. Guest progress is saved on this device.", style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint, textAlign = TextAlign.Center)
        }
        if (emailMode) {
            Spacer(Modifier.height(16.dp))
            val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Primary, unfocusedBorderColor = Palette.Outline)
            OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true, colors = colors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password (6+ characters)") }, singleLine = true, colors = colors, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Spacer(Modifier.height(12.dp))
            GradientButton(if (creating) "Create account" else "Sign in", {
                if (!email.contains('@') || password.length < 6) error = "Enter a valid email and a password of at least 6 characters"
                else run { c.account.signInWithEmail(email, password, creating) }
            }, Modifier.fillMaxWidth(), enabled = !busy)
            TextButton(onClick = { creating = !creating }) { Text(if (creating) "I already have an account" else "Create a new account", color = Palette.Secondary) }
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Palette.Danger, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(28.dp))
        Row {
            Text("Privacy policy", color = Palette.Secondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }.padding(8.dp))
            Text("Terms and conditions", color = Palette.Secondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.TERMS_URL))) }.padding(8.dp))
        }
        Text("By continuing you agree to the terms and privacy policy.", style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
    }
}
