package com.oneuivolume.panel

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Satu bar volume vertikal. Bentuk mengikuti [PanelStyle], warna mengikuti [PanelTheme].
 * Digambar tanpa saveLayer/clipPath (ringan untuk Android 8) dan tidak memanggil
 * sistem audio di thread UI saat digeser.
 */
class VolumeBar(
    context: Context,
    val def: StreamDef,
    private val theme: PanelTheme,
    private val style: PanelStyle,
    private val showPercent: Boolean
) : View(context) {

    var onUserChange: ((Int) -> Unit)? = null
    var onIconTap: (() -> Unit)? = null
    var onTouching: ((Boolean) -> Unit)? = null
    var haptic = true

    var level = 0
        private set
    private var maxLevel = 15
    private var shown = 0f              // 0..1 yang ditampilkan
    private var pctText = "0"

    val isDragging: Boolean get() = dragging

    private val glassy = theme.glass || style.glassBars

    private val aa = Paint.ANTI_ALIAS_FLAG
    private val trackPaint = Paint(aa).apply { color = theme.track }
    private val trackShade = Paint(aa)
    private val fillPaint = Paint(aa).apply { color = theme.fillTop }
    private val hlPaint = Paint(aa)
    private val meniscus = Paint(aa).apply { color = 0xCCFFFFFF.toInt() }
    private val rimPaint = Paint(aa).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = context.dpf(1f)
        color = 0x66FFFFFF
    }
    private val textPaint = Paint(aa).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val rect = RectF()
    private val fillRect = RectF()
    private val rimRect = RectF()
    private var corner = 0f
    private var fillCorner = 0f
    private var tapZone = 0
    private var textY = 0f
    private val meniscusH = context.dpf(1.6f).coerceAtLeast(1.5f)

    private fun tinted(res: Int, color: Int): Drawable =
        ContextCompat.getDrawable(context, res)!!.mutate().also { it.setTint(color) }

    private val iconTrack = tinted(def.icon, theme.iconOnTrack)
    private val iconFill = tinted(def.icon, theme.iconOnFill)
    private val muteTrack = tinted(R.drawable.ic_mute, theme.iconOnTrack)
    private val muteFill = tinted(R.drawable.ic_mute, theme.iconOnFill)

    private val holder = FloatValueHolder(0f)
    private val spring = SpringAnimation(holder)
        .setSpring(SpringForce().setStiffness(600f).setDampingRatio(0.95f))
        .also { it.addUpdateListener { _, v, _ -> shown = v / 1000f; invalidate() } }

    private var dragging = false
    private var downY = 0f
    private var lastHaptic = 0L
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        rect.set(0f, 0f, wf, hf)
        corner = wf * style.barCorner
        fillRect.set(0.5f, 0.5f, wf - 0.5f, hf - 0.5f)
        fillCorner = (corner - 0.5f).coerceAtLeast(0f)
        rimRect.set(0.5f, 0.5f, wf - 0.5f, hf - 0.5f)

        // gradasi isi bar (juga berlaku untuk tema Custom yang warna atas != bawah)
        if (theme.fillTop != theme.fillBottom || glassy) {
            fillPaint.shader = LinearGradient(0f, 0f, 0f, hf, theme.fillTop, theme.fillBottom, Shader.TileMode.CLAMP)
        }
        if (glassy) {
            trackShade.shader = LinearGradient(0f, 0f, 0f, hf, 0x30FFFFFF, 0x06FFFFFF, Shader.TileMode.CLAMP)
            hlPaint.shader = LinearGradient(
                0f, 0f, wf, 0f,
                intArrayOf(0x70FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x26FFFFFF),
                floatArrayOf(0f, 0.32f, 0.7f, 1f), Shader.TileMode.CLAMP
            )
        }

        val size = (w * 0.5f).toInt()
        val padI = (w * 0.28f).toInt()
        val l = (w - size) / 2
        val t = if (style.iconTop) padI else h - size - padI
        listOf(iconTrack, iconFill, muteTrack, muteFill).forEach { it.setBounds(l, t, l + size, t + size) }
        tapZone = size + padI * 2

        textPaint.textSize = wf * 0.30f
        textY = if (style.iconTop) hf - padI * 0.8f else padI * 0.8f + textPaint.textSize * 0.8f
    }

    private fun updatePct() {
        if (showPercent) pctText = (level * 100f / maxLevel).roundToInt().toString()
    }

    fun setLevel(l: Int, max: Int, animate: Boolean = true) {
        maxLevel = max.coerceAtLeast(1)
        if (dragging) return                    // jari sedang pegang: jangan diganggu
        level = l
        updatePct()
        val t = 1000f * l / maxLevel
        if (animate) spring.animateToFinalPosition(t)
        else { spring.cancel(); holder.value = t; shown = t / 1000f }
        invalidate()
    }

    private fun drawContent(c: Canvas, onFill: Boolean, muted: Boolean, w: Float) {
        val d = if (muted) (if (onFill) muteFill else muteTrack) else (if (onFill) iconFill else iconTrack)
        d.draw(c)
        if (showPercent) {
            textPaint.color = if (onFill) theme.iconOnFill else theme.iconOnTrack
            c.drawText(pctText, w / 2f, textY, textPaint)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val top = h * (1f - shown.coerceIn(0f, 1f))
        val muted = level == 0

        canvas.drawRoundRect(rect, corner, corner, trackPaint)
        if (glassy) canvas.drawRoundRect(rect, corner, corner, trackShade)

        if (top < h) {
            val s = canvas.save()
            canvas.clipRect(0f, top, w, h)
            canvas.drawRoundRect(fillRect, fillCorner, fillCorner, fillPaint)
            if (glassy) {
                canvas.drawRoundRect(fillRect, fillCorner, fillCorner, hlPaint)
                // permukaan "cairan" di ujung isi bar
                if (top > 1f) canvas.drawRect(w * 0.14f, top, w * 0.86f, top + meniscusH, meniscus)
            }
            canvas.restoreToCount(s)
        }

        // ikon / persen: bagian di atas isi pakai warna track, bagian di dalam isi pakai warna isi
        var s = canvas.save()
        canvas.clipRect(0f, 0f, w, top)
        drawContent(canvas, false, muted, w)
        canvas.restoreToCount(s)

        s = canvas.save()
        canvas.clipRect(0f, top, w, h)
        drawContent(canvas, true, muted, w)
        canvas.restoreToCount(s)

        if (glassy) canvas.drawRoundRect(rimRect, corner - 0.5f, corner - 0.5f, rimPaint)
    }

    private fun press(p: Boolean) {
        animate().scaleX(if (p) 1.07f else 1f).setDuration(160).start()
    }

    private fun fromTouch(y: Float, animate: Boolean) {
        val frac = (1f - y / height).coerceIn(0f, 1f)
        val nl = (frac * maxLevel).roundToInt()
        if (animate) {
            spring.animateToFinalPosition(1000f * nl / maxLevel)
        } else {
            spring.cancel(); holder.value = frac * 1000f; shown = frac
        }
        if (nl != level) {
            level = nl
            updatePct()
            if (haptic) {
                val now = SystemClock.uptimeMillis()
                if (now - lastHaptic > 40) {          // batasi: panggilan haptic itu IPC
                    lastHaptic = now
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
            onUserChange?.invoke(nl)            // hanya mengirim permintaan; penulisan di thread lain
        }
        invalidate()
    }

    private fun finish() {
        if (dragging) spring.animateToFinalPosition(1000f * level / maxLevel)
        dragging = false
        press(false)
        onTouching?.invoke(false)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                requestUnbufferedDispatch(e)
                downY = e.y; dragging = false
                press(true); onTouching?.invoke(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.y - downY) > slop) { dragging = true; spring.cancel() }
                if (dragging) fromTouch(e.y, false)
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    val onIcon = if (style.iconTop) downY < tapZone else downY > height - tapZone
                    if (onIcon) onIconTap?.invoke() else fromTouch(e.y, true)
                }
                finish()
            }
            MotionEvent.ACTION_CANCEL -> finish()
        }
        return true
    }

    override fun onDetachedFromWindow() {
        spring.cancel()
        super.onDetachedFromWindow()
    }
}
