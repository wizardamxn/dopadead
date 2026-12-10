package dev.unscroll

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * UiTree backed by real accessibility nodes. Every node handed out is remembered and
 * recycled together in close() (needed on Android 8–12, a no-op from 13 on), so nothing
 * is recycled while matching is still reading it.
 */
class AndroidUiTree(rootInfo: AccessibilityNodeInfo?) : UiTree {
    private val fetched = ArrayList<AccessibilityNodeInfo>()

    override val root: UiNode? = rootInfo?.let { wrap(it) }

    fun wrap(info: AccessibilityNodeInfo): UiNode {
        fetched += info
        return Node(info)
    }

    override fun findById(fullId: String): List<UiNode> {
        val r = (root as? Node)?.info ?: return emptyList()
        val found: List<AccessibilityNodeInfo> = r.findAccessibilityNodeInfosByViewId(fullId) ?: return emptyList()
        return found.map { wrap(it) }
    }

    override fun close() {
        if (Build.VERSION.SDK_INT < 33) {
            for (n in fetched) {
                try {
                    @Suppress("DEPRECATION")
                    n.recycle()
                } catch (_: IllegalStateException) {
                    // Already recycled; harmless.
                }
            }
        }
        fetched.clear()
    }

    private inner class Node(val info: AccessibilityNodeInfo) : UiNode {
        override val viewId: String? get() = info.viewIdResourceName
        override val text: CharSequence? get() = info.text
        override val desc: CharSequence? get() = info.contentDescription
        override val className: CharSequence? get() = info.className
        override val isSelected: Boolean get() = info.isSelected
        override val isVisible: Boolean get() = info.isVisibleToUser
        override val childCount: Int get() = info.childCount
        override fun child(index: Int): UiNode? = info.getChild(index)?.let { wrap(it) }
        override fun parent(): UiNode? = info.parent?.let { wrap(it) }

        override fun click(): Boolean {
            // Tab labels often sit on a child of the tappable tab, so climb a few levels.
            var n: AccessibilityNodeInfo? = info
            repeat(6) {
                val cur = n ?: return false
                if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                n = cur.parent?.also { fetched += it }
            }
            return false
        }
    }
}
