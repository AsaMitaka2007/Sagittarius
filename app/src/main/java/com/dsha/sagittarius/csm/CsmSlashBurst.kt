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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 成功态签名时刻：「電鋸斬撃」——一次横向斩击 + 血溅飞散 + 屏幕震颤。
 *
 * 时间线（1.1s）：
 *   0–90ms    白闪 + 一条水平红色斩痕划过
 *   0–620ms   两条交叉斜向裂口沿对角线展开，锯齿边缘
 *   0–900ms   血珠与火星从裂口溅出
 *   0–260ms   画面中心压暗一圈（镜头冲击）
 */
class CsmSlashBurst(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val pool = CsmPool(90)
    private var running = false
    private var startNanos = 0L
    private var originX = 0f
    private var originY = 0f
    private var lastFrame = 0L
    private var intensity = 1f
    private var onDone: (() -> Unit)? = null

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

    fun burstAt(x: Float, y: Float, intensity: Float = 1f, onDone: (() -> Unit)? = null) {
        if (!Chainsaw.enabled) return
        originX = x
        originY = y
        this.intensity = intensity
        this.onDone = onDone
        pool.clear()
        startNanos = System.nanoTime()
        lastFrame = 0L
        running = true
        invalidate()
    }

    fun burstCenter(intensity: Float = 1f, onDone: (() -> Unit)? = null) {
        burstAt(width / 2f, height / 2f, intensity, onDone)
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = now
        val elapsed = (now - startNanos) / 1_000_000_000f
        val x = originX
        val y = originY
        val reach = kotlin.math.max(width, height).toFloat()

        // 1) 斩击主痕：水平划过
        val cutT = (elapsed / 0.22f).coerceIn(0f, 1f)
        if (cutT < 1f) {
            val half = reach * 0.62f * CsmEase.sear(cutT) * intensity
            val alpha = ((1f - cutT * 0.55f) * 255f).toInt().coerceIn(0, 255)
            // 黑裂口
            stroke.strokeWidth = 7f * density * (1f - cutT * 0.5f)
            stroke.color = CsmPalette.withAlpha(CsmPalette.INK, alpha)
            canvas.drawLine(x - half, y, x + half, y, stroke)
            // 血线
            stroke.strokeWidth = 2.6f * density
            stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, alpha)
            canvas.drawLine(x - half, y, x + half, y, stroke)
            // 高光刃口
            stroke.strokeWidth = 1.1f * density
            stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, alpha)
            canvas.drawLine(x - half, y - 1.5f * density, x + half, y - 1.5f * density, stroke)
        }

        // 2) 交叉裂口：两条对角线 0–700ms
        val xT = (elapsed / 0.70f).coerceIn(0f, 1f)
        if (xT < 1f) {
            val grow = CsmEase.sear(xT)
            val fade = Math.pow((1f - xT).toDouble(), 1.4).toFloat()
            val len = reach * 0.42f * grow * intensity
            val angle = -38f
            for (sign in intArrayOf(1, -1)) {
                canvas.save()
                canvas.rotate(angle * sign, x, y)
                val p = Path().apply {
                    moveTo(x - len, y)
                    lineTo(x + len, y)
                }
                stroke.strokeWidth = 5f * density * (1f - xT * 0.6f)
                stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, (230 * fade).toInt().coerceIn(0, 255))
                canvas.drawPath(p, stroke)
                stroke.strokeWidth = 1.4f * density
                stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, (190 * fade).toInt().coerceIn(0, 255))
                canvas.drawPath(p, stroke)
                // 锯齿边
                val teeth = 14
                for (i in 0..teeth) {
                    val tx = x - len + (len * 2) * i / teeth
                    stroke.strokeWidth = 1.6f * density
                    stroke.color = CsmPalette.withAlpha(CsmPalette.EMBER, (150 * fade).toInt().coerceIn(0, 255))
                    canvas.drawLine(tx, y, tx + 5f * density, y - 7f * density * sign, stroke)
                }
                canvas.restore()
            }
        }

        // 3) 血珠与火星：一瞬间喷出
        if (elapsed < 0.025f && pool.aliveCount == 0) {
            spray(x, y, reach)
        }
        pool.update(dt, drag = 0.955f)
        pool.draw(canvas, fill)

        // 4) 中心冲击环
        val ringT = (elapsed / 0.42f).coerceIn(0f, 1f)
        if (ringT < 1f) {
            val radius = reach * 0.05f + ringT * reach * 0.30f
            stroke.strokeWidth = 3f * density * (1f - ringT * 0.8f)
            stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, ((1f - ringT) * (1f - ringT) * 220f).toInt())
            canvas.drawCircle(x, y, radius, stroke)
        }

        if (elapsed > 1.05f && pool.aliveCount == 0) {
            running = false
            onDone?.invoke()
            onDone = null
            lastFrame = 0L
            invalidate()
            return
        }
        postInvalidateOnAnimation()
    }

    private fun spray(x: Float, y: Float, reach: Float) {
        val count = (96 * Chainsaw.densityScale()).toInt().coerceAtLeast(24)
        repeat(count) {
            // 沿斩击方向 ±20° 扇形喷洒
            val base = if (Math.random() < 0.5) 0f else PI.toFloat()
            val ang = base + (Math.random().toFloat() - 0.5f) * 0.7f
            val speed = reach * (0.16f + Math.random().toFloat() * 0.5f)
            val color = when {
                Math.random() < 0.62 -> CsmPalette.BLOOD
                Math.random() < 0.42 -> CsmPalette.EMBER
                else -> CsmPalette.BONE
            }
            pool.emit(
                x, y,
                cos(ang) * speed,
                sin(ang) * speed - 60f,
                0.5f + Math.random().toFloat() * 0.55f,
                0.9f + Math.random().toFloat() * 2.2f * density,
                color,
                gravity = 380f
            )
        }
    }
}
