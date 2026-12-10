package dev.unscroll

/** Plain-data screen for tests. Accepts only fully qualified ids, like the real phone. */
class FakeNode(
    override val viewId: String? = null,
    override val text: CharSequence? = null,
    override val desc: CharSequence? = null,
    override val className: CharSequence? = null,
    override val isSelected: Boolean = false,
    override val isVisible: Boolean = true,
    val children: List<FakeNode> = emptyList(),
) : UiNode {
    var parentNode: FakeNode? = null
        private set

    init {
        require(viewId == null || ":id/" in viewId) { "bare id '$viewId' in a fake tree" }
        children.forEach { it.parentNode = this }
    }

    override val childCount: Int get() = children.size
    override fun child(index: Int): UiNode? = children.getOrNull(index)
    override fun parent(): UiNode? = parentNode

    var clicked = false
        private set

    override fun click(): Boolean {
        clicked = true
        return true
    }
}

class FakeUiTree(override val root: FakeNode?) : UiTree {
    override fun findById(fullId: String): List<UiNode> {
        require(":id/" in fullId) { "findById needs a full id, got '$fullId'" }
        val out = ArrayList<UiNode>()
        fun visit(n: FakeNode) {
            if (n.viewId == fullId) out += n
            n.children.forEach(::visit)
        }
        root?.let(::visit)
        return out
    }

    override fun close() = Unit
}

const val YT = "com.google.android.youtube"
fun yt(id: String) = "$YT:id/$id"

/** The real assets/rules.json, so the tests check the file that ships in the app. */
object TestRules {
    val all: List<AppRules> by lazy {
        RulesParser.parse(java.io.File("src/main/assets/rules.json").readText())
    }

    fun app(key: String): AppRules = all.first { it.key == key }
}
