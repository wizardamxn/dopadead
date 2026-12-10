package dev.unscroll.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A row of hand-made "pick one" chips. Screen readers hear each chip as a radio button
 * with its selected state; disabled chips are faded and announced as disabled.
 */
class ChipGroupView(
    context: Context,
    labels: List<String>,
    private val onPick: (Int) -> Unit,
) : LinearLayout(context) {

    private var selected = -1

    private val chips: List<TextView> = labels.mapIndexed { i, label ->
        Theme.text(context, label, 15f, medium = true).apply {
            gravity = Gravity.CENTER
            val pad = Theme.dp(context, 10)
            setPadding(pad, pad, pad, pad)
            isClickable = true
            isFocusable = true
            setOnClickListener { onPick(i) }
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.RadioButton"
                    info.isCheckable = true
                    info.isChecked = i == selected
                }
            }
        }
    }

    init {
        orientation = HORIZONTAL
        chips.forEachIndexed { i, chip ->
            addView(chip, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i > 0) marginStart = Theme.dp(context, 8)
            })
        }
    }

    fun render(selectedIndex: Int, enabled: (Int) -> Boolean) {
        selected = selectedIndex
        val r = Theme.dp(context, 10).toFloat()
        chips.forEachIndexed { i, chip ->
            val on = i == selectedIndex
            chip.background = if (on) Theme.rounded(Theme.TEXT, r) else Theme.rounded(Theme.BG, r, Theme.LINE, Theme.dp(context, 1))
            chip.setTextColor(if (on) Theme.BG else Theme.TEXT)
            Theme.setUsable(chip, enabled(i))
        }
    }
}
