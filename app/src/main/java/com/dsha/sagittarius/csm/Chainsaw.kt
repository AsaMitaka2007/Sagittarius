package com.dsha.sagittarius.csm

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.view.Choreographer
import android.view.View
import kotlin.math.pow

/**
 * 电锯人（Chainsaw Man）彩蛋主题运行时：
 *   - 单帧时钟（只在有注册 View 时运行，页面销毁自动停）
 *   - 色彩系统：血、火、钢、纸、骨
 *   - 降级：低内存 / 关闭动画 / API<29 → LOW 档（粒子减量、停止全屏叠加）
 */
object Chainsaw {

    enum class Tier { HIGH, MID, LOW }

    @Volatile
    var time: Float = 0f
        private set

    @Volatile
    var dt: Float = 0.016f
        private set

    @Volatile
    var tier: Tier = Tier.HIGH
        private set

    @Volatile
    var enabled: Boolean = true
        private set

    private var attached = false
    private val listeners = ArrayList<View>()
    private val lastFrame = LongArray(1)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            onFrame(frameTimeNanos)
        }
    }

    fun init(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val lowRam = am?.isLowRamDevice == true
        val animator = try {
            Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } catch (_: Exception) {
            1f
        }
        val api = Build.VERSION.SDK_INT
        enabled = animator > 0f
        tier = when {
            api < Build.VERSION_CODES.Q || !enabled -> Tier.LOW
            lowRam -> Tier.MID
            api >= Build.VERSION_CODES.TIRAMISU -> Tier.HIGH
            else -> Tier.MID
        }
    }

    fun register(view: View) {
        if (!listeners.contains(view)) listeners.add(view)
        if (!attached) {
            attached = true
            lastFrame[0] = 0L
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun unregister(view: View) {
        listeners.remove(view)
        if (listeners.isEmpty() && attached) {
            attached = false
            Choreographer.getInstance().removeFrameCallback(frameCallback)
        }
    }

    private fun onFrame(frameTimeNanos: Long) {
        if (!attached) return
        val prev = lastFrame[0]
        if (prev != 0L) {
            val d = ((frameTimeNanos - prev) / 1_000_000_000f).coerceIn(0f, 0.05f)
            dt = d
            time += d
        }
        lastFrame[0] = frameTimeNanos
        var i = 0
        while (i < listeners.size) {
            val v = listeners[i]
            if (v.isAttachedToWindow) v.invalidate()
            i++
        }
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun allowsHeavy(): Boolean = enabled && tier != Tier.LOW

    fun densityScale(): Float = when (tier) {
        Tier.HIGH -> 1f
        Tier.MID -> 0.6f
        Tier.LOW -> 0.22f
    }

    fun dp(context: Context, value: Float): Float = value * context.resources.displayMetrics.density
    fun dp(resources: Resources, value: Float): Float = value * resources.displayMetrics.density
}

/** 电锯人色板（血 / 火 / 钢 / 纸 / 骨）。 */
object CsmPalette {
    const val INK = 0xFF0A0909.toInt()
    const val BLOOD = 0xFFC62828.toInt()
    const val BLOOD_DEEP = 0xFF7F0F0F.toInt()
    const val EMBER = 0xFFFF6B2C.toInt()
    const val GOLD = 0xFFFFB300.toInt()
    const val STEEL = 0xFFD8DEE6.toInt()
    const val BONE = 0xFFFFE9D6.toInt()
    const val PAPER = 0xFFF4F0E8.toInt()
    const val INK_BLUE = 0xFF12161C.toInt()

    fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    fun blend(a: Int, b: Int, t: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
        return Color.rgb(r, g, bl)
    }

    /** 血与火的双色扫描带（锯齿边缘用）。 */
    fun edgeStops(alpha: Int): IntArray = intArrayOf(
        withAlpha(BLOOD, alpha),
        withAlpha(EMBER, alpha),
        withAlpha(BONE, alpha),
        withAlpha(BLOOD, alpha)
    )
}

/** 缓动工具。 */
object CsmEase {
    fun smooth(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun overshoot(t: Float, tension: Float = 1.6f): Float {
        val x = t - 1f
        return 1f + (tension + 1f) * x * x * x + tension * x * x
    }

    fun spring(t: Float, damping: Float = 0.42f): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val omega = 13f
        val wd = omega * kotlin.math.sqrt(1f - damping * damping)
        return 1f - kotlin.math.exp(-damping * omega * t) *
            (kotlin.math.cos(wd * t) + (damping * omega / wd) * kotlin.math.sin(wd * t))
    }

    fun sear(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
}

/** 预分配绘制笔触。 */
object CsmPaints {
    val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
    }
    val fillSoft = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
        isDither = true
    }
    val glow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
        isDither = true
    }
    val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
        letterSpacing = -0.02f
    }
}

/** 径向辉光：无 BlurMaskFilter，全版本可用。 */
object CsmGlow {
    fun radial(
        canvas: android.graphics.Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        coreAlpha: Float
    ) {
        if (radius <= 0f) return
        val a = (coreAlpha.coerceIn(0f, 1f) * 255f).toInt()
        val p = CsmPaints.glow
        p.shader = android.graphics.RadialGradient(
            cx, cy, radius,
            intArrayOf(
                CsmPalette.withAlpha(color, a),
                CsmPalette.withAlpha(color, a / 3),
                CsmPalette.withAlpha(color, 0)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, p)
        p.shader = null
    }
}

/** 无分配的粒子池。 */
class CsmPool(private val capacity: Int = 200) {

    class P {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var life = 0f
        var maxLife = 1f
        var size = 2f
        var color = 0
        var gravity = 0f
        var active = false
    }

    private val pool = Array(capacity) { P() }
    private var head = 0
    var aliveCount = 0
        private set

    fun emit(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        maxLife: Float,
        size: Float,
        color: Int,
        gravity: Float = 0f
    ) {
        var tries = 0
        while (tries < capacity) {
            val p = pool[head]
            head = (head + 1) % capacity
            if (!p.active) {
                p.x = x; p.y = y; p.vx = vx; p.vy = vy
                p.life = 0f; p.maxLife = maxLife; p.size = size
                p.color = color; p.gravity = gravity; p.active = true
                aliveCount++
                return
            }
            tries++
        }
        val p = pool[head]
        p.x = x; p.y = y; p.vx = vx; p.vy = vy
        p.life = 0f; p.maxLife = maxLife; p.size = size
        p.color = color; p.gravity = gravity; p.active = true
    }

    fun update(dt: Float, drag: Float = 0.985f) {
        aliveCount = 0
        for (p in pool) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }
            p.vx *= drag
            p.vy = (p.vy + p.gravity * dt) * drag
            p.x += p.vx * dt
            p.y += p.vy * dt
            aliveCount++
        }
    }

    fun draw(canvas: android.graphics.Canvas, paint: android.graphics.Paint) {
        for (p in pool) {
            if (!p.active) continue
            val k = 1f - p.life / p.maxLife
            paint.color = CsmPalette.withAlpha(p.color, (k * k * 255f).toInt().coerceIn(0, 255))
            canvas.drawCircle(p.x, p.y, p.size * (0.4f + 0.6f * k), paint)
        }
    }

    fun clear() {
        for (p in pool) p.active = false
        aliveCount = 0
    }

    fun forEach(block: (P) -> Unit) {
        for (p in pool) if (p.active) block(p)
    }
}
