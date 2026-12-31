package com.abusanad.safe

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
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
    val cyan: Int,
    val blue: Int,
    val violet: Int,
    val green: Int,
    val red: Int,
    val chipBg: Int,
    val navBg: Int
)

object SafeTheme {
    val ObsidianAurora = Palette(
        isDark = true,
        bg = Color.parseColor("#060A14"),
        card = Color.parseColor("#0F172A"),
        cardElevated = Color.parseColor("#162038"),
        stroke = Color.parseColor("#1E293B"),
        textPrimary = Color.parseColor("#F1F5F9"),
        textSecondary = Color.parseColor("#94A3B8"),
        cyan = Color.parseColor("#38BDF8"),
        blue = Color.parseColor("#3B82F6"),
        violet = Color.parseColor("#8B5CF6"),
        green = Color.parseColor("#10B981"),
        red = Color.parseColor("#FB7185"),
        chipBg = Color.parseColor("#131D33"),
        navBg = Color.parseColor("#EB080E1C")
    )

    val Snowy = Palette(
        isDark = false,
        bg = Color.parseColor("#F4F7FB"),
        card = Color.parseColor("#FFFFFF"),
        cardElevated = Color.parseColor("#EEF3FA"),
        stroke = Color.parseColor("#DCE5F2"),
        textPrimary = Color.parseColor("#0F172A"),
        textSecondary = Color.parseColor("#64748B"),
        cyan = Color.parseColor("#0284C7"),
        blue = Color.parseColor("#2563EB"),
        violet = Color.parseColor("#7C3AED"),
        green = Color.parseColor("#059669"),
        red = Color.parseColor("#E11D48"),
        chipBg = Color.parseColor("#E8EEF7"),
        navBg = Color.parseColor("#F5FFFFFF")
    )

    fun get(isDark: Boolean): Palette = if (isDark) ObsidianAurora else Snowy

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    fun roundRect(fill: Int, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0, radiusPx: Float = 24f): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    fun auroraButton(p: Palette, radiusPx: Float = 28f): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(p.cyan, p.blue, p.violet)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
        }
}

class AuroraBackgroundView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var palette: Palette = SafeTheme.ObsidianAurora
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(palette.bg)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val alpha = if (palette.isDark) 34 else 16
        drawHalo(canvas, w * 0.14f, h * 0.06f, w * 0.72f, palette.cyan, alpha)
        drawHalo(canvas, w * 0.90f, h * 0.16f, w * 0.62f, palette.violet, alpha)
    }

    private fun drawHalo(c: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        val center = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        val edge = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))
        paint.shader = RadialGradient(cx, cy, r, center, edge, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, paint)
    }
}
