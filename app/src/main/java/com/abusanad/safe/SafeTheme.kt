package com.abusanad.safe

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View

data class Palette(
    val isDark: Boolean,
    val bg: Int,
    val card: Int,
    val cardElevated: Int,
    val stroke: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val primary: Int,
    val secondary: Int,
    val red: Int,
    val chipBg: Int,
    val navBg: Int
)

object SafeTheme {
    val EmeraldDark = Palette(
        isDark = true,
        bg = Color.parseColor("#080D0B"),
        card = Color.parseColor("#111B17"),
        cardElevated = Color.parseColor("#16221D"),
        stroke = Color.parseColor("#26342D"),
        textPrimary = Color.parseColor("#F4F7F5"),
        textSecondary = Color.parseColor("#929D97"),
        primary = Color.parseColor("#20C997"),
        secondary = Color.parseColor("#38BFA0"),
        red = Color.parseColor("#F05B70"),
        chipBg = Color.parseColor("#14201B"),
        navBg = Color.parseColor("#0B120F")
    )

    fun get(@Suppress("UNUSED_PARAMETER") isDark: Boolean): Palette = EmeraldDark

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    fun roundRect(fill: Int, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0, radiusPx: Float = 24f): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }
}

class AuroraBackgroundView(context: Context) : View(context) {
    var palette: Palette = SafeTheme.EmeraldDark
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(palette.bg)
    }
}
