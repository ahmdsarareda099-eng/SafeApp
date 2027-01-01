package com.abusanad.safe

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View

object SafeTheme {
    data class Palette(
        val bg: Int,
        val card: Int,
        val chipBg: Int,
        val navBg: Int,
        val stroke: Int,
        val primary: Int,
        val accent: Int,
        val red: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val onPrimary: Int = Color.parseColor("#E6E8EC"),
        val secondary: Int = Color.parseColor("#9BA3B0"),
        val textMuted: Int = Color.parseColor("#737B88"),
        val green: Int = Color.parseColor("#4DB6AC"),
        val gold: Int = Color.parseColor("#9BA3B0"),
        val surface: Int = Color.parseColor("#13161B"),
        val divider: Int = Color.parseColor("#232830")
    )

    // Calm Matte Charcoal OLED (eye-friendly, low-glare)
    val EmeraldDark = Palette(
        bg = Color.parseColor("#0B0D10"),
        card = Color.parseColor("#13161B"),
        chipBg = Color.parseColor("#1B1F26"),
        navBg = Color.parseColor("#090B0E"),
        stroke = Color.parseColor("#232830"),
        primary = Color.parseColor("#4DB6AC"),     // Soft muted teal
        accent = Color.parseColor("#9BA3B0"),      // Calm silver-slate
        red = Color.parseColor("#E06C75"),         // Soft muted rose
        textPrimary = Color.parseColor("#E6E8EC"), // Soft off-white
        textSecondary = Color.parseColor("#868E9C")
    )

    val StoneDark = EmeraldDark

    fun palette(dark: Boolean = true): Palette = EmeraldDark

    fun dp(ctx: Context, v: Int): Int =
        (v * ctx.resources.displayMetrics.density).toInt()

    fun roundRect(fill: Int, strokeColor: Int, strokePx: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    fun circle(fill: Int, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }
}

class AuroraBackgroundView(context: Context) : View(context) {
    private var bgColor = SafeTheme.EmeraldDark.bg
    fun setPalette(p: SafeTheme.Palette) {
        bgColor = p.bg
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(bgColor)
    }
}

typealias Palette = SafeTheme.Palette
