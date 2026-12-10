package dev.unscroll

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.unscroll.ui.ChipGroupView
import dev.unscroll.ui.Theme
import dev.unscroll.ui.ToggleView

class MainActivity : Activity() {

    private lateinit var statusDot: View
    private lateinit var statusTitle: TextView
    private lateinit var statusBody: TextView
    private lateinit var settingsButton: TextView
    private lateinit var appInfoButton: TextView
    private lateinit var statsLine: TextView
    private lateinit var setupCard: LinearLayout
    private lateinit var inspectorToggle: ToggleView
    private val appToggles = ArrayList<Pair<AppRules, ToggleView>>()

    private lateinit var lockCard: LinearLayout
    private var lockSignature: String? = null
    private var countdownView: TextView? = null
    private val handler = Handler(Looper.getMainLooper())

    // Once a second: update the countdown, and redraw when the Lockdown state or setup changes.
    private val ticker = object : Runnable {
        override fun run() {
            val d = Lockdown.current(this@MainActivity)
            if (signature(d) != lockSignature) refresh() else countdownView?.text = formatLeft(d.remainingMs)
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int) = Theme.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        goEdgeToEdge()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        column.addView(Theme.text(this, "Unscroll", 34f, medium = true))
        column.addView(
            Theme.text(this, "Shorts, Reels and TikTok, blocked.", 15f, Theme.MUTED).apply {
                setPadding(0, dp(4), 0, dp(24))
            },
        )
        column.addView(statusCard(), cardParams())
        setupCard = emptyCard()
        column.addView(setupCard, cardParams())
        column.addView(appsCard(), cardParams())
        lockCard = emptyCard()
        column.addView(lockCard, cardParams())
        column.addView(inspectorCard(), cardParams())

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Theme.BG)
            isFillViewport = true
            clipToPadding = false
            addView(column)
        }
        applyInsets(scroll)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        handler.postDelayed(ticker, 1000)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        Lockdown.checkpoint(this)
        super.onPause()
    }

    private fun refresh() {
        val on = BlockerService.isRunning
        statusDot.background = Theme.rounded(if (on) Theme.ON else Theme.ACCENT, dp(6).toFloat())
        statusTitle.text = if (on) "Blocker is ON" else "Blocker is OFF"
        val prefs = Prefs.get(this)
        val blocked = Prefs.blockedToday(prefs)
        statsLine.text = when (blocked) {
            0 -> "Nothing blocked yet today."
            1 -> "1 block today."
            else -> "$blocked blocks today."
        }
        statusBody.text = if (on) {
            "Try it: open YouTube Shorts or Instagram Reels. You should land back where you were."
        } else {
            "Turn on \"Unscroll blocker\" in Accessibility settings.\n\n" +
                "Android 13+ and installed from a file? If the switch is greyed out, open " +
                "App info → ⋮ → Allow restricted settings, then try again."
        }
        settingsButton.text = if (on) "Accessibility settings" else "Turn on in Accessibility settings"
        appInfoButton.visibility = if (!on && Build.VERSION.SDK_INT >= 33) View.VISIBLE else View.GONE
        renderSetupCard()
        inspectorToggle.setChecked(prefs.getBoolean(Prefs.KEY_INSPECTOR, false), animate = false)

        val lock = Lockdown.current(this)
        for ((app, toggle) in appToggles) {
            val appOn = Prefs.isAppOn(prefs, app)
            toggle.setChecked(appOn, animate = false)
            toggle.isEnabled = !appOn || LockMachine.canSwitchAppOff(lock)
        }
        renderLockCard(lock)
    }

    private fun signature(d: LockData) = "${d.state}|${d.cooldownMs}|${BlockerService.isRunning}"

    private fun renderLockCard(d: LockData) {
        lockSignature = signature(d)
        countdownView = null
        lockCard.removeAllViews()
        val running = BlockerService.isRunning
        fun chips(onlyLonger: Boolean) {
            lockCard.addView(Theme.text(this, if (onlyLonger) "Unlock delay (can only get longer)" else "Unlock delay", 14f).apply { setPadding(0, dp(14), 0, dp(8)) })
            val group = ChipGroupView(this, listOf("1 h", "6 h", "24 h", "72 h")) { i ->
                Lockdown.update(this) { cur, _, _ -> LockMachine.setCooldown(cur, LockMachine.CHOICES[i]) }
                refresh()
            }
            group.render(LockMachine.CHOICES.indexOf(d.cooldownMs)) { i -> !onlyLonger || LockMachine.CHOICES[i] >= d.cooldownMs }
            lockCard.addView(group)
        }

        lockCard.addView(Theme.text(this, "Lockdown", 18f, medium = true))
        when (d.state) {
            LockState.OFF -> {
                lockCard.body("Stops weak moments: while it's on, blocked apps can't be switched off here. To turn it off you request an unlock and wait the delay you pick.")
                lockCard.statusLine(running, "Blocker is running", "Blocker is off (turn it on above)")
                chips(onlyLonger = false)
                lockCard.button("Turn on Lockdown", usable = running) {
                    Lockdown.update(this) { cur, _, _ -> LockMachine.arm(cur, BlockerService.isRunning) }
                }
            }
            LockState.LOCKED -> {
                lockCard.body("Lockdown is ON. Blocked apps can't be switched off until you request an unlock and wait it out.")
                chips(onlyLonger = true)
                lockCard.button("Request unlock") {
                    Lockdown.update(this) { cur, now, boot -> LockMachine.requestUnlock(cur, now, boot) }
                }
            }
            LockState.COOLING_DOWN -> {
                val countdown = Theme.text(this, formatLeft(d.remainingMs), 34f, medium = true).apply {
                    typeface = Typeface.MONOSPACE
                    setPadding(0, dp(10), 0, 0)
                }
                countdownView = countdown
                lockCard.addView(countdown)
                lockCard.body("Lockdown stays on until this reaches zero. Time while the phone is switched off doesn't count.")
                lockCard.button("Cancel unlock", secondary = true) {
                    Lockdown.update(this) { cur, _, _ -> LockMachine.cancelUnlock(cur) }
                }
            }
            LockState.UNLOCK_READY -> {
                lockCard.body("Unlocked. You can switch blocked apps off again.")
                lockCard.button("Turn Lockdown back on", usable = running) {
                    Lockdown.update(this) { cur, _, _ -> LockMachine.arm(cur, BlockerService.isRunning) }
                }
                lockCard.button("Done", secondary = true) { Lockdown.update(this) { cur, _, _ -> LockMachine.finish(cur) } }
            }
        }
    }

    private fun formatLeft(ms: Long): String {
        val s = (ms + 999) / 1000
        return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    }

    private fun appsCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.card(this@MainActivity)
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        card.addView(Theme.text(this, "What to block", 18f, medium = true).apply { setPadding(0, 0, 0, dp(4)) })

        val apps = RuleStore.get(this)
        if (apps.isEmpty()) {
            card.addView(
                Theme.text(this, "The rules file couldn't be read: ${RuleStore.loadError}", 14f, Theme.ACCENT)
                    .apply { setPadding(0, dp(8), 0, dp(12)) },
            )
            return card
        }
        val prefs = Prefs.get(this)
        apps.forEachIndexed { i, app ->
            if (i > 0) card.addView(View(this).apply { setBackgroundColor(Theme.LINE) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
            val toggle = ToggleView(this).apply {
                contentDescription = app.label
                setChecked(Prefs.isAppOn(prefs, app), animate = false)
                onChange = onChange@{ on ->
                    // Under Lockdown a blocked app can't be switched off.
                    if (!on && !LockMachine.canSwitchAppOff(Lockdown.current(this@MainActivity))) {
                        setChecked(true, animate = false)
                        return@onChange
                    }
                    Prefs.setAppOn(prefs, app, on)
                    refresh()
                }
            }
            appToggles += app to toggle
            val label = Theme.text(this, app.label, 16f)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(toggle)
                // Tapping the label row flips the switch too.
                setOnClickListener { if (toggle.isEnabled) toggle.performClick() }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            card.addView(row)
        }
        return card
    }

    private fun statusCard(): View {
        statusDot = View(this)
        statusTitle = Theme.text(this, "", 20f, medium = true)
        statusBody = Theme.text(this, "", 15f, Theme.MUTED).apply { setPadding(0, dp(8), 0, dp(18)) }
        statsLine = Theme.text(this, "", 14f, Theme.TEXT).apply { setPadding(0, dp(6), 0, 0) }
        settingsButton = Theme.button(this, "") { openAccessibilitySettings() }
        appInfoButton = Theme.button(this, "Open App info (greyed-out switch fix)", secondary = true) { openAppInfo() }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(statusDot, LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(12) })
            addView(statusTitle)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.card(this@MainActivity)
            setPadding(dp(20), dp(20), dp(20), dp(20))
            addView(header)
            addView(statsLine)
            addView(statusBody)
            addView(settingsButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(appInfoButton, fullWidth())
        }
    }

    /** Android and some phone makers kill background apps to save battery; blocking then silently stops. */
    private fun renderSetupCard() {
        setupCard.removeAllViews()
        setupCard.addView(Theme.text(this, "Keep it running", 18f, medium = true))
        setupCard.body("Phones stop background apps to save battery. If Unscroll gets stopped, blocking quietly ends until you open it again.")

        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        setupCard.statusLine(battery, "Battery saver leaves Unscroll alone", "Battery saver may stop Unscroll")
        if (!battery) setupCard.button("Let it run in the background") { askIgnoreBattery() }

        val brand = Oem.brandFor(Build.MANUFACTURER) ?: return
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        setupCard.addView(Theme.text(this, "$maker has its own app killer", 15f).apply { setPadding(0, dp(16), 0, 0) })
        setupCard.body(brand.steps + " This one can't be checked automatically, so do it once.")
        setupCard.button("Open $maker settings", secondary = true) { openOemSettings(brand) }
    }

    private fun emptyCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Theme.card(this@MainActivity)
        setPadding(dp(20), dp(20), dp(20), dp(20))
    }

    private fun fullWidth() =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }

    private fun LinearLayout.body(s: String) =
        addView(Theme.text(context, s, 14f, Theme.MUTED).apply { setPadding(0, dp(6), 0, 0) })

    private fun LinearLayout.button(label: String, secondary: Boolean = false, usable: Boolean = true, onClick: () -> Unit) =
        addView(Theme.button(context, label, secondary) { onClick(); refresh() }.also { Theme.setUsable(it, usable) }, fullWidth())

    private fun LinearLayout.statusLine(ok: Boolean, yes: String, no: String) =
        addView(Theme.text(context, if (ok) "✓  $yes" else "✗  $no", 15f, if (ok) Theme.ON else Theme.ACCENT).apply { setPadding(0, dp(8), 0, 0) })

    private fun inspectorCard(): View {
        val label = Theme.text(this, "Inspector", 18f, medium = true)
        val body = Theme.text(
            this,
            "Logs the hidden names of what's on screen. Use it when something stops getting blocked.",
            14f,
            Theme.MUTED,
        ).apply { setPadding(0, dp(4), 0, 0) }

        inspectorToggle = ToggleView(this).apply {
            contentDescription = "Inspector"
            onChange = { on -> Prefs.get(this@MainActivity).edit().putBoolean(Prefs.KEY_INSPECTOR, on).apply() }
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label)
            addView(body)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(16) })
            addView(inspectorToggle)
        }
        val hint = Theme.text(this, "adb logcat -s Unscroll", 13f, Theme.TEXT).apply {
            typeface = Typeface.MONOSPACE
            background = Theme.rounded(Theme.BG, dp(8).toFloat(), Theme.LINE, dp(1))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextIsSelectable(true)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.card(this@MainActivity)
            setPadding(dp(20), dp(20), dp(20), dp(20))
            addView(row)
            addView(
                hint,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(14)
                },
            )
        }
    }

    private fun cardParams() =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(16)
        }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openAppInfo() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun askIgnoreBattery() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    /** Maker screens move between OS versions and some aren't exported, so try each, then App info. */
    private fun openOemSettings(brand: Oem.Brand) {
        for (screen in brand.screens) {
            val (pkg, cls) = screen.split('/')
            try {
                startActivity(Intent().setClassName(pkg, cls))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        openAppInfo()
    }

    /** Draw behind the system bars on every Android version, then pad by the real insets. */
    private fun goEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun applyInsets(view: View) {
        view.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom,
                )
            }
            insets
        }
    }
}
