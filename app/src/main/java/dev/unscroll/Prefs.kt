package dev.unscroll

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

object Prefs {
    private const val FILE = "unscroll"
    const val KEY_INSPECTOR = "inspector"
    const val APP_PREFIX = "app."
    private const val KEY_STATS_DATE = "stats.date"
    private const val KEY_STATS_COUNT = "stats.count"

    fun get(ctx: Context): SharedPreferences = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun appKey(app: AppRules) = APP_PREFIX + app.key

    fun isAppOn(p: SharedPreferences, app: AppRules): Boolean = p.getBoolean(appKey(app), app.defaultOn)

    fun setAppOn(p: SharedPreferences, app: AppRules, on: Boolean) {
        p.edit().putBoolean(appKey(app), on).apply()
    }

    fun recordBlock(p: SharedPreferences) {
        val today = LocalDate.now().toString()
        val next = Stats.next(p.getString(KEY_STATS_DATE, null), p.getInt(KEY_STATS_COUNT, 0), today)
        p.edit().putString(KEY_STATS_DATE, today).putInt(KEY_STATS_COUNT, next).apply()
    }

    fun blockedToday(p: SharedPreferences): Int =
        Stats.countFor(p.getString(KEY_STATS_DATE, null), p.getInt(KEY_STATS_COUNT, 0), LocalDate.now().toString())
}

/** Daily block counter that starts again from zero when the date changes. */
object Stats {
    fun next(savedDate: String?, savedCount: Int, today: String): Int =
        if (savedDate == today) savedCount + 1 else 1

    fun countFor(savedDate: String?, savedCount: Int, today: String): Int =
        if (savedDate == today) savedCount else 0
}
