package dev.unscroll

import android.content.Context
import android.util.Log

/** Loads assets/rules.json once per process. A broken file is logged and means "no rules". */
object RuleStore {
    @Volatile
    private var cached: List<AppRules>? = null

    @Volatile
    var loadError: String? = null
        private set

    fun get(ctx: Context): List<AppRules> = cached ?: synchronized(this) {
        cached ?: load(ctx).also { cached = it }
    }

    private fun load(ctx: Context): List<AppRules> = try {
        ctx.assets.open("rules.json").bufferedReader().use { RulesParser.parse(it.readText()) }
    } catch (e: Exception) {
        loadError = e.message ?: e.javaClass.simpleName
        Log.e(Inspector.TAG, "rules.json could not be read", e)
        emptyList()
    }
}
