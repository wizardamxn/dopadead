package dev.unscroll

import java.io.Closeable

/**
 * A view on another app's screen, small enough to fake in tests.
 * On the phone it is backed by AccessibilityNodeInfo (see AndroidUiTree).
 */
interface UiNode {
    /** Fully qualified id, e.g. "com.google.android.youtube:id/reel_watch_player". */
    val viewId: String?
    val text: CharSequence?
    val desc: CharSequence?
    val className: CharSequence?
    val isSelected: Boolean
    val isVisible: Boolean
    val childCount: Int
    fun child(index: Int): UiNode?
    fun parent(): UiNode?

    /** Tap this element (or its nearest tappable parent). True if the tap was delivered. */
    fun click(): Boolean
}

/** One screen, alive for one accessibility event. Closing it releases every node it handed out. */
interface UiTree : Closeable {
    val root: UiNode?

    /** [fullId] must be "package:id/name". */
    fun findById(fullId: String): List<UiNode>
}

object Ids {
    /** "reel_watch_player" -> "com.google.android.youtube:id/reel_watch_player". */
    fun qualify(pkg: String, id: String): String = if (":id/" in id) id else "$pkg:id/$id"
}

object Walk {
    const val MAX_DEPTH = 30
    const val MAX_NODES = 400

    /** Upper bound on nodes fetched at all, including hidden ones we skip. */
    private const val MAX_FETCHED = 2000

    /**
     * Breadth-first search from [start]. Hidden branches are skipped and do not use up the
     * [maxNodes] budget, so a long off-screen feed can't starve the bottom tab bar.
     */
    fun find(
        start: UiNode,
        maxDepth: Int = MAX_DEPTH,
        maxNodes: Int = MAX_NODES,
        limit: Int = Int.MAX_VALUE,
        predicate: (UiNode) -> Boolean,
    ): List<UiNode> {
        val out = ArrayList<UiNode>()
        val queue = ArrayDeque<Pair<UiNode, Int>>()
        queue.addLast(start to 0)
        var visited = 0
        var fetched = 1
        while (queue.isNotEmpty() && visited < maxNodes && fetched < MAX_FETCHED) {
            val (node, depth) = queue.removeFirst()
            if (!node.isVisible) continue
            visited++
            if (predicate(node)) {
                out += node
                if (out.size >= limit) break
            }
            if (depth >= maxDepth) continue
            for (i in 0 until node.childCount) {
                val child = node.child(i) ?: continue
                fetched++
                queue.addLast(child to depth + 1)
            }
        }
        return out
    }

    fun ancestors(node: UiNode, max: Int = MAX_DEPTH): Sequence<UiNode> =
        generateSequence(node.parent()) { it.parent() }.take(max)
}

object Labels {
    /**
     * True when [value] is [wanted], or starts with it followed by punctuation:
     * "Shorts" and "Shorts, tab 2 of 5" match "Shorts"; "How to make YouTube Shorts",
     * "Shorts video" and "Shortsy" do not. Case is ignored.
     */
    fun matches(value: CharSequence?, wanted: String): Boolean {
        if (value == null) return false
        val s = value.toString().trim()
        val w = wanted.trim()
        if (w.isEmpty() || s.length < w.length) return false
        if (!s.regionMatches(0, w, 0, w.length, ignoreCase = true)) return false
        if (s.length == w.length) return true
        val next = s[w.length]
        return !next.isLetterOrDigit() && !next.isWhitespace()
    }

    fun anyMatches(value: CharSequence?, wanted: List<String>): Boolean = wanted.any { matches(value, it) }
}
