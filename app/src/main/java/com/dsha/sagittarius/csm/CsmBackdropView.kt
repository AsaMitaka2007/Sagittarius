package com.dsha.sagittarius.csm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * 电锯人全屏氛围底图：
 *   - 墨黑底 + 两道交叉的血色斜切光带（剧画式分镜）
 *   - 远景纸纹、微光颗粒、飞溅火星（粒子池）
 *   - 角色剪影：右侧电次、左侧三鹰（低透明度、慢速漂移）
 *   - 底纹：高速旋转的锯齿齿轮（缓慢，不抢内容）
 *
 * 低档位只画静态层；所有渐变换算都在缓存位图里做。
 */
class CsmBackdropView(context: Context) : View(context) {

    private var attached = false
    private var frozen = false
    private var w = 0
    private var h = 0
    private var density = resources.displayMetrics.density

    private var denji: Bitmap? = null
    private var asuka: Bitmap? = null
    private var pochita: Bitmap? = null
    private val pool = CsmPool(120)
    private var spawnAcc = 0f
    private var lastFrame = 0L

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val softPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private var grade: Bitmap? = null
    private var gradeCanvas: Canvas? = null

    init {
        isClickable = false
        isFocusable = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
        // 资源在挂载时加载；没有角色图时全部退化为纯 Canvas 绘制
        runCatching {
            val assets = context.assets
            denji = BitmapFactory.decodeStream(assets.open("chainsaw/denji.jpg"))
            asuka = BitmapFactory.decodeStream(assets.open("chainsaw/asuka.jpg"))
            pochita = BitmapFactory.decodeStream(assets.open("chainsaw/pochita.jpg"))
        }
    }

    /** 页面不可见时冻结（宿主调用）。 */
    fun setFrozen(value: Boolean) {
        if (frozen == value) return
        frozen = value
        if (!value) invalidate()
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        this.w = w
        this.h = h
        reinstallGrade()
    }

    private fun reinstallGrade() {
        if (w <= 0 || h <= 0) return
        val lw = (w * 0.5f).toInt().coerceAtLeast(1)
        val lh = (h * 0.5f).toInt().coerceAtLeast(1)
        grade?.recycle()
        val bmp = Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888)
        grade = bmp
        val c = Canvas(bmp)
        c.scale(0.5f, 0.5f)
        // 墨黑底
        c.drawColor(CsmPalette.INK)
        // 血色光晕：右上 + 左下，像被砍开的伤口
        paint.shader = RadialGradient(
            w * 0.86f, h * 0.10f, w * 1.05f,
            intArrayOf(
                CsmPalette.withAlpha(CsmPalette.BLOOD, 120),
                CsmPalette.withAlpha(CsmPalette.BLOOD_DEEP, 46),
                CsmPalette.withAlpha(CsmPalette.INK, 0)
            ),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = RadialGradient(
            w * 0.06f, h * 0.88f, w * 0.95f,
            intArrayOf(
                CsmPalette.withAlpha(CsmPalette.EMBER, 80),
                CsmPalette.withAlpha(CsmPalette.BLOOD_DEEP, 30),
                CsmPalette.withAlpha(CsmPalette.INK, 0)
            ),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        // 剧画式斜切带：两条大角度黑红带
        softPaint.color = CsmPalette.withAlpha(CsmPalette.BLOOD_DEEP, 46)
        c.save()
        c.rotate(-24f, w / 2f, h / 2f)
        c.drawRect(-w * 0.4f, h * 0.30f, w * 1.4f, h * 0.34f, softPaint)
        c.drawRect(-w * 0.4f, h * 0.72f, w * 1.4f, h * 0.745f, softPaint)
        c.restore()
        // 纸纹颗粒
        paint.alpha = 26
        val rnd = java.util.Random(7)
        var y = 0f
        while (y < h) {
            var x = 0f
            while (x < w) {
                paint.color = if (rnd.nextBoolean()) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
                c.drawRect(x, y, x + 2f, y + 2f, paint)
                x += 4f
            }
            y += 4f
        }
        paint.alpha = 255
    }

    override fun onDraw(canvas: Canvas) {
        if (!attached || w <= 0) return
        val t = Chainsaw.time
        if (frozen) return
        if (grade == null) reinstallGrade()
        grade?.let { canvas.drawBitmap(it, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG)) }

        // 角色剪影：右侧电次（暖橙发色）、左侧三鹰（纯黑发）
        drawPortrait(canvas, denji, w * 0.78f, h * 0.16f, w * 0.62f, 0.14f, t * 6f, true)
        drawPortrait(canvas, asuka, w * 0.16f, h * 0.52f, w * 0.58f, 0.12f, -t * 5f, false)

        // 锯齿齿轮：底部缓慢旋转
        drawGear(canvas, w * 0.88f, h * 0.86f, w * 0.34f, t * 0.20f, 0.30f)
        drawGear(canvas, w * 0.10f, h * 0.30f, w * 0.22f, -t * 0.13f, 0.16f)

        // 火星粒子（低档位不上）
        if (Chainsaw.allowsHeavy()) {
            updateSparks(t)
            pool.draw(canvas, paint)
        }
        // 扫描线：缓慢横扫的一条细血线
        val scan = ((t * 0.09f) % 1.4f) * h - h * 0.2f
        softPaint.color = CsmPalette.withAlpha(CsmPalette.BLOOD, 60)
        canvas.drawRect(0f, scan, w.toFloat(), scan + 1.5f * density, softPaint)
    }

    private fun drawPortrait(
        canvas: Canvas,
        bmp: Bitmap?,
        cx: Float,
        top: Float,
        width: Float,
        alpha: Float,
        drift: Float,
        flip: Boolean
    ) {
        val b = bmp ?: return
        val height = width * b.height / b.width
        val y = top + sin(drift * 0.6f) * height * 0.012f
        val x = cx + sin(drift * 0.3f) * width * 0.02f
        paint.reset()
        paint.isAntiAlias = true
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        val save = canvas.save()
        canvas.translate(x, y)
        canvas.scale(if (flip) -1f else 1f, 1f)
        canvas.drawBitmap(b, null, android.graphics.RectF(-width / 2f, 0f, width / 2f, height), paint)
        canvas.restoreToCount(save)
        paint.alpha = 255
    }

    private fun drawGear(canvas: Canvas, cx: Float, cy: Float, r: Float, angle: Float, alpha: Float) {
        val teeth = 14
        path.reset()
        for (i in 0 until teeth * 2) {
            val a = angle + i * Math.PI.toFloat() / teeth
            val rr = if (i % 2 == 0) r else r * 0.84f
            val x = cx + cos(a) * rr
            val y = cy + sin(a) * rr
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        stroke.strokeWidth = 1.6f * density
        stroke.color = CsmPalette.withAlpha(CsmPalette.BLOOD, (alpha * 255f).toInt())
        canvas.drawPath(path, stroke)
        stroke.strokeWidth = 1f * density
        stroke.color = CsmPalette.withAlpha(CsmPalette.EMBER, (alpha * 200f).toInt())
        canvas.drawCircle(cx, cy, r * 0.45f, stroke)
        canvas.drawCircle(cx, cy, r * 0.24f, stroke)
    }

    private fun updateSparks(t: Float) {
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = now
        pool.update(dt, drag = 0.99f)
        spawnAcc += dt * 26f * Chainsaw.densityScale()
        while (spawnAcc > 1f) {
            spawnAcc -= 1f
            pool.emit(
                (Math.random().toFloat()) * w,
                h * (0.9f + Math.random().toFloat() * 0.1f),
                (Math.random().toFloat() - 0.5f) * 40f,
                -(60f + Math.random().toFloat() * 110f),
                1.6f + Math.random().toFloat() * 1.6f,
                0.8f + Math.random().toFloat() * 2.0f,
                if (Math.random() < 0.6f) CsmPalette.BLOOD else CsmPalette.EMBER
            )
        }
    }
}
