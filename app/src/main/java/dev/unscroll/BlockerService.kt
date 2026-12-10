package dev.unscroll

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class BlockerService : AccessibilityService() {

    companion object {
        /** True while the service is actually connected in this process (not just "enabled" in Settings). */
        @Volatile
        var isRunning = false
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private val policy = BlockPolicy()
    private var allApps: List<AppRules> = emptyList()

    /** Only apps whose switch is on. */
    private var appByPackage: Map<String, AppRules> = emptyMap()

    private lateinit var overlay: BlockOverlay
    private lateinit var prefs: SharedPreferences
    private var inspector = false
    private var lastInspectorDump = 0L

    // Held as a field: SharedPreferences keeps listeners only weakly. Reacts only to its own keys,
    // so writing the daily counter doesn't re-register the service.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        when {
            key == Prefs.KEY_INSPECTOR -> {
                inspector = p.getBoolean(Prefs.KEY_INSPECTOR, false)
                applyServiceInfo()
            }
            key != null && key.startsWith(Prefs.APP_PREFIX) -> {
                rebuildEnabledApps()
                applyServiceInfo()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = BlockOverlay(this)
        prefs = Prefs.get(this)
        allApps = RuleStore.get(this)
        inspector = prefs.getBoolean(Prefs.KEY_INSPECTOR, false)
        rebuildEnabledApps()
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        applyServiceInfo()
        isRunning = true
        Log.i(Inspector.TAG, "service connected; watching ${appByPackage.keys}")
    }

    private fun rebuildEnabledApps() {
        appByPackage = allApps
            .filter { Prefs.isAppOn(prefs, it) }
            .flatMap { app -> app.packages.map { it to app } }
            .toMap()
    }

    /** Tell Android which apps to send us events for. Edits the existing info so XML flags survive. */
    private fun applyServiceInfo() {
        val info = serviceInfo ?: return
        // An empty list would mean "every app" to Android, so with nothing enabled we keep
        // listening only to our own package (which we ignore).
        info.packageNames = when {
            inspector -> null
            appByPackage.isEmpty() -> arrayOf(packageName)
            else -> appByPackage.keys.toTypedArray()
        }
        serviceInfo = info
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (inspector) maybeInspect(event, pkg)

        val app = appByPackage[pkg] ?: return
        val now = SystemClock.uptimeMillis()
        if (app.wholeApp) {
            if (policy.allowImmediate(pkg, now)) blockWholeApp(app, pkg, now)
            return
        }
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED ->
                if (policy.allowImmediate(pkg, now)) onClick(event, app, pkg, now)

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                if (policy.allowImmediate(pkg, now)) checkScreen(app, pkg, now)

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED ->
                if (policy.allowThrottled(pkg, now)) checkScreen(app, pkg, now)
        }
    }

    private fun onClick(event: AccessibilityEvent, app: AppRules, pkg: String, now: Long) {
        val source = event.source
        if (source == null) {
            // Some views don't expose the tapped node; fall back to looking at the screen.
            checkScreen(app, pkg, now)
            return
        }
        val rule = AndroidUiTree(null).use { tree -> Matcher.matchClick(app, pkg, tree.wrap(source)) } ?: return

        // Cover the feed right away, press Back once the tab switch has settled.
        policy.onClickBlock(pkg, now)
        overlay.show(app.blockedTitle)
        handler.postDelayed({ escapeIfStillIn(app, pkg) }, policy.clickBackDelayMs)
        Prefs.recordBlock(prefs)
        Log.i(Inspector.TAG, "blocked tap in $pkg (rule ${rule.name})")
    }

    private fun checkScreen(app: AppRules, pkg: String, now: Long) {
        val root = rootInActiveWindow ?: return
        AndroidUiTree(root).use { tree ->
            if (root.packageName?.toString() != pkg) return
            val rule = Matcher.matchScreen(app, pkg, tree) ?: return
            val escape = policy.onScreenBlock(pkg, now)
            val how = when {
                tapHomeTab(app, pkg, tree) -> "home tab"
                escape == BlockPolicy.Escape.HOME -> "home".also { performGlobalAction(GLOBAL_ACTION_HOME) }
                else -> "back".also { performGlobalAction(GLOBAL_ACTION_BACK) }
            }
            overlay.show(app.blockedTitle)
            Prefs.recordBlock(prefs)
            Log.i(Inspector.TAG, "blocked screen in $pkg (rule ${rule.name}, $how)")
        }
    }

    /** TikTok: no screen reading. If it's in front, go Home. */
    private fun blockWholeApp(app: AppRules, pkg: String, now: Long) {
        val root = rootInActiveWindow ?: return
        val active = root.packageName?.toString()
        if (Build.VERSION.SDK_INT < 33) {
            @Suppress("DEPRECATION")
            root.recycle()
        }
        if (active != pkg) return
        policy.onWholeAppBlock(pkg, now)
        performGlobalAction(GLOBAL_ACTION_HOME)
        overlay.show(app.blockedTitle)
        Prefs.recordBlock(prefs)
        Log.i(Inspector.TAG, "blocked whole app $pkg")
    }

    /**
     * Back on a Reels *tab* only backgrounds the app, and reopening it lands on Reels again (a loop).
     * Tapping the app's own Home tab keeps you in the app on its normal feed.
     */
    private fun tapHomeTab(app: AppRules, pkg: String, tree: UiTree): Boolean =
        Matcher.escapeTarget(app, pkg, tree)?.click() == true

    /** The delayed escape after a tap: skipped if you already left that app. */
    private fun escapeIfStillIn(app: AppRules, pkg: String) {
        val root = rootInActiveWindow ?: return
        AndroidUiTree(root).use { tree ->
            if (root.packageName?.toString() != pkg) return
            if (!tapHomeTab(app, pkg, tree)) performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun maybeInspect(event: AccessibilityEvent, pkg: String) {
        val type = event.eventType
        val now = SystemClock.uptimeMillis()
        when (type) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val source = event.source
                if (source != null) AndroidUiTree(null).use { Inspector.logClick(pkg, it.wrap(source)) }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> Unit
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> if (now - lastInspectorDump < 1500) return
            else -> return
        }
        lastInspectorDump = now
        val root = rootInActiveWindow ?: return
        AndroidUiTree(root).use { tree -> Inspector.dump(pkg, tree, reason = eventName(type)) }
    }

    private fun eventName(type: Int) = when (type) {
        AccessibilityEvent.TYPE_VIEW_CLICKED -> "click"
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "window"
        else -> "content"
    }

    override fun onInterrupt() {
        if (::overlay.isInitialized) overlay.remove()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isRunning = false
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isRunning = false
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.remove()
        if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
    }
}
