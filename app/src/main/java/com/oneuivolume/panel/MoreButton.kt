package com.oneuivolume.panel

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat

/** Tombol perluas: titik tiga atau panah. Di gaya tanpa kartu (iOS) diberi latar bulat kaca. */
class MoreButton(
    context: Context,
    private val theme: PanelTheme,
    private val withBg: Boolean,
    chevron: Boolean,
    private val baseRotation: Float
) : View(context) {

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.track }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = context.dpf(1f); color = 0x66FFFFFF
    }
    private val icon: Drawable = ContextCompat.getDrawable(
        context, if (chevron) R.drawable.ic_chevron else R.drawable.ic_more
    )!!.mutate().also { it.setTint(theme.dots) }

    init { rotation = baseRotation }

    fun setProgress(p: Float) { rotation = baseRotation + 180f * p.coerceIn(0f, 1f) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val s = (minOf(w, h) * 0.64f).toInt()
        val l = (w - s) / 2
        val t = (h - s) / 2
        icon.setBounds(l, t, l + s, t + s)
    }

    override fun onDraw(canvas: Canvas) {
        if (withBg) {
            val r = minOf(width, height) / 2f
            canvas.drawCircle(width / 2f, height / 2f, r, bg)
            canvas.drawCircle(width / 2f, height / 2f, r - 0.5f, rim)
        }
        icon.draw(canvas)
    }
}
