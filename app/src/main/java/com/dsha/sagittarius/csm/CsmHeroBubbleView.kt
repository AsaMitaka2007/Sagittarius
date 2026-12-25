package com.dsha.sagittarius.csm

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * 主视觉焦点：金额/标题气泡的「电锯内核版」。
 *
 * 圆球被改造成：墨黑镜面圆盘 + 锯齿环 + 血橙内焰，金额数字保持白纸色可读。
 * 作为背景层挂在 AddExpense 的 BubbleAmountView 下面，不改变任何业务逻辑。
 */
class CsmHeroBubbleView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val pool = CsmPool(60)
    private var attached = false
    private var lastFrame = 0L
    private var phase = 0f
    private var pressed = false

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        isClickable = false
        isFocusable = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        if (Chainsaw.tier != Chainsaw.Tier.LOW) Chainsaw.register(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        attached = false
        Chainsaw.unregister(this)
        lastFrame = 0L
    }

    override fun onDraw(canvas: Canvas) {
        if (!attached || width == 0) return
        val t = Chainsaw.time
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = now
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.34f

        // 外焰
        CsmGlow.radial(canvas, cx, cy, r * 1.9f, CsmPalette.BLOOD, 0.36f + 0.06f * sin(phase))

        // 墨黑镜面圆盘
        fill.shader = RadialGradient(
            cx - r * 0.30f, cy - r * 0.36f, r * 1.9f,
            intArrayOf(
                CsmPalette.blend(CsmPalette.BONE, CsmPalette.INK, 0.45f),
                CsmPalette.blend(CsmPalette.BLOOD_DEEP, CsmPalette.INK, 0.55f),
                CsmPalette.INK
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, fill)
        fill.shader = null

        // 锯齿环：16 颗齿，缓慢旋转
        val teeth = 16
        path.reset()
        val rot = phase * 0.35f
        for (i in 0 until teeth * 2) {
            val a = rot + i * Math.PI.toFloat() / teeth
            val rr = if (i % 2 == 0) r * 1.06f else r * 0.94f
            val x = cx + kotlin.math.cos(a) * rr
            val y = cy + kotlin.math.sin(a) * rr
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        stroke.strokeWidth = 2.4f * density
        stroke.shader = android.graphics.SweepGradient(
            cx, cy,
            intArrayOf(
                CsmPalette.BLOOD, CsmPalette.EMBER, CsmPalette.BONE,
                CsmPalette.BLOOD_DEEP, CsmPalette.BLOOD
            ),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        )
        canvas.drawPath(path, stroke)
        stroke.shader = null

        // 内圈血环
        stroke.strokeWidth = 1.2f * density
        stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, 120)
        canvas.drawCircle(cx, cy, r * 0.86f, stroke)

        // 高光弧
        stroke.strokeWidth = r * 0.06f
        stroke.color = CsmPalette.withAlpha(CsmPalette.PAPER, 210)
        canvas.drawArc(
            cx - r * 0.62f, cy - r * 0.70f, cx + r * 0.62f, cy + r * 0.48f,
            204f, 70f, false, stroke
        )

        // 火星
        if (Chainsaw.allowsHeavy()) {
            pool.update(dt, 0.97f)
            pool.draw(canvas, fill)
        }
        phase += dt
        postInvalidateOnAnimation()
    }

    private fun sin(x: Float): Float = kotlin.math.sin(x)
}
