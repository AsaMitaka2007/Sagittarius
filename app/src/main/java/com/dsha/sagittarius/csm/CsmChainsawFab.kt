package com.dsha.sagittarius.csm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
 * 电锯人 FAB：一颗高速旋转的锯片。
 *
 *   - 常态：缓慢自转的锯刃 + 波奇塔（电次的小狗恶魔）在锯片中心探出头
 *   - 按下：锯片加速到 5 倍、下压 8%、火星喷发 + 脉冲环
 *   - 松手：低阻尼回弹 + 惯性减速
 *   - 点击 = 打开 AI 管家（保持原 openAgent），长按 = 语音入口
 */
class CsmChainsawFab(context: Context) : View(context) {

    interface Listener {
        fun onClick()
        fun onLongPress()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val pool = CsmPool(64)
    private var pochita: Bitmap? = null

    private var angle = 0f
    private var omega = 0.55f
    private var pressed = false
    private var pressT = 0f
    private var pulseT = 1f
    private var pulseActive = false
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var longFired = false
    private var longRunnable: Runnable? = null
    private var lastFrame = 0L
    private var phase = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bladePath = Path()
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(com.dsha.sagittarius.R.string.agent_fab_description)
        setLayerType(LAYER_TYPE_HARDWARE, null)
        runCatching {
            pochita = BitmapFactory.decodeStream(context.assets.open("chainsaw/pochita.jpg"))
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Chainsaw.tier != Chainsaw.Tier.LOW) Chainsaw.register(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Chainsaw.unregister(this)
        longRunnable?.let { removeCallbacks(it) }
    }

    override fun performClick(): Boolean {
        super.performClick()
        listener?.onClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = true
                dragging = false
                longFired = false
                downTime = System.currentTimeMillis()
                downX = event.x
                downY = event.y
                longRunnable?.let { removeCallbacks(it) }
                val r = Runnable {
                    if (pressed && !dragging && !longFired) {
                        longFired = true
                        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        listener?.onLongPress()
                        omega += 6f
                    }
                }
                longRunnable = r
                postDelayed(r, 520L)
                omega += 3.2f
                pressT = 0f
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (kotlin.math.abs(event.x - downX) > 14f * density || kotlin.math.abs(event.y - downY) > 14f * density) {
                    dragging = true
                    longRunnable?.let { removeCallbacks(it) }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                longRunnable?.let { removeCallbacks(it) }
                pressed = false
                if (!dragging && !longFired) performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                longRunnable?.let { removeCallbacks(it) }
                pressed = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        if (!isAttachedToWindow) return
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = now
        phase += dt

        // 转速：常态 0.55 rad/s，按下加速到 ~4.5，松手惯性衰减
        val target = if (pressed) 4.6f else 0.55f
        omega += (target - omega) * (if (pressed) 0.25f else 0.045f)
        angle += omega * dt

        val cx = width / 2f
        val cy = height / 2f
        val r = width * 0.40f
        pressT += ((if (pressed) 1f else 0f) - pressT) * 0.25f
        val scale = 1f - 0.08f * pressT

        // 外焰
        CsmGlow.radial(canvas, cx, cy, width * 0.9f, CsmPalette.BLOOD, 0.34f + 0.06f * sin(phase * 2f))

        canvas.save()
        canvas.scale(scale, scale, cx, cy)
        drawBlade(canvas, cx, cy, r)
        drawPochitaHead(canvas, cx, cy, r * 0.42f)
        canvas.restore()

        // 点击脉冲环
        if (pulseActive) {
            pulseT += dt * 1.6f
            if (pulseT >= 1f) pulseActive = false
            val k = pulseT.coerceIn(0f, 1f)
            val radius = r * (1.05f + k * 1.05f)
            stroke.strokeWidth = 2.4f * density * (1f - k * 0.7f)
            stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, ((1f - k) * (1f - k) * 230f).toInt())
            canvas.drawCircle(cx, cy, radius, stroke)
            stroke.strokeWidth = 1f * density
            stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, ((1f - k) * 150f).toInt())
            canvas.drawCircle(cx, cy, radius * 0.92f, stroke)
        }
        pool.update(dt, drag = 0.96f)
        pool.draw(canvas, fill)

        // 按下时喷火星
        if (pressed && Chainsaw.allowsHeavy() && Math.random() < 0.45f) {
            pool.emit(
                cx, cy,
                (Math.random() - 0.5).toFloat() * 220f,
                -(60f + Math.random().toFloat() * 160f),
                0.4f + Math.random().toFloat() * 0.4f,
                1f + Math.random().toFloat() * 1.6f,
                CsmPalette.BLOOD
            )
        }
        postInvalidateOnAnimation()
    }

    private fun drawBlade(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val teeth = 12
        bladePath.reset()
        for (i in 0 until teeth * 2) {
            val a = angle + i * PI.toFloat() / teeth
            val rr = if (i % 2 == 0) r else r * 0.72f
            val x = cx + cos(a) * rr
            val y = cy + sin(a) * rr
            if (i == 0) bladePath.moveTo(x, y) else bladePath.lineTo(x, y)
        }
        bladePath.close()

        // 钢刃：灰白渐变 + 血边
        fill.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.35f, r * 1.8f,
            intArrayOf(
                CsmPalette.PAPER, CsmPalette.STEEL,
                CsmPalette.blend(CsmPalette.STEEL, CsmPalette.INK, 0.45f)
            ),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawPath(bladePath, fill)
        fill.shader = null
        // 血边描线
        stroke.strokeWidth = 2.6f * density
        stroke.color = CsmPalette.BLOOD
        canvas.drawPath(bladePath, stroke)
        // 旋转速度线（转速越高越明显）
        if (omega > 1.4f) {
            val lines = 6
            for (i in 0 until lines) {
                val a = angle * 0.7f + i * PI.toFloat() * 2f / lines
                stroke.strokeWidth = 1.2f * density
                stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, 110)
                canvas.drawArc(
                    cx - r * 1.08f, cy - r * 1.08f, cx + r * 1.08f, cy + r * 1.08f,
                    Math.toDegrees(a.toDouble()).toFloat(), 34f, false, stroke
                )
            }
        }
        // 中心轴
        fill.color = CsmPalette.INK
        canvas.drawCircle(cx, cy, r * 0.46f, fill)
        stroke.strokeWidth = 1.6f * density
        stroke.color = CsmPalette.withAlpha(CsmPalette.EMBER, 180)
        canvas.drawCircle(cx, cy, r * 0.46f, stroke)
    }

    private fun drawPochitaHead(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val b = pochita ?: return
        val w = r * 2f
        val h = w * b.height / b.width
        canvas.save()
        canvas.rotate(-angle * 0.6f, cx, cy)
        bmpPaint.alpha = 235
        canvas.drawBitmap(b, null, RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), bmpPaint)
        canvas.restore()
        bmpPaint.alpha = 255
    }

    private fun sin(x: Float): Float = kotlin.math.sin(x)
}
