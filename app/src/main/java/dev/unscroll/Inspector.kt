package dev.unscroll

import android.util.Log

/**
 * Prints the hidden names of what is on screen, so rules can be fixed after an app update.
 * Read it with: adb logcat -s Unscroll
 */
object Inspector {
    const val TAG = "Unscroll"
    private const val MAX_LINES = 600

    fun dump(pkg: String, tree: UiTree, reason: String) {
        val root = tree.root ?: return
        Log.i(TAG, "=== $pkg ($reason) ===")
        var lines = 0
        fun visit(n: UiNode, depth: Int) {
            if (lines >= MAX_LINES || depth > Walk.MAX_DEPTH) return
            val line = describe(n)
            if (line != null) {
                Log.i(TAG, "  ".repeat(depth) + line)
                lines++
            }
            for (i in 0 until n.childCount) n.child(i)?.let { visit(it, depth + 1) }
        }
        visit(root, 0)
        if (lines >= MAX_LINES) Log.i(TAG, "  … stopped after $MAX_LINES lines")
    }

    fun logClick(pkg: String, node: UiNode) {
        Log.i(TAG, ">>> tap in $pkg: ${describe(node, always = true)}")
        Walk.ancestors(node, max = 8).forEach { a -> describe(a)?.let { Log.i(TAG, "    in $it") } }
    }

    /** One line per node; plain layout containers with nothing to say are skipped. */
    fun describe(n: UiNode, always: Boolean = false): String? {
        val id = n.viewId?.substringAfter(":id/")
        val text = n.text?.toString()?.take(60)
        val desc = n.desc?.toString()?.take(60)
        if (!always && id == null && text.isNullOrEmpty() && desc.isNullOrEmpty()) return null
        val cls = n.className?.toString()?.substringAfterLast('.')
        return buildString {
            append(cls ?: "?")
            if (id != null) append(" id=").append(id)
            if (!text.isNullOrEmpty()) append(" text=\"").append(text).append('"')
            if (!desc.isNullOrEmpty()) append(" desc=\"").append(desc).append('"')
            if (n.isSelected) append(" [selected]")
            if (!n.isVisible) append(" [hidden]")
        }
    }
}
