package com.oneuivolume.panel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.roundToInt

/**
 * Panel volume. 4 style (One UI 9 / ColorOS 17 / iOS 27 / HyperOS 4) x tema warna
 * (Bawaan / Dark / White / Liquid Glass / Custom). Ukuran mengikuti layar HP.
 */
class VolumePanelView(
    context: Context,
    private val streams: List<StreamDef>,
    private val right: Boolean,
    private val prefs: Prefs,
    private val request: (stream: Int, level: Int) -> Unit
) : FrameLayout(context) {

    var onActivity: (() -> Unit)? = null
    var onTouching: ((Boolean) -> Unit)? = null
    var onDismissRequest: (() -> Unit)? = null
    var isLeaving = false
        private set

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val nm = context.getSystemService(NotificationManager::class.java)
    private val style = Styles.get(prefs.style)
    private val theme = Themes.resolve(prefs)
    private val glassCard = theme.glass && style.cardVisible
    private val lite = prefs.liteMode
    private val opacity = (prefs.panelOpacityPct / 100f).coerceIn(0.3f, 1f)
    private val showPct = when (prefs.percentMode) { 1 -> true; 2 -> false; else -> style.percent }
    private val clickOn = prefs.clickSound

    // ---- ukuran adaptif ----
    private val dm = context.resources.displayMetrics
    private val ui = (context.resources.configuration.smallestScreenWidthDp / 360f)
        .coerceIn(0.85f, 1.3f) * (prefs.panelScalePct / 100f)
    private fun u(v: Float): Int = (v * dm.density * ui).roundToInt()

    private val n = streams.size
    private val pad = u(style.pad)
    private val gap = u(style.gap)
    private val edgeM = u(8f)
    private val vM = u(10f)
    private val overshoot = u(24f)
    private val dndSize = u(36f)
    private val dndGap = u(8f)
    private val dotsSize = u(36f)
    private val dotsGap = u(4f)
    private val bottomPad = u(6f)

    // semua bar harus muat di lebar layar
    private val barW = minOf(u(style.barW), (dm.widthPixels - edgeM - overshoot - 2 * pad - (n - 1) * gap) / n)
        .coerceAtLeast(u(24f))
    // tinggi total panel dibatasi 86% tinggi layar (aman untuk landscape / layar pendek)
    private val barH = minOf(
        u(style.barH),
        (dm.heightPixels * 0.86f).toInt() - (2 * vM + pad + dndSize + dndGap + dotsGap + dotsSize + bottomPad)
    ).coerceAtLeast(u(90f))
    private val barTop = vM + pad + dndSize + dndGap

    private val collapsedW = 2 * pad + barW
    private val expandedW = 2 * pad + n * barW + (n - 1) * gap
    private val cardH = pad + dndSize + dndGap + barH + dotsGap + dotsSize + bottomPad
    val panelWidth = expandedW + edgeM + overshoot
    val panelHeight = cardH + 2 * vM
    private val primaryX = if (right) panelWidth - edgeM - pad - barW else edgeM + pad
    private fun barX(i: Int) = if (right) primaryX - i * (barW + gap) else primaryX + i * (barW + gap)
    private val radius = minOf(u(style.cardRadius).toFloat(), collapsedW / 2f)

    // ---- cat kartu (dibuat sekali, tanpa alokasi di onDraw) ----
    private val aa = Paint.ANTI_ALIAS_FLAG
    private val basePaint = Paint(aa).apply { color = theme.card }
    private val strokePaint = Paint(aa).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = u(1f).toFloat().coerceAtLeast(1f)
        color = theme.cardStroke
    }
    private val shadowPaint = Paint(aa).apply { color = 0x0C000000 }
    private val cardR = RectF()
    private val shadowStep = u(1.6f).toFloat().coerceAtLeast(1f)

    // ---- efek Liquid Glass ----
    private val glowPaint = Paint(aa)
    private val sheenPaint = Paint(aa)
    private val shadePaint = Paint(aa)
    private val innerStroke = Paint(aa).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = u(1f).toFloat().coerceAtLeast(1f)
    }
    private val innerR = RectF()
    private val innerInset = u(2.2f).toFloat()
    private val sheenMatrix = Matrix()
    private var sheenShader: LinearGradient? = null

    private val bars: List<VolumeBar> = streams.map {
        VolumeBar(context, it, theme, style, showPct).apply { haptic = prefs.haptic }
    }
    private val more = MoreButton(context, theme, !style.cardVisible, style.chevron, if (style.chevron && !right) 180f else 0f)
    private val dndBtn = DndButton(
        context, theme, if (style.moon) R.drawable.ic_moon else R.drawable.ic_dnd, theme.glass || style.glassBars
    )
    private val maxVol = IntArray(n) { audio.getStreamMaxVolume(streams[it].stream) }
    private val lastReq = IntArray(n) { -1 }
    private val lastReqTime = LongArray(n)
    private val savedVolume = HashMap<Int, Int>()

    private var touchCount = 0
    private var refreshPending = false
    private var lastWarn = 0L
    private var dndOn = false

    private var expanded = false
    private var expandP = 0f
    private var appear = 0f
    private var outAnim: ValueAnimator? = null

    private val expandSpring = SpringAnimation(FloatValueHolder(0f))
        .setSpring(SpringForce().setStiffness(style.expandStiffness).setDampingRatio(style.expandDamping))
        .also {
            it.addUpdateListener { _, v, _ -> applyExpand(v / 1000f) }
            it.addEndListener { _, canceled, _, _ ->
                if (!canceled) bars.forEach { b -> b.setLayerType(LAYER_TYPE_NONE, null) }
            }
        }

    private val appearHolder = FloatValueHolder(0f)
    private val appearSpring = SpringAnimation(appearHolder)
        .setSpring(SpringForce().setStiffness(style.appearStiffness).setDampingRatio(style.appearDamping))
        .also {
            it.addUpdateListener { _, v, _ -> applyAppear(v / 1000f) }
            it.addEndListener { _, canceled, _, _ ->
                if (!canceled && !isLeaving) setLayerType(LAYER_TYPE_NONE, null)
            }
        }

    private fun pressFx(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.85f).scaleY(0.85f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
            }
            false
        }
    }

    init {
        setWillNotDraw(false)
        clipChildren = false

        if (glassCard) {
            val w = panelWidth.toFloat()
            val h = panelHeight.toFloat()
            // pantulan diagonal (digeser saat animasi -> terasa "cair")
            sheenShader = LinearGradient(
                -w, 0f, w * 2f, h,
                intArrayOf(0x00FFFFFF, 0x00FFFFFF, 0x44FFFFFF, 0x00FFFFFF, 0x1CFFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.30f, 0.42f, 0.55f, 0.72f, 1f), Shader.TileMode.CLAMP
            )
            sheenPaint.shader = sheenShader
            // cahaya lembut di sudut atas
            glowPaint.shader = RadialGradient(
                w * 0.28f, h * 0.06f, w * 0.95f,
                intArrayOf(0x55FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            // bayangan lembut di bagian bawah untuk kedalaman
            shadePaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(0x00000000, 0x00000000, 0x30000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            strokePaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(0xCCFFFFFF.toInt(), 0x22FFFFFF.toInt(), 0x77FFFFFF.toInt()),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            strokePaint.strokeWidth = u(1.4f).toFloat().coerceAtLeast(1f)
            innerStroke.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(0x55FFFFFF, 0x00FFFFFF, 0x30FFFFFF),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
        }

        bars.forEachIndexed { i, b ->
            b.onUserChange = { lvl -> requestVol(i, lvl); onActivity?.invoke() }
            b.onIconTap = { if (clickOn) Click.play(); toggleMute(i); onActivity?.invoke() }
            b.onTouching = { t ->
                touchCount = (touchCount + if (t) 1 else -1).coerceAtLeast(0)
                onTouching?.invoke(touchCount > 0)
                if (!t && touchCount == 0) refreshSoon(220)
            }
            addView(b)
        }

        more.setOnClickListener { if (clickOn) Click.play(); toggleExpand() }
        pressFx(more)
        addView(more)

        dndBtn.setOnClickListener { toggleDnd() }
        pressFx(dndBtn)
        addView(dndBtn)

        applyExpand(0f)
        applyAppear(0f)
    }

    // ---- layout manual ----
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val bw = MeasureSpec.makeMeasureSpec(barW, MeasureSpec.EXACTLY)
        val bh = MeasureSpec.makeMeasureSpec(barH, MeasureSpec.EXACTLY)
        bars.forEach { it.measure(bw, bh) }
        val dots = MeasureSpec.makeMeasureSpec(dotsSize, MeasureSpec.EXACTLY)
        more.measure(dots, dots)
        val dnd = MeasureSpec.makeMeasureSpec(dndSize, MeasureSpec.EXACTLY)
        dndBtn.measure(dnd, dnd)
        setMeasuredDimension(panelWidth, panelHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        bars.forEachIndexed { i, bar -> val x = barX(i); bar.layout(x, barTop, x + barW, barTop + barH) }
        val dndX = primaryX + (barW - dndSize) / 2
        dndBtn.layout(dndX, vM + pad, dndX + dndSize, vM + pad + dndSize)
        val dx = primaryX + (barW - dotsSize) / 2
        val dy = barTop + barH + dotsGap
        more.layout(dx, dy, dx + dotsSize, dy + dotsSize)
        pivotX = if (right) panelWidth.toFloat() else 0f
        pivotY = panelHeight / 2f
    }

    private fun cardRect(p: Float, out: RectF) {
        val cw = collapsedW + (expandedW - collapsedW) * p
        val top = vM.toFloat()
        val bottom = top + cardH
        if (right) out.set(panelWidth - edgeM - cw, top, (panelWidth - edgeM).toFloat(), bottom)
        else out.set(edgeM.toFloat(), top, edgeM + cw, bottom)
    }

    override fun onDraw(canvas: Canvas) {
        if (!style.cardVisible) return          // gaya iOS: tiap bar berdiri sendiri
        cardRect(expandP.coerceAtLeast(0f), cardR)
        if (!lite) {
            // bayangan halus (setShadowLayer tidak didukung di hardware canvas Android 8)
            for (k in 3 downTo 1) {
                val d = k * shadowStep
                canvas.drawRoundRect(cardR.left - d, cardR.top - d, cardR.right + d, cardR.bottom + d,
                    radius + d, radius + d, shadowPaint)
            }
        }
        canvas.drawRoundRect(cardR, radius, radius, basePaint)
        if (glassCard) {
            canvas.drawRoundRect(cardR, radius, radius, glowPaint)
            canvas.drawRoundRect(cardR, radius, radius, sheenPaint)
            canvas.drawRoundRect(cardR, radius, radius, shadePaint)
        }
        canvas.drawRoundRect(cardR, radius, radius, strokePaint)
        if (glassCard) {
            innerR.set(cardR)
            innerR.inset(innerInset, innerInset)
            val ir = (radius - innerInset).coerceAtLeast(0f)
            canvas.drawRoundRect(innerR, ir, ir, innerStroke)
        }
    }

    // ---- animasi ----
    private fun updateSheen() {
        val sh = sheenShader ?: return
        if (lite) return
        val dx = (expandP.coerceIn(0f, 1f) * 0.5f + (1f - appear.coerceIn(0f, 1f)) * 0.6f) *
            panelWidth * (if (right) -1f else 1f)
        sheenMatrix.setTranslate(dx, 0f)
        sh.setLocalMatrix(sheenMatrix)
        sheenPaint.shader = sh
    }

    private fun applyExpand(p: Float) {
        expandP = p
        val denom = 1f - (n - 2) * 0.04f
        for (i in 1 until n) {
            val b = bars[i]
            val t = ((p - (i - 1) * 0.04f) / denom).coerceIn(0f, 1f)
            b.alpha = t
            val vis = if (t < 0.01f) View.INVISIBLE else View.VISIBLE
            if (b.visibility != vis) b.visibility = vis
            b.translationX = (primaryX - barX(i)) * (1f - p)
            b.scaleY = 0.82f + 0.18f * p.coerceIn(0f, 1f)
        }
        more.setProgress(p)
        updateSheen()
        invalidate()
    }

    private fun applyAppear(a: Float) {
        appear = a
        alpha = (a * 1.6f).coerceIn(0f, 1f) * opacity
        translationX = (1f - a) * u(56f) * (if (right) 1 else -1)
        val sc = 0.86f + 0.14f * a
        scaleX = sc; scaleY = sc
        if (glassCard) { updateSheen(); invalidate() }
    }

    private fun springIn(from: Float) {
        appearSpring.cancel()
        appearHolder.value = from * 1000f
        appearSpring.spring.setStiffness(style.appearStiffness).setDampingRatio(style.appearDamping)
        appearSpring.animateToFinalPosition(1000f)
    }

    fun animateIn() {
        setLayerType(LAYER_TYPE_HARDWARE, null)   // transform + alpha murni di GPU
        applyAppear(0f)
        springIn(0f)
    }

    /** Keluar dengan animasi singkat yang pasti selesai (tanpa loncatan / frame sisa). */
    fun animateOut(onDone: () -> Unit) {
        if (isLeaving) return
        isLeaving = true
        appearSpring.cancel()
        setLayerType(LAYER_TYPE_HARDWARE, null)
        val from = appear.coerceAtLeast(0f)
        var cancelled = false
        outAnim = ValueAnimator.ofFloat(from, 0f).apply {
            duration = (170 + 70 * from.coerceAtMost(1f)).toLong()
            interpolator = PathInterpolator(0.4f, 0f, 1f, 1f)
            addUpdateListener { applyAppear(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) {
                        this@VolumePanelView.visibility = View.INVISIBLE
                        onDone()
                    }
                }
            })
            start()
        }
    }

    /** Dipicu lagi saat sedang menghilang: balik masuk dari posisi sekarang. */
    fun cancelLeave() {
        if (!isLeaving) return
        outAnim?.cancel(); outAnim = null
        isLeaving = false
        springIn(appear)
    }

    private fun toggleExpand() {
        expanded = !expanded
        bars.forEach { it.setLayerType(LAYER_TYPE_HARDWARE, null) }
        expandSpring.animateToFinalPosition(if (expanded) 1000f else 0f)
        onActivity?.invoke()
    }

    // ---- DND ----
    private fun isDnd(): Boolean {
        val f = try { nm.currentInterruptionFilter } catch (e: Exception) { NotificationManager.INTERRUPTION_FILTER_ALL }
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun syncDnd(animate: Boolean) {
        val on = isDnd()
        if (on != dndOn) { dndOn = on; dndBtn.setActive(on, animate) }
    }

    private fun toggleDnd() {
        onActivity?.invoke()
        if (!nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(context, "Beri akses Jangan Ganggu dulu untuk app ini", Toast.LENGTH_LONG).show()
            try {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) { }
            onDismissRequest?.invoke()
            return
        }
        val turnOn = !dndOn
        dndOn = turnOn
        dndBtn.setActive(turnOn, true)
        val filter = if (turnOn) NotificationManager.INTERRUPTION_FILTER_PRIORITY
        else NotificationManager.INTERRUPTION_FILTER_ALL
        // urutan diatur supaya bunyi klik tidak ikut dibungkam oleh DND
        if (turnOn) {
            if (clickOn) Click.play()
            postDelayed({ setFilter(filter) }, 140)
        } else {
            setFilter(filter)
            if (clickOn) postDelayed({ Click.play() }, 120)
        }
        refreshSoon(400)
    }

    private fun setFilter(f: Int) {
        try { nm.setInterruptionFilter(f) } catch (e: SecurityException) { }
    }

    // ---- volume ----
    /** Sinkronkan semua bar dengan sistem (memanggil AudioManager, jadi dipakai seperlunya). */
    fun refresh(animate: Boolean = true) {
        syncDnd(animate)
        if (touchCount > 0) return
        val now = SystemClock.uptimeMillis()
        bars.forEachIndexed { i, b ->
            if (now - lastReqTime[i] < 300) return@forEachIndexed   // baru saja diubah user, tunggu hasil penulisan
            b.setLevel(audio.getStreamVolume(streams[i].stream), maxVol[i], animate)
        }
    }

    /** Update satu bar dari nilai yang sudah diketahui (tanpa panggilan ke sistem audio). */
    fun updateStream(stream: Int, level: Int) {
        val i = streams.indexOfFirst { it.stream == stream }
        if (i < 0 || bars[i].isDragging) return
        if (SystemClock.uptimeMillis() - lastReqTime[i] < 350) return
        bars[i].setLevel(level, maxVol[i])
    }

    /** Gabungkan banyak pemicu refresh (broadcast volume / DND) jadi satu. */
    fun refreshSoon(delayMs: Long = 40) {
        if (refreshPending) return
        refreshPending = true
        postDelayed({ refreshPending = false; refresh() }, delayMs)
    }

    private fun requestVol(i: Int, lvl: Int) {
        lastReq[i] = lvl
        lastReqTime[i] = SystemClock.uptimeMillis()
        request(streams[i].stream, lvl)
    }

    /** Hasil penulisan dari thread penulis. */
    fun onWriteResult(stream: Int, res: Int, req: Int) {
        val i = streams.indexOfFirst { it.stream == stream }
        if (i < 0 || req != lastReq[i]) return          // hasil lama, abaikan
        lastReqTime[i] = 0L
        val bar = bars[i]
        if (!bar.isDragging) bar.setLevel(res, maxVol[i])
        if (stream != AudioManager.STREAM_VOICE_CALL && res != req.coerceIn(0, maxVol[i])) {
            val now = SystemClock.uptimeMillis()
            if (now - lastWarn > 2500) {
                lastWarn = now
                Toast.makeText(context, "Sistem menolak ubah volume ini. Coba beri akses Jangan Ganggu di app.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun toggleMute(i: Int) {
        val stream = streams[i].stream
        val cur = bars[i].level
        val target = if (cur > 0) {
            savedVolume[stream] = cur; 0
        } else {
            savedVolume[stream] ?: (maxVol[i] / 2).coerceAtLeast(1)
        }
        bars[i].setLevel(target, maxVol[i])
        requestVol(i, target)
    }

    // ---- sentuhan di area kosong = tutup ----
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> onDismissRequest?.invoke()
            MotionEvent.ACTION_DOWN -> {
                cardRect(expandP.coerceAtLeast(0f), cardR)
                if (!cardR.contains(e.x, e.y)) onDismissRequest?.invoke()
                else onActivity?.invoke()
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        expandSpring.cancel(); appearSpring.cancel(); outAnim?.cancel()
        super.onDetachedFromWindow()
    }
}
