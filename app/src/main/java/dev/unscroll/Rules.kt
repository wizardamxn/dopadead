package dev.unscroll

enum class Trigger {
    /** Checked whenever the screen changes. */
    SCREEN,

    /** Checked only against the thing you just tapped (and its children). */
    CLICK,
}

/**
 * One way of recognising a short-form screen. Every condition that is set must hold
 * on the same node.
 */
data class Rule(
    val name: String,
    val trigger: Trigger,
    val viewId: String? = null,
    val allowHidden: Boolean = false,
    val text: List<String> = emptyList(),
    val desc: List<String> = emptyList(),
    val className: String? = null,
    val selected: Boolean? = null,
    val insideViewId: String? = null,
) {
    init {
        require(viewId != null || text.isNotEmpty() || desc.isNotEmpty()) {
            "Rule '$name' needs a viewId, text or desc"
        }
    }

    fun qualifiedFor(pkg: String): Rule = copy(
        viewId = viewId?.let { Ids.qualify(pkg, it) },
        insideViewId = insideViewId?.let { Ids.qualify(pkg, it) },
    )
}

class AppRules(
    val key: String,
    val label: String,
    val blockedTitle: String,
    val packages: List<String>,
    rules: List<Rule>,
    /** Block the whole app (TikTok): no screen reading, straight to the home screen. */
    val wholeApp: Boolean = false,
    val defaultOn: Boolean = true,
    /**
     * The app's own Home tab, tried in order. Tapping it keeps you in the app on its normal feed;
     * pressing Back on a Reels tab would only background the app, which reopens on Reels again.
     */
    escapeTo: List<Rule> = emptyList(),
) {
    init {
        require(packages.isNotEmpty()) { "App '$key' has no packages" }
        require(wholeApp || rules.isNotEmpty()) { "App '$key' has no rules and is not wholeApp" }
    }

    private val byPackage: Map<String, List<Rule>> =
        packages.associateWith { pkg -> rules.map { it.qualifiedFor(pkg) } }

    private val escapeByPackage: Map<String, List<Rule>> =
        packages.associateWith { pkg -> escapeTo.map { it.qualifiedFor(pkg) } }

    fun rulesFor(pkg: String): List<Rule> = byPackage[pkg].orEmpty()

    fun escapeFor(pkg: String): List<Rule> = escapeByPackage[pkg].orEmpty()
}

object Matcher {
    fun nodeMatches(rule: Rule, n: UiNode): Boolean {
        if (rule.viewId != null && n.viewId != rule.viewId) return false
        if (rule.text.isNotEmpty() && !Labels.anyMatches(n.text, rule.text)) return false
        if (rule.desc.isNotEmpty() && !Labels.anyMatches(n.desc, rule.desc)) return false
        if (rule.className != null) {
            val cls = n.className?.toString() ?: return false
            if (cls != rule.className && !cls.endsWith("." + rule.className)) return false
        }
        if (rule.selected != null && n.isSelected != rule.selected) return false
        if (rule.insideViewId != null && Walk.ancestors(n).none { it.viewId == rule.insideViewId }) return false
        return true
    }

    /** The first on-screen element that satisfies [rule], or null. */
    fun findNode(rule: Rule, tree: UiTree): UiNode? {
        val root = tree.root ?: return null
        return when {
            rule.viewId != null ->
                tree.findById(rule.viewId).firstOrNull { (rule.allowHidden || it.isVisible) && nodeMatches(rule, it) }
            // Label rule scoped to a container: search only inside that container.
            rule.insideViewId != null ->
                tree.findById(rule.insideViewId).asSequence().filter { it.isVisible }
                    .firstNotNullOfOrNull { c -> Walk.find(c, limit = 1) { nodeMatches(rule, it) }.firstOrNull() }
            else -> Walk.find(root, limit = 1) { nodeMatches(rule, it) }.firstOrNull()
        }
    }

    /** The first SCREEN rule that matches what is on screen, or null. */
    fun matchScreen(app: AppRules, pkg: String, tree: UiTree): Rule? =
        app.rulesFor(pkg).firstOrNull { it.trigger == Trigger.SCREEN && findNode(it, tree) != null }

    /** The app's Home tab if it's on screen (a reel opened full-screen from a DM has none). */
    fun escapeTarget(app: AppRules, pkg: String, tree: UiTree): UiNode? =
        app.escapeFor(pkg).firstNotNullOfOrNull { findNode(it, tree) }

    /** The first CLICK rule that matches the tapped node or one of its children, or null. */
    fun matchClick(app: AppRules, pkg: String, source: UiNode): Rule? {
        for (rule in app.rulesFor(pkg)) {
            if (rule.trigger != Trigger.CLICK) continue
            val hit = Walk.find(source, maxDepth = 4, maxNodes = 60, limit = 1) { nodeMatches(rule, it) }
            if (hit.isNotEmpty()) return rule
        }
        return null
    }
}

