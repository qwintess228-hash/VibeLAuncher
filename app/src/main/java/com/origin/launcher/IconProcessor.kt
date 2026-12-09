package com.origin.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette

class IconProcessor(private val size: Int = 192) {

    fun dominantColor(src: Drawable): Int {
        val s = 64
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val old = Rect(src.bounds)
        src.setBounds(0, 0, s, s)
        src.draw(Canvas(bmp))
        src.setBounds(old.left, old.top, old.right, old.bottom)
        val p = Palette.from(bmp).maximumColorCount(16).generate()
        val sw = p.vibrantSwatch ?: p.dominantSwatch
        return sw?.rgb ?: Color.GRAY
    }

    fun render(src: Drawable, shape: IconShape, autoTint: Boolean): Pair<Bitmap, Int> {
        val dominant = dominantColor(src)
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(dominant, hsl)
        val pastel = ColorUtils.HSLToColor(floatArrayOf(hsl[0], (hsl[1] * 0.55f).coerceIn(0.25f, 0.6f), 0.89f))
        val accent = ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceIn(0.5f, 0.9f), 0.32f))

        val bg: Drawable
        val fg: Drawable
        if (src is AdaptiveIconDrawable) {
            bg = if (autoTint) ColorDrawable(pastel) else (src.background ?: ColorDrawable(Color.WHITE))
            fg = src.foreground ?: ColorDrawable(Color.TRANSPARENT)
        } else {
            bg = ColorDrawable(if (autoTint) pastel else 0xFFF2F2F2.toInt())
            fg = InsetDrawable(src, 1f / 6f)
        }
        if (autoTint) fg.setColorFilter(PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN))

        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val off = (size * 0.25f).toInt()
        bg.setBounds(-off, -off, size + off, size + off)
        bg.draw(c)
        fg.setBounds(-off, -off, size + off, size + off)
        fg.draw(c)
        fg.setColorFilter(null)

        val s = size.toFloat()
        val path = Path()
        if (shape == IconShape.CIRCLE) path.addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW)
        else path.addRoundRect(RectF(0f, 0f, s, s), s * 0.26f, s * 0.26f, Path.Direction.CW)

        val maskBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val mp = Paint(Paint.ANTI_ALIAS_FLAG)
        mp.color = Color.BLACK
        Canvas(maskBmp).drawPath(path, mp)
        val xp = Paint(Paint.ANTI_ALIAS_FLAG)
        xp.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(maskBmp, 0f, 0f, xp)
        return Pair(bmp, dominant)
    }
}
