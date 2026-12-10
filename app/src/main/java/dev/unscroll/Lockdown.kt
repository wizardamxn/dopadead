package dev.unscroll

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings

/**
 * Saves LockData in SharedPreferences. Only the activity uses it, on the main thread,
 * so there is no locking.
 */
object Lockdown {
    private const val KEY_STATE = "lock.state"
    private const val KEY_COOLDOWN = "lock.cooldown"
    private const val KEY_REMAINING = "lock.remaining"
    private const val KEY_ELAPSED = "lock.elapsed"
    private const val KEY_BOOT = "lock.boot"

    private fun bootCount(ctx: Context): Int? = try {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT)
    } catch (_: Settings.SettingNotFoundException) {
        null // some ROMs don't have it; LockMachine falls back to "time went backwards"
    }

    private fun stored(p: SharedPreferences): LockData = LockData(
        state = runCatching { LockState.valueOf(p.getString(KEY_STATE, null) ?: "OFF") }.getOrDefault(LockState.OFF),
        cooldownMs = p.getLong(KEY_COOLDOWN, LockMachine.CHOICES.first()),
        remainingMs = p.getLong(KEY_REMAINING, 0),
        lastElapsed = p.getLong(KEY_ELAPSED, 0),
        lastBoot = if (p.contains(KEY_BOOT)) p.getInt(KEY_BOOT, 0) else null,
    )

    private fun save(p: SharedPreferences, d: LockData) {
        val e = p.edit()
            .putString(KEY_STATE, d.state.name)
            .putLong(KEY_COOLDOWN, d.cooldownMs)
            .putLong(KEY_REMAINING, d.remainingMs)
            .putLong(KEY_ELAPSED, d.lastElapsed)
        if (d.lastBoot != null) e.putInt(KEY_BOOT, d.lastBoot) else e.remove(KEY_BOOT)
        e.apply()
    }

    /** Current state with the countdown caught up. Writes only after a reboot or when the countdown ends. */
    fun current(ctx: Context): LockData {
        val p = Prefs.get(ctx)
        val (d, mustSave) = LockMachine.advance(stored(p), SystemClock.elapsedRealtime(), bootCount(ctx))
        if (mustSave) save(p, d)
        return d
    }

    /**
     * Save the caught-up countdown (called when the app goes to the background), so a reboot loses
     * at most the time since then. That time simply doesn't count: the lock only gets longer.
     */
    fun checkpoint(ctx: Context) {
        val p = Prefs.get(ctx)
        val d = stored(p)
        if (d.state != LockState.COOLING_DOWN) return
        save(p, LockMachine.advance(d, SystemClock.elapsedRealtime(), bootCount(ctx)).first)
    }

    /** Apply a user action. Returns false when LockMachine refuses it. */
    fun update(ctx: Context, change: (d: LockData, now: Long, boot: Int?) -> LockData?): Boolean {
        val now = SystemClock.elapsedRealtime()
        val boot = bootCount(ctx)
        val next = change(current(ctx), now, boot) ?: return false
        save(Prefs.get(ctx), next)
        return true
    }
}
