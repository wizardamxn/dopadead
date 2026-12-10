package dev.unscroll

/**
 * Timing rules, kept free of Android so they can be unit-tested.
 * All times are milliseconds from a monotonic clock (SystemClock.uptimeMillis on the phone).
 */
class BlockPolicy(
    private val throttleMs: Long = 150,
    private val settleMs: Long = 800,
    val clickBackDelayMs: Long = 200,
    /** A second screen block this soon after the last one means Back isn't working: go Home. */
    private val escalateWindowMs: Long = 4000,
    private val wholeAppQuietMs: Long = 600,
) {
    enum class Escape { BACK, HOME }

    private val lastCheck = HashMap<String, Long>()
    private val quietUntil = HashMap<String, Long>()
    private val lastStrike = HashMap<String, Long>()

    /** True while [pkg] is animating out after a block; nothing is checked then. */
    fun isQuiet(pkg: String, now: Long): Boolean {
        val until = quietUntil[pkg] ?: return false
        return now < until
    }

    /** For content-changed and scroll events: at most one check per [throttleMs] per app. */
    fun allowThrottled(pkg: String, now: Long): Boolean {
        if (isQuiet(pkg, now)) return false
        val last = lastCheck[pkg]
        if (last != null && now - last < throttleMs) return false
        lastCheck[pkg] = now
        return true
    }

    /** For window changes and clicks: checked straight away unless quiet. */
    fun allowImmediate(pkg: String, now: Long): Boolean {
        if (isQuiet(pkg, now)) return false
        lastCheck[pkg] = now
        return true
    }

    /**
     * A screen rule matched. Returns BACK normally, or HOME when the same app was blocked
     * again within [escalateWindowMs] (you keep going back in, or Back didn't get you out).
     * Either way the app then gets [settleMs] to animate out.
     */
    fun onScreenBlock(pkg: String, now: Long): Escape {
        val prev = lastStrike[pkg]
        lastStrike[pkg] = now
        quietUntil[pkg] = now + settleMs
        return if (prev != null && now - prev <= escalateWindowMs) Escape.HOME else Escape.BACK
    }

    /**
     * A click rule matched: Back is pressed after [clickBackDelayMs]; the quiet period starts now.
     * Not a strike: the player never actually opened.
     */
    fun onClickBlock(pkg: String, now: Long) {
        quietUntil[pkg] = now + clickBackDelayMs + settleMs
    }

    /** A whole-app block (TikTok): straight Home, short pause so one launch doesn't trigger twice. */
    fun onWholeAppBlock(pkg: String, now: Long) {
        quietUntil[pkg] = now + wholeAppQuietMs
    }
}
