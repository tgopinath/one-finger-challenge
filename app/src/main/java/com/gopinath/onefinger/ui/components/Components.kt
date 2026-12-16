package com.gopinath.onefinger.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Rocket
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Anchor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.GameInfo
import com.gopinath.onefinger.ui.theme.Palette
import java.text.NumberFormat

fun formatScore(n: Int): String = NumberFormat.getIntegerInstance().format(n)

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return when {
        s >= 3600 -> "${s / 3600}h ${(s % 3600) / 60}m"
        s >= 60 -> "${s / 60}m ${s % 60}s"
        else -> "${s}s"
    }
}

fun formatCountdown(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

/** Regional-indicator flag emoji from an ISO country code. */
fun flagEmoji(code: String): String {
    if (code.length != 2) return "🌐"
    val base = 0x1F1E6 - 'A'.code
    return String(Character.toChars(base + code[0].uppercaseChar().code)) + String(Character.toChars(base + code[1].uppercaseChar().code))
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    brush: Brush = Palette.PrimaryGradient,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
) {
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(if (enabled) brush else Brush.linearGradient(listOf(Palette.SurfaceHigh, Palette.SurfaceHigh)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            icon?.let { Icon(it, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else Palette.TextFaint)
        }
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Box(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Surface)
            .border(1.dp, Palette.Outline, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            icon?.let { Icon(it, null, tint = if (enabled) Palette.Text else Palette.TextFaint, modifier = Modifier.size(20.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Palette.Text else Palette.TextFaint)
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Palette.Surface)
            .border(1.dp, Color.White.copy(alpha = 0.04f), RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
    ) { content() }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(action, style = MaterialTheme.typography.labelLarge, color = Palette.Secondary, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(6.dp))
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } else Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = if (filled) Color.Black else color,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color else color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun CoinPill(coins: Int, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Palette.Surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Toll, null, tint = Palette.Accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(formatScore(coins), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SelectChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) Color.White else Palette.TextMuted,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Palette.Primary else Palette.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Animated procedural thumbnail for a game. */
@Composable
fun GameArt(info: GameInfo, modifier: Modifier = Modifier, animate: Boolean = true) {
    val t by if (animate) {
        rememberInfiniteTransition(label = "art").animateFloat(0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    } else androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1.2f) }
    Canvas(modifier) { info.thumbnail(this, t) }
}

val AvatarIcons: List<ImageVector> = listOf(
    Icons.Rounded.Bolt, Icons.Rounded.Star, Icons.Rounded.Rocket, Icons.Rounded.Favorite, Icons.Rounded.Pets, Icons.Rounded.SportsEsports,
    Icons.Rounded.WaterDrop, Icons.Rounded.LocalFireDepartment, Icons.Rounded.Spa, Icons.Rounded.Psychology, Icons.Rounded.Cookie, Icons.Rounded.Anchor,
    Icons.Rounded.Flare, Icons.Rounded.EmojiEvents, Icons.Rounded.Toll, Icons.Rounded.Bolt, Icons.Rounded.Star, Icons.Rounded.Rocket,
    // Premium avatars (18–23)
    Icons.Rounded.Diamond, Icons.Rounded.AutoAwesome, Icons.Rounded.EmojiEvents, Icons.Rounded.Diamond, Icons.Rounded.AutoAwesome, Icons.Rounded.Flare,
)

private val AvatarHues = listOf(265f, 190f, 330f, 20f, 140f, 45f, 210f, 0f, 160f, 290f, 30f, 230f)

fun isPremiumAvatar(id: Int) = id >= 18

@Composable
fun Avatar(id: Int, size: Dp, modifier: Modifier = Modifier, ring: Color? = null) {
    val hue = AvatarHues[id % AvatarHues.size]
    val premium = isPremiumAvatar(id)
    val brush = if (premium) Brush.linearGradient(listOf(Color(0xFFFBBF24), Color(0xFFF472B6), Color(0xFF8B5CF6)))
    else Brush.linearGradient(listOf(Color.hsv(hue, 0.65f, 0.95f), Color.hsv((hue + 40f) % 360f, 0.75f, 0.6f)))
    Box(
        modifier.size(size).clip(CircleShape).background(brush).then(if (ring != null) Modifier.border(2.dp, ring, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(AvatarIcons[id.coerceIn(0, AvatarIcons.lastIndex)], null, tint = Color.White, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, accent: Color = Palette.Text) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(14.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), color = accent, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted, maxLines = 1)
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

@Composable
fun Banner(text: String, modifier: Modifier = Modifier, color: Color = Palette.Secondary) {
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = color,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.1f)).padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
fun RankBadge(rank: Int, modifier: Modifier = Modifier) {
    val color = when (rank) { 1 -> Palette.Gold; 2 -> Palette.Silver; 3 -> Palette.Bronze; else -> Palette.TextMuted }
    Text(
        "#$rank", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, fontSize = 14.sp, fontFeatureSettings = "tnum"),
        color = color, modifier = modifier,
    )
}

@Composable
fun FullScreen(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.Background)) { content() }
}

/** An unlockable character drawn in code; greyed out when [locked]. */
@Composable
fun CharacterIcon(c: com.gopinath.onefinger.domain.Characters.Character, size: Dp, modifier: Modifier = Modifier, locked: Boolean = false) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension * 0.62f
        val center = androidx.compose.ui.geometry.Offset(this.size.width / 2, this.size.height * 0.56f)
        with(com.gopinath.onefinger.games.CharacterArt) { drawCharacter(c, center, s) }
        if (locked) drawRect(Color.Black.copy(alpha = 0.6f))
    }
}
