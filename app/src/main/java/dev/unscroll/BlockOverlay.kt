package dev.unscroll

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.unscroll.ui.Theme

/**
 * The full-screen "Blocked" card. Drawn as an accessibility overlay, which needs no
 * "Display over other apps" permission. It swallows taps but never takes focus, so the
 * Back press still reaches the app underneath.
 */
class BlockOverlay(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var titleView: TextView? = null
    private val hide = Runnable { remove() }

    fun show(title: String, durationMs: Long = 1200) {
        handler.removeCallbacks(hide)
        if (view == null) {
            val v = build(title)
            try {
                wm.addView(v, layoutParams())
                view = v
            } catch (e: RuntimeException) {
                Log.w(Inspector.TAG, "could not show overlay", e)
                return
            }
        } else {
            titleView?.text = title
        }
        handler.postDelayed(hide, durationMs)
    }

    fun remove() {
        handler.removeCallbacks(hide)
        val v = view ?: return
        view = null
        titleView = null
        try {
            wm.removeViewImmediate(v)
        } catch (_: RuntimeException) {
            // Already gone.
        }
    }

    private fun layoutParams(): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0
        return lp
    }

    private fun build(title: String): View {
        val ctx = service
        val dp = { v: Int -> Theme.dp(ctx, v) }

        val t = TextView(ctx).apply {
            text = title
            setTextColor(Theme.TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        titleView = t
        val sub = TextView(ctx).apply {
            text = "Not today. Go do something real."
            setTextColor(Theme.MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        val bar = View(ctx).apply { background = Theme.rounded(Theme.ACCENT, dp(2).toFloat()) }

        // Full-width column with explicit full-width rows: wrap_content sizing inside an
        // accessibility overlay can collapse to the narrow accent bar and clip the text.
        val fullWidth = { LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT) }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), 0, dp(32), 0)
            addView(bar, LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                bottomMargin = dp(24)
                gravity = Gravity.CENTER_HORIZONTAL
            })
            addView(t, fullWidth())
            addView(sub, fullWidth())
        }
        return FrameLayout(ctx).apply {
            setBackgroundColor(Theme.OVERLAY)
            isClickable = true // swallow taps so you can't tap straight back in
            contentDescription = title
            addView(
                column,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }
    }
}
