package com.dsha.sagittarius.csm

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 底部导航的「锯齿滑块」：选中项是一颗正在转动的锯片，切换时沿栏滑行并加速旋转。
 */
class CsmNavBladeView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private var cx = 0f
    private var cy = 0f
    private var tx = 0f
    private var ty = 0f
    private var vx = 0f
    private var radius = 18f * density
    private var angle = 0f
    private var omega = 0.6f
    private var settling = 0f
    private var active = false
    private var lastFrame = 0L
    private val pool = CsmPool(32)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    init {
        isClickable = false
        isFocusable = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun snapTo(x: Float, y: Float, r: Float) {
        cx = x; cy = y; tx = x; ty = y
        radius = r
        vx = 0f
        settling = 0f
        invalidate()
    }

    fun animateTo(x: Float, y: Float, r: Float) {
        tx = x; ty = y; radius = r
        settling = 1f
        active = true
        omega += 4f
        lastFrame = 0L
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = now
        // 弹簧跟随
        var ax = (tx - cx) * 190f - vx * 17f
        if (ax > 6000f) ax = 6000f
        if (ax < -6000f) ax = -6000f
        vx += ax * dt
        cx += vx * dt
        if (settling > 0f) {
            settling -= dt * 2.2f
            if (settling <= 0f) settling = 0f
        }
        // 转速：移动越快越疯
        val moving = kotlin.math.abs(vx) / (radius * 14f)
        omega += ((0.6f + moving * 6f) - omega) * 0.1f
        angle += omega * dt

        CsmGlow.radial(canvas, cx, cy, radius * 2.6f, CsmPalette.BLOOD, 0.38f)
        // 锯齿
        val teeth = 10
        path.reset()
        for (i in 0 until teeth * 2) {
            val a = angle + i * PI.toFloat() / teeth
            val rr = if (i % 2 == 0) radius else radius * 0.72f
            val x = cx + cos(a) * rr
            val y = cy + sin(a) * rr
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fill.shader = RadialGradient(
            cx - radius * 0.3f, cy - radius * 0.35f, radius * 1.8f,
            intArrayOf(CsmPalette.PAPER, CsmPalette.STEEL, CsmPalette.blend(CsmPalette.STEEL, CsmPalette.INK, 0.5f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fill)
        fill.shader = null
        stroke.strokeWidth = 2.2f * density
        stroke.color = CsmPalette.BLOOD
        canvas.drawPath(path, stroke)
        // 中心轴
        fill.color = CsmPalette.INK
        canvas.drawCircle(cx, cy, radius * 0.44f, fill)
        stroke.strokeWidth = 1.2f * density
        stroke.color = CsmPalette.withAlpha(CsmPalette.EMBER, 200)
        canvas.drawCircle(cx, cy, radius * 0.44f, stroke)

        val busy = settling > 0f || kotlin.math.abs(tx - cx) > 0.5f || kotlin.math.abs(vx) > 1.5f || omega > 0.8f
        if (busy) postInvalidateOnAnimation() else lastFrame = 0L
    }
}
