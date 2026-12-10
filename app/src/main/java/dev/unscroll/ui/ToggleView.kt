package dev.unscroll.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * A hand-drawn on/off switch. Screen readers hear it as a switch with its on/off state;
 * D-pad and keyboard users can focus it and press Enter.
 */
class ToggleView(context: Context) : View(context) {

    var onChange: ((Boolean) -> Unit)? = null

    var isChecked: Boolean = false
        private set

    private var progress = 0f // 0 = off, 1 = on
    private var animator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Theme.TEXT }
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Theme.dp(context, 2).toFloat()
        color = Theme.TEXT
    }
    private val track = RectF()

    init {
        isClickable = true
        isFocusable = true
        defaultFocusHighlightEnabled = false
        setOnClickListener { setChecked(!isChecked, notify = true) }
    }

    fun setChecked(value: Boolean, notify: Boolean = false, animate: Boolean = true) {
        if (value == isChecked) return
        isChecked = value
        animator?.cancel()
        val target = if (value) 1f else 0f
        if (animate && isAttachedToWindow) {
            animator = ValueAnimator.ofFloat(progress, target).apply {
                duration = 160
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            progress = target
            invalidate()
        }
        if (notify) onChange?.invoke(value)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(Theme.dp(context, 56), Theme.dp(context, 36))
    }

    override fun onDraw(canvas: Canvas) {
        val pad = Theme.dp(context, 4).toFloat()
        track.set(pad, pad, width - pad, height - pad)
        val r = track.height() / 2f
        trackPaint.color = blend(Theme.OFF_TRACK, Theme.ON, progress)
        canvas.drawRoundRect(track, r, r, trackPaint)

        val thumbR = r - Theme.dp(context, 3)
        val cx = track.left + r + (track.width() - 2 * r) * progress
        canvas.drawCircle(cx, track.centerY(), thumbR, thumbPaint)

        if (isFocused) {
            val f = RectF(1f, 1f, width - 1f, height - 1f)
            canvas.drawRoundRect(f, f.height() / 2f, f.height() / 2f, focusPaint)
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        invalidate()
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.4f
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Switch"

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isCheckable = true
        info.isChecked = isChecked
    }

    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.isChecked = isChecked
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        fun ch(shift: Int) = (((from shr shift) and 0xFF) + (((to shr shift) and 0xFF) - ((from shr shift) and 0xFF)) * t).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
