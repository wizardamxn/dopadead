package dev.unscroll

import org.json.JSONArray
import org.json.JSONObject

/** Reads assets/rules.json. Throws IllegalArgumentException / JSONException on a broken file. */
object RulesParser {

    fun parse(json: String): List<AppRules> {
        val root = JSONObject(json)
        val apps = root.getJSONArray("apps")
        val out = (0 until apps.length()).map { parseApp(apps.getJSONObject(it)) }
        val dupes = out.groupBy { it.key }.filterValues { it.size > 1 }.keys
        require(dupes.isEmpty()) { "Duplicate app keys in rules.json: $dupes" }
        return out
    }

    private fun parseApp(o: JSONObject): AppRules {
        val key = o.getString("key")
        val rules = o.optJSONArray("rules") ?: JSONArray()
        val escape = o.optJSONArray("escapeTo") ?: JSONArray()
        return AppRules(
            escapeTo = (0 until escape.length()).map { parseRule(key, escape.getJSONObject(it)) },
            key = key,
            label = o.getString("label"),
            blockedTitle = str(o, "blockedTitle") ?: "Blocked",
            packages = strings(o, "packages"),
            rules = (0 until rules.length()).map { parseRule(key, rules.getJSONObject(it)) },
            wholeApp = o.optBoolean("wholeApp", false),
            defaultOn = o.optBoolean("defaultOn", true),
        )
    }

    private fun parseRule(appKey: String, o: JSONObject): Rule {
        val name = o.getString("name")
        val trigger = when (val t = str(o, "trigger") ?: "screen") {
            "screen" -> Trigger.SCREEN
            "click" -> Trigger.CLICK
            else -> throw IllegalArgumentException("Rule '$appKey/$name': unknown trigger '$t'")
        }
        return Rule(
            name = name,
            trigger = trigger,
            viewId = str(o, "viewId"),
            allowHidden = o.optBoolean("allowHidden", false),
            text = strings(o, "text"),
            desc = strings(o, "desc"),
            className = str(o, "className"),
            selected = if (o.has("selected") && !o.isNull("selected")) o.getBoolean("selected") else null,
            insideViewId = str(o, "insideViewId"),
        )
    }

    private fun str(o: JSONObject, key: String): String? =
        if (o.has(key) && !o.isNull(key)) o.getString(key) else null

    /** Accepts either "value" or ["value", "other"]. */
    private fun strings(o: JSONObject, key: String): List<String> {
        if (!o.has(key) || o.isNull(key)) return emptyList()
        val arr = o.optJSONArray(key) ?: return listOf(o.getString(key))
        return (0 until arr.length()).map { arr.getString(it) }
    }
}
