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
        val onPrimary: Int = Color.parseColor("#0E0F0E"),
        val secondary: Int = Color.parseColor("#C6A87D"),
        val textMuted: Int = Color.parseColor("#8E8D86"),
        val green: Int = Color.parseColor("#7FA88B"),
        val gold: Int = Color.parseColor("#C6A87D"),
        val surface: Int = Color.parseColor("#161816"),
        val divider: Int = Color.parseColor("#262926")
    )

    // Obsidian Stone & Aged Brass (Premium Minimalism)
    val EmeraldDark = Palette(
        bg = Color.parseColor("#0E0F0E"),
        card = Color.parseColor("#161816"),
        chipBg = Color.parseColor("#1E211E"),
        navBg = Color.parseColor("#0B0C0B"),
        stroke = Color.parseColor("#262926"),
        primary = Color.parseColor("#7FA88B"),     // Muted Olive (positive / for me)
        accent = Color.parseColor("#C6A87D"),      // Aged Brass (active / brand accent)
        red = Color.parseColor("#C96A63"),         // Muted Terracotta (negative / on me)
        textPrimary = Color.parseColor("#EDEBE6"), // Warm Ivory
        textSecondary = Color.parseColor("#8E8D86")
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
