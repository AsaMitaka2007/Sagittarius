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
    private var grainTile: Bitmap? = null

    private fun buildGrain(): Bitmap {
        // 纸纹颗粒：极低对比度、单色微亮噪点（旧版 18~40 alpha 且黑白随机，平铺后像彩色电视雪花）
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rnd = java.util.Random(7)
        val pixels = IntArray(size * size)
        for (i in pixels.indices) {
            val v = 232 + rnd.nextInt(24)
            pixels[i] = Color.argb(rnd.nextInt(5), v, v, v)
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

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
        // 剧画式斜切带：两条细长的斜向血带（用 Path + 渐变，不再旋转矩形以免出现左侧整块色栏）
        softPaint.color = CsmPalette.withAlpha(CsmPalette.BLOOD_DEEP, 40)
        val band = Path()
        band.moveTo(-w * 0.15f, h * 0.26f)
        band.lineTo(w * 1.15f, h * -0.02f)
        band.lineTo(w * 1.15f, h * 0.02f)
        band.lineTo(-w * 0.15f, h * 0.30f)
        band.close()
        c.drawPath(band, softPaint)
        val band2 = Path()
        band2.moveTo(-w * 0.15f, h * 0.86f)
        band2.lineTo(w * 1.15f, h * 0.58f)
        band2.lineTo(w * 1.15f, h * 0.615f)
        band2.lineTo(-w * 0.15f, h * 0.90f)
        band2.close()
        c.drawPath(band2, softPaint)
        // 纸纹颗粒：极低对比度细噪点，直接 1:1 逐像素绘制（避免 tile 放大成色块/雪花）
        val grain = grainTile ?: buildGrain().also { grainTile = it }
        val gp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        gp.alpha = 8
        var gy = 0f
        while (gy < h) {
            var gx = 0f
            while (gx < w) {
                c.drawBitmap(grain, gx, gy, gp)
                gx += grain.width
            }
            gy += grain.height
        }
        gp.alpha = 255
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

    private val portraitClip = Path()
    private val portraitRect = android.graphics.RectF()
    private val portraitShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val portraitLayer = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fadeRect = android.graphics.RectF()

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
        // 圆角裁切 + 底部渐隐，避免贴图直角生硬
        portraitRect.set(x - width / 2f, y, x + width / 2f, y + height)
        portraitClip.reset()
        portraitClip.addRoundRect(portraitRect, width * 0.14f, width * 0.14f, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(portraitClip)
        canvas.translate(x, y)
        canvas.scale(if (flip) -1f else 1f, 1f)
        portraitLayer.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(b, null, android.graphics.RectF(-width / 2f, 0f, width / 2f, height), portraitLayer)
        // 底部渐隐：在图片上叠一层墨黑渐变
        canvas.scale(if (flip) -1f else 1f, 1f)
        fadeRect.set(x - width / 2f, y + height * 0.50f, x + width / 2f, y + height)
        portraitShaderPaint.shader = android.graphics.LinearGradient(
            0f, y + height * 0.50f, 0f, y + height,
            intArrayOf(CsmPalette.withAlpha(CsmPalette.INK, 0), CsmPalette.withAlpha(CsmPalette.INK, 240)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(fadeRect, portraitShaderPaint)
        portraitShaderPaint.shader = null
        canvas.restoreToCount(save)
        portraitLayer.alpha = 255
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
