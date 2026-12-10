package dev.unscroll.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView

/** Colours, sizes and a few hand-made building blocks. No stock widgets. */
object Theme {
    val BG = Color.parseColor("#0E0F13")
    val CARD = Color.parseColor("#17191F")
    val LINE = Color.parseColor("#262932")
    val TEXT = Color.parseColor("#F3F1EA")
    val MUTED = Color.parseColor("#9A9CA6")
    val ACCENT = Color.parseColor("#FF5A4E")
    val ON = Color.parseColor("#3DDC97")
    val OFF_TRACK = Color.parseColor("#33363F")
    val OVERLAY = Color.parseColor("#F20B0B0F")

    fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun rounded(color: Int, radius: Float, strokeColor: Int? = null, strokeWidth: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (strokeColor != null) setStroke(strokeWidth, strokeColor)
        }

    fun text(ctx: Context, value: String, sizeSp: Float, color: Int = TEXT, medium: Boolean = false): TextView =
        TextView(ctx).apply {
            text = value
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setLineSpacing(0f, 1.15f)
            if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    /** Disabled controls stay visible but faded, and TalkBack announces them as disabled. */
    fun setUsable(v: View, usable: Boolean) {
        v.isEnabled = usable
        v.alpha = if (usable) 1f else 0.4f
    }

    fun card(ctx: Context): Drawable = rounded(CARD, dp(ctx, 16).toFloat(), LINE, dp(ctx, 1))

    /** A styled button built from a TextView; screen readers announce it as a button. */
    fun button(ctx: Context, label: String, secondary: Boolean = false, onClick: () -> Unit): TextView {
        val radius = dp(ctx, 12).toFloat()
        val content = if (secondary) rounded(Color.TRANSPARENT, radius, LINE, dp(ctx, 1)) else rounded(ACCENT, radius)
        val mask = rounded(Color.WHITE, radius)
        return text(ctx, label, 16f, if (secondary) TEXT else Color.parseColor("#1A0B09"), medium = true).apply {
            gravity = Gravity.CENTER
            background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), content, mask)
            setPadding(dp(ctx, 18), dp(ctx, 14), dp(ctx, 18), dp(ctx, 14))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                }
            }
        }
    }
}
