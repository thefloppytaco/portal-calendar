package com.portal.calendar

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/** Colours and lettering of the kids' home screen. */
internal object KidsStyle {
    const val INK = 0xFF231942.toInt()
    val PAGE get() = if (Palette.dark) Palette.BG else 0xFFFFFFFF.toInt()
    val TEXT get() = if (Palette.dark) Palette.INK else INK
    val SOFT get() = if (Palette.dark) Palette.PILL else 0xFFEFEBF7.toInt()
    /** Behind white text. */
    val STRONG get() = if (Palette.dark) 0xFF6D4FD0.toInt() else INK

    private val fonts = HashMap<Int, Typeface>()

    /** Baloo 2, falling back to the system font for letters it lacks. */
    fun font(ctx: Context, weight: Int): Typeface = fonts.getOrPut(weight) {
        runCatching {
            Typeface.Builder(ctx.assets, "fonts/baloo2.ttf").setFontVariationSettings("'wght' $weight")
                .setWeight(weight).setFallback("sans-serif").build()
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    /** [color] made light enough to read [INK] on. */
    fun panel(color: Int): Int {
        var c = color or 0xFF000000.toInt()
        while ((Palette.luminance(c) + .05) / (Palette.luminance(INK) + .05) < 7) c = lighter(c)
        return c
    }

    private fun lighter(c: Int): Int {
        fun up(shift: Int) = ((c shr shift) and 0xFF).let { it + maxOf(1, (255 - it) / 8) }.coerceAtMost(255) shl shift
        return 0xFF000000.toInt() or up(16) or up(8) or up(0)
    }
}

/** Draws the paths in [StickerShapes] and [KidsIcons]. */
internal object Art {
    fun path(d: String) = Path().apply {
        val t = Regex("[MLCQZ]|-?[0-9.]+").findAll(d).map { it.value }.iterator()
        fun f() = t.next().toFloat()
        while (t.hasNext()) when (t.next()) {
            "M" -> moveTo(f(), f())
            "L" -> lineTo(f(), f())
            "C" -> cubicTo(f(), f(), f(), f(), f(), f())
            "Q" -> quadTo(f(), f(), f(), f())
            else -> close()
        }
    }
}

/** A picture on a [units] by [units] square, scaled to fit. */
internal abstract class ArtDrawable(private val units: Float) : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected abstract fun paint(c: Canvas)

    override fun draw(c: Canvas) {
        val size = minOf(bounds.width(), bounds.height()) / units
        c.save()
        c.translate(bounds.exactCenterX() - size * units / 2, bounds.exactCenterY() - size * units / 2)
        c.scale(size, size)
        paint(c)
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class IconDrawable(path: String, color: Int, width: Float = 2.4f) : ArtDrawable(24f) {
    private val line = Art.path(path)

    init {
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
    }

    override fun paint(c: Canvas) = c.drawPath(line, paint)
}

/** A metal coin with a picture on it. */
internal class CoinDrawable(level: Int, shape: Int) : ArtDrawable(100f) {
    private val metal = METALS[level]
    private val parts = StickerShapes.ALL[shape].parts.map { Art.path(it.path) to if (it.light) metal.light else metal.dark }
    private val fill = LinearGradient(5f, 5f, 95f, 95f, metal.shine, floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)

    override fun paint(c: Canvas) {
        paint.color = metal.dark
        c.drawCircle(50f, 50f, 49f, paint)
        paint.shader = fill
        c.drawCircle(50f, 50f, 45f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = Palette.withAlpha(metal.dark, 0x99)
        c.drawCircle(50f, 50f, 40f, paint)
        paint.style = Paint.Style.FILL
        c.save()
        c.translate(20f, 20f)
        c.scale(.6f, .6f)
        for ((path, color) in parts) { paint.color = color; c.drawPath(path, paint) }
        c.restore()
        paint.color = 0xA6FFFFFF.toInt()
        c.drawPath(GLOSS, paint)
    }

    private class Metal(val dark: Int, val light: Int, vararg val shine: Int)

    private companion object {
        val GLOSS = Art.path("M16 32 Q26 12 48 8 Q30 20 22 40 Z")
        fun c(rgb: Long) = (0xFF000000 or rgb).toInt()
        /** In the order of [StickerBook.LEVELS]. */
        val METALS = listOf(
            Metal(c(0x7A4016), c(0xFFE3C7), c(0xF7C49A), c(0xD18A52), c(0xB26A35)),
            Metal(c(0x5C687A), c(0xFFFFFF), c(0xFFFFFF), c(0xC9D1DC), c(0xA3AEBD)),
            Metal(c(0x8F5B00), c(0xFFF6CC), c(0xFFF3B0), c(0xFFCB3D), c(0xE5A312)),
            Metal(c(0x4B5690), c(0xFFFFFF), c(0xFFFFFF), c(0xCFE3F1), c(0xB3B8E6)))
    }
}

internal class GemDrawable(kind: Int) : ArtDrawable(100f) {
    private val facets = CUTS[kind].map { (tone, path) -> Art.path(path) to (0xFF000000 or TONES[kind][tone]).toInt() }

    override fun paint(c: Canvas) {
        for ((path, color) in facets) { paint.color = color; c.drawPath(path, paint) }
    }

    /** In the order of [StickerBook.GEMS]. */
    private companion object {
        val CUTS = listOf(StickerShapes.ROUND, StickerShapes.STEP, StickerShapes.STEP,
            StickerShapes.ROUND, StickerShapes.STEP, StickerShapes.ROUND)
        val TONES = listOf(
            longArrayOf(0xF0DDFF, 0xC79BF2, 0x9A5CDB, 0x6A31A8), longArrayOf(0xFFF0BF, 0xFFD166, 0xF2A31B, 0xB86E00),
            longArrayOf(0xCFF7DF, 0x6FDDA0, 0x23AE6B, 0x0D7446), longArrayOf(0xD3E4FF, 0x7FAEFF, 0x2F66E0, 0x173C9C),
            longArrayOf(0xFFD3DA, 0xFF7D93, 0xDE2449, 0x96082A), longArrayOf(0xFFFFFF, 0xE3F6FF, 0xB5E3F7, 0x7DBBD9))
    }
}
