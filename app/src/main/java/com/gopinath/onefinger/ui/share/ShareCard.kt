package com.gopinath.onefinger.ui.share

import com.baniantree.lang.tr
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.gopinath.onefinger.games.GameInfo
import com.gopinath.onefinger.ui.components.formatScore
import java.io.File

/** Renders a 1080×1350 result card and opens the Android share sheet. */
object ShareCard {
    fun render(info: GameInfo, score: Int, rank: Int?, username: String, isNewBest: Boolean): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFF101116.toInt(), 0xFF2E1065.toInt(), 0xFF0E7490.toInt()), null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = info.accent.toArgb(); alpha = 60 }
        c.drawCircle(w * 0.85f, h * 0.15f, 320f, glow)
        c.drawCircle(w * 0.1f, h * 0.9f, 260f, Paint(glow).apply { color = info.accent2.toArgb(); alpha = 50 })

        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
        c.drawRoundRect(RectF(80f, 300f, w - 80f, 1050f), 64f, 64f, card)

        fun text(english: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = true, center: Boolean = true) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = size
                typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
                textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
            }
            c.drawText(tr(english), x, y, p)
        }
        text("ONE FINGER CHALLENGE", w / 2f, 170f, 44f, 0xFFFFFFFF.toInt())
        text("One Finger. One Chance. One Champion.", w / 2f, 230f, 32f, 0xFFA1A1AA.toInt(), bold = false)
        text(info.title.uppercase(), w / 2f, 430f, 56f, info.accent.toArgb())
        text(formatScore(score), w / 2f, 680f, 220f, 0xFFFFFFFF.toInt())
        text(info.scoreUnit.uppercase(), w / 2f, 760f, 40f, 0xFFA1A1AA.toInt())
        val line = when {
            rank != null && isNewBest -> "New best · Global #${formatScore(rank)}"
            rank != null -> "Global rank #${formatScore(rank)}"
            isNewBest -> "New personal best!"
            else -> "Can you beat it?"
        }
        text(line, w / 2f, 880f, 52f, 0xFFFBBF24.toInt())
        text("— $username", w / 2f, 980f, 40f, 0xFFFFFFFF.toInt(), bold = false)
        text("Tap the link to take the challenge", w / 2f, 1200f, 36f, 0xFFA1A1AA.toInt(), bold = false)
        return bmp
    }

    fun share(context: Context, bitmap: Bitmap, message: String) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "result.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".share", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, tr(message))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, tr("Share result")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(context: Context, message: String) {
        val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, tr(message)) }
        context.startActivity(Intent.createChooser(intent, tr("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

}
