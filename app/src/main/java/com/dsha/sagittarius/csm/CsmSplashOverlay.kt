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
import android.view.View
import android.widget.FrameLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 签名时刻：冷启动开场「電鋸、起動」。
 *
 * 时间线（2.4s）：
 *   0.00–0.55s  墨黑底上，电次剪影从右侧冲入（残影 + 速度线），三鹰剪影从左下切入
 *   0.25–1.10s  电锯锯齿刀片横向撕裂画面，血红色裂纹沿对角线炸开
 *   0.35–1.60s  火星粒子爆发 + 血色冲击环
 *   0.70–1.70s  标题「CHAINSAW MAN」逐字砸入（粗黑体 + 红黑描边 + 抖动）
 *   0.90–1.80s  副标题「電次 × 三鷹」上浮
 *   2.20s       回调 onFinished（宿主移除）
 */
class CsmSplashOverlay(context: Context) : FrameLayout(context) {

    var onFinished: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val pool = CsmPool(200)
    private var denji: Bitmap? = null
    private var asuka: Bitmap? = null
    private var startNanos = 0L
    private var running = false
    private var done = false
    private var lastFrame = 0L
    private var burstDone = false
    private val totalMs = 2400L

    private val titleText = "CHAINSAW MAN"
    private val subText = "電次 × 三鷹"
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val softPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        letterSpacing = -0.04f
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.30f
    }
    private val path = Path()
    private val rect = RectF()

    init {
        setBackgroundColor(CsmPalette.INK)
        isClickable = true
        isFocusable = true
        runCatching {
            val assets = context.assets
            denji = BitmapFactory.decodeStream(assets.open("chainsaw/denji.jpg"))
            asuka = BitmapFactory.decodeStream(assets.open("chainsaw/asuka.jpg"))
        }
    }

    fun start() {
        if (running) return
        running = true
        startNanos = System.nanoTime()
        setLayerType(LAYER_TYPE_HARDWARE, null)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!running) return
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = now
        val elapsed = (now - startNanos) / 1_000_000L
        val t = (elapsed / totalMs.toFloat()).coerceIn(0f, 1f)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.42f

        // 0) 墨黑底 + 暗角
        canvas.drawColor(CsmPalette.INK)
        paint.shader = RadialGradient(
            cx, cy, w * 0.9f,
            intArrayOf(CsmPalette.withAlpha(CsmPalette.BLOOD_DEEP, 60), CsmPalette.INK),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // 1) 速度线：从右侧冲入的黑红线
        val speed = CsmEase.smooth((t / 0.38f).coerceIn(0f, 1f))
        if (speed > 0.01f && t < 0.65f) {
            val lines = 14
            for (i in 0 until lines) {
                val y = h * (0.08f + i * 0.062f) + sin(i * 1.7f) * 10f * density
                val len = w * (0.55f + 0.45f * ((i * 37) % 10) / 10f) * speed
                val start = w - len * (0.98f - 0.18f * (i % 3))
                stroke.strokeWidth = (1f + (i % 4)) * density
                stroke.color = CsmPalette.withAlpha(
                    if (i % 3 == 0) CsmPalette.EMBER else CsmPalette.BONE,
                    (speed * 150 * (1f - t / 0.65f)).toInt().coerceIn(0, 255)
                )
                canvas.drawLine(start, y, w + 20f, y - 8f * density, stroke)
            }
        }

        // 2) 角色剪影冲入：电次从右、三鹰从左
        drawHero(canvas, denji, cx + w * 0.30f, h * 0.20f, w * 0.62f, (t / 0.36f).coerceIn(0f, 1f), 1f)
        drawHero(canvas, asuka, cx - w * 0.30f, h * 0.34f, w * 0.52f, ((t - 0.12f) / 0.40f).coerceIn(0f, 1f), -1f)

        // 3) 锯刃撕裂：一条贯穿画面的血红裂口（随时间张开）
        val tear = CsmEase.smooth(((t - 0.22f) / 0.35f).coerceIn(0f, 1f))
        if (tear > 0.01f) {
            val gap = h * 0.030f * tear
            val topY = cy - gap
            val botY = cy + gap
            // 黑红裂口主体
            path.reset()
            path.moveTo(-w * 0.1f, topY + sin(t * 12f) * 6f * density)
            path.lineTo(w * 1.1f, topY - 8f * density)
            path.lineTo(w * 1.1f, botY + 8f * density)
            path.lineTo(-w * 0.1f, botY - sin(t * 11f) * 6f * density)
            path.close()
            softPaint.shader = android.graphics.LinearGradient(
                0f, topY, 0f, botY,
                intArrayOf(
                    CsmPalette.withAlpha(CsmPalette.BLOOD, 0),
                    CsmPalette.withAlpha(CsmPalette.BLOOD, 235),
                    CsmPalette.withAlpha(CsmPalette.EMBER, 235),
                    CsmPalette.withAlpha(CsmPalette.BLOOD, 0)
                ),
                floatArrayOf(0f, 0.3f, 0.7f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, softPaint)
            softPaint.shader = null
            // 锯齿：裂口上下两排
            val teeth = 26
            stroke.strokeWidth = 2.2f * density
            stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, (230 * tear).toInt())
            val step = w / teeth
            var x = -w * 0.05f
            while (x < w * 1.05f) {
                canvas.drawLine(x, topY, x + step * 0.5f, topY - gap * 1.5f, stroke)
                canvas.drawLine(x, botY, x + step * 0.5f, botY + gap * 1.5f, stroke)
                x += step
            }
        }

        // 4) 火星爆发 + 血色冲击环
        if (t >= 0.30f && !burstDone) {
            burstDone = true
            burst(cx, cy, w)
        }
        pool.update(dt, drag = 0.965f)
        pool.draw(canvas, paint)
        val ringT = ((t - 0.30f) / 0.45f).coerceIn(0f, 1f)
        if (ringT > 0f && ringT < 1f) {
            val radius = w * 0.08f + ringT * w * 0.72f
            stroke.strokeWidth = 3.2f * density * (1f - ringT * 0.8f)
            stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, ((1f - ringT) * (1f - ringT) * 235f).toInt())
            canvas.drawCircle(cx, cy, radius, stroke)
            stroke.strokeWidth = 1.2f * density
            stroke.color = CsmPalette.withAlpha(CsmPalette.BONE, ((1f - ringT) * 140f).toInt())
            canvas.drawCircle(cx, cy, radius * 0.93f, stroke)
        }

        // 5) 标题砸入：字距收紧 + 红黑描边 + 轻微抖动
        val titleT = ((t - 0.42f) / 0.34f).coerceIn(0f, 1f)
        if (titleT > 0f) {
            val s = CsmEase.spring(titleT, 0.5f)
            val jitter = if (t < 0.86f) (1f - (t - 0.42f) / 0.44f) * 5f * density else 0f
            val jx = sin(now / 9_000_000f) * jitter
            val jy = cos(now / 7_000_000f) * jitter
            val size = w * 0.135f + w * 0.045f * (1f - s) * 0f
            textPaint.textSize = size
            textPaint.shader = null
            val y = cy - 18f * density
            // 斜体切片感：先画红影再画本体
            canvas.save()
            canvas.translate(cx + jx, y + jy)
            canvas.rotate(-3.2f)
            canvas.scale(0.80f + 0.20f * s, 0.80f + 0.20f * s)
            textPaint.color = CsmPalette.withAlpha(CsmPalette.BLOOD_DEEP, (215 * titleT).toInt())
            textPaint.letterSpacing = 0.02f - 0.06f * s
            canvas.drawText(titleText, 3f * density, 3f * density, textPaint)
            textPaint.color = CsmPalette.BONE
            canvas.drawText(titleText, 0f, 0f, textPaint)
            stroke.strokeWidth = 1.6f * density
            stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, (200 * titleT).toInt())
            stroke.style = Paint.Style.STROKE
            stroke.textSize = textPaint.textSize
            stroke.typeface = textPaint.typeface
            stroke.letterSpacing = textPaint.letterSpacing
            stroke.textAlign = Paint.Align.CENTER
            canvas.drawText(titleText, 0f, 0f, stroke)
            canvas.restore()
        }

        // 6) 副标题
        val subT = ((t - 0.55f) / 0.36f).coerceIn(0f, 1f)
        if (subT > 0f) {
            subPaint.textSize = w * 0.048f
            subPaint.color = CsmPalette.withAlpha(CsmPalette.EMBER, (220 * CsmEase.smooth(subT)).toInt())
            subPaint.letterSpacing = 0.42f - 0.12f * CsmEase.smooth(subT)
            canvas.drawText(subText, cx, cy + 54f * density + (1f - CsmEase.smooth(subT)) * 14f * density, subPaint)
        }

        if (t >= 1f && !done) {
            done = true
            running = false
            post { onFinished?.invoke() }
            return
        }
        postInvalidateOnAnimation()
    }

    private fun drawHero(
        canvas: Canvas,
        bmp: Bitmap?,
        cx: Float,
        top: Float,
        width: Float,
        progress: Float,
        dir: Float
    ) {
        val b = bmp ?: return
        if (progress <= 0f) return
        val s = CsmEase.sear(progress)
        val height = width * b.height / b.width
        val x = cx + (1f - s) * dir * width * 0.75f
        val alpha = (0.85f * s).coerceIn(0f, 1f)
        // 残影：4 层拖尾
        for (i in 3 downTo 1) {
            val ghostX = x - i * dir * width * 0.06f * (1f - s * 0.6f)
            paint.alpha = ((alpha * 0.10f * (4 - i)) * 255f).toInt().coerceIn(0, 255)
            paint.colorFilter = android.graphics.PorterDuffColorFilter(CsmPalette.BLOOD, android.graphics.PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(b, null, RectF(ghostX - width / 2f, top, ghostX + width / 2f, top + height), paint)
        }
        paint.colorFilter = null
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(b, null, RectF(x - width / 2f, top, x + width / 2f, top + height), paint)
        paint.alpha = 255
    }

    private fun burst(cx: Float, cy: Float, w: Float) {
        val count = (120 * Chainsaw.densityScale()).toInt().coerceAtLeast(30)
        repeat(count) {
            val ang = (Math.random() * PI * 2).toFloat()
            val speed = w * (0.20f + Math.random().toFloat() * 0.75f)
            val color = when {
                Math.random() < 0.55 -> CsmPalette.BLOOD
                Math.random() < 0.4 -> CsmPalette.EMBER
                else -> CsmPalette.BONE
            }
            pool.emit(
                cx + cos(ang) * w * 0.03f,
                cy + sin(ang) * w * 0.03f,
                cos(ang) * speed,
                sin(ang) * speed,
                0.9f + Math.random().toFloat() * 1.0f,
                1.0f + Math.random().toFloat() * 2.6f,
                color,
                gravity = 260f
            )
        }
    }
}
