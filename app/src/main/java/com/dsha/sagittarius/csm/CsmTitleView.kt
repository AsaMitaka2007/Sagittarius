package com.dsha.sagittarius.csm

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/**
 * 电锯人艺术字标题：粗黑体 + 红黑描边 + 斜切阴影 + 随机抖动（漫画拟声字感）。
 */
class CsmTitleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private var attached = false

    init {
        textSize = 42f
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
        letterSpacing = -0.02f
        setTextColor(CsmPalette.BONE)
        setShadowLayer(6f, 3f, 3f, CsmPalette.withAlpha(CsmPalette.BLOOD, 200))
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
    }

    override fun onDraw(canvas: Canvas) {
        val t = Chainsaw.time
        val jitter = if (Chainsaw.allowsHeavy()) kotlin.math.sin(t * 7f) * 0.6f else 0f
        val save = canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        canvas.translate(jitter, 0f)
        // 斜切红色底影
        val text = text?.toString().orEmpty()
        if (text.isNotEmpty()) {
            stroke.textSize = paint.textSize
            stroke.typeface = paint.typeface
            stroke.letterSpacing = paint.letterSpacing
            stroke.strokeWidth = 2.2f * resources.displayMetrics.density
            stroke.color = CsmPalette.BLOOD
            val x = paddingLeft + totalPaddingLeft + jitter
            val y = paddingTop + totalPaddingTop - paint.ascent()
            canvas.drawText(text, x + 4f, y + 4f, stroke)
        }
        super.onDraw(canvas)
        canvas.restoreToCount(save)
    }
}
