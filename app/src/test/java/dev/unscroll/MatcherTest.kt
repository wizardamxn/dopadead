package dev.unscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelsTest {
    @Test fun exactAndWithExtras() {
        assertTrue(Labels.matches("Shorts", "Shorts"))
        assertTrue(Labels.matches("shorts", "Shorts"))
        assertTrue(Labels.matches("Shorts, tab 2 of 5", "Shorts"))
        assertTrue(Labels.matches("  Reels, New ", "Reels"))
    }

    @Test fun notInTheMiddleOrAsPartOfAWord() {
        assertFalse(Labels.matches("How to make YouTube Shorts", "Shorts"))
        assertFalse(Labels.matches("Shorts video compilation", "Shorts"))
        assertFalse(Labels.matches("Shortsy", "Shorts"))
        assertFalse(Labels.matches(null, "Shorts"))
        assertFalse(Labels.matches("", "Shorts"))
    }
}

class IdsTest {
    @Test fun bareIdsAreQualified() {
        assertEquals(yt("reel_watch_player"), Ids.qualify(YT, "reel_watch_player"))
        assertEquals("com.android.chrome:id/url_bar", Ids.qualify(YT, "com.android.chrome:id/url_bar"))
    }

    @Test fun defaultRulesUseFullIds() {
        for (rule in TestRules.app("youtube").rulesFor(YT)) {
            rule.viewId?.let { assertTrue(it, it.startsWith("$YT:id/")) }
            rule.insideViewId?.let { assertTrue(it, it.startsWith("$YT:id/")) }
        }
    }
}

class MatcherTest {
    private val app = TestRules.app("youtube")

    private fun pivotBar(shortsSelected: Boolean = false, tabDesc: String = "Shorts") = FakeNode(
        viewId = yt("pivot_bar"),
        children = listOf(
            FakeNode(className = "android.widget.Button", desc = "Home", isSelected = !shortsSelected),
            FakeNode(className = "android.widget.Button", desc = tabDesc, isSelected = shortsSelected),
            FakeNode(className = "android.widget.Button", desc = "Subscriptions"),
        ),
    )

    private fun screen(vararg content: FakeNode) = FakeUiTree(FakeNode(className = "FrameLayout", children = content.toList()))

    @Test fun shortsPlayerIsBlocked() {
        val tree = screen(FakeNode(viewId = yt("reel_watch_player")), pivotBar())
        assertEquals("shorts-player", Matcher.matchScreen(app, YT, tree)?.name)
    }

    @Test fun hiddenShortsPlayerIsNotBlocked() {
        val tree = screen(FakeNode(viewId = yt("reel_watch_player"), isVisible = false), pivotBar())
        assertNull(Matcher.matchScreen(app, YT, tree))
    }

    @Test fun sittingOnShortsTabIsBlocked() {
        val tree = screen(FakeNode(viewId = yt("results")), pivotBar(shortsSelected = true, tabDesc = "Shorts, tab 2 of 5"))
        assertEquals("shorts-tab-selected", Matcher.matchScreen(app, YT, tree)?.name)
    }

    @Test fun normalVideoWithShortsInTitleIsNotBlocked() {
        val tree = screen(
            FakeNode(viewId = yt("watch_player")),
            FakeNode(viewId = yt("title"), text = "Shorts"),
            FakeNode(text = "How to make YouTube Shorts"),
            FakeNode(className = "TextView", text = "Shorts, the full story"),
            pivotBar(),
        )
        assertNull(Matcher.matchScreen(app, YT, tree))
    }

    @Test fun tapOnShortsTabIsBlocked_labelOnChild() {
        // The tap lands on the outer tab container; the label sits on a child.
        val tab = FakeNode(
            className = "FrameLayout",
            children = listOf(FakeNode(className = "ImageView"), FakeNode(className = "TextView", text = "Shorts")),
        )
        FakeNode(viewId = yt("pivot_bar"), children = listOf(FakeNode(desc = "Home"), tab))
        assertNotNull(Matcher.matchClick(app, YT, tab))
    }

    @Test fun tapOnCommentSayingShortsIsNotBlocked() {
        val comment = FakeNode(className = "TextView", text = "Shorts")
        FakeNode(viewId = yt("comments"), children = listOf(comment))
        assertNull(Matcher.matchClick(app, YT, comment))
    }
}

class WalkTest {
    @Test fun bottomTabReachableAfterLongFeed() {
        // 1000 feed items, only 8 on screen: hidden ones must not eat the 400-node budget.
        val feed = FakeNode(
            viewId = yt("results"),
            children = List(1000) { i -> FakeNode(text = "item $i", isVisible = i < 8) },
        )
        val tab = FakeNode(desc = "Shorts")
        val root = FakeNode(children = listOf(feed, FakeNode(children = listOf(tab))))
        val found = Walk.find(root) { it.desc == "Shorts" }
        assertEquals(listOf<UiNode>(tab), found)
    }

    @Test fun stopsAtNodeCap() {
        val root = FakeNode(children = List(1000) { FakeNode() })
        var visited = 0
        Walk.find(root, maxNodes = 50) { visited++; false }
        assertEquals(50, visited)
    }

    @Test fun stopsAtDepthCap() {
        var deep = FakeNode(desc = "bottom")
        repeat(40) { deep = FakeNode(children = listOf(deep)) }
        assertTrue(Walk.find(deep) { it.desc == "bottom" }.isEmpty())
    }
}

class BlockPolicyTest {
    private val pkg = YT

    @Test fun contentEventsAreThrottled() {
        val p = BlockPolicy()
        assertTrue(p.allowThrottled(pkg, 1000))
        assertFalse(p.allowThrottled(pkg, 1100))
        assertTrue(p.allowThrottled(pkg, 1150))
    }

    @Test fun quietAfterScreenBlock() {
        val p = BlockPolicy()
        p.onScreenBlock(pkg, 1000)
        assertFalse(p.allowImmediate(pkg, 1500))
        assertFalse(p.allowThrottled(pkg, 1799))
        assertTrue(p.allowImmediate(pkg, 1800))
    }

    @Test fun clickQuietCoversTheDelayedBack() {
        // The Shorts player finishing its opening animation must not cause a second block.
        val p = BlockPolicy()
        p.onClickBlock(pkg, 1000)
        assertFalse(p.allowImmediate(pkg, 1150)) // before the delayed Back
        assertFalse(p.allowImmediate(pkg, 1900)) // while YouTube animates out
        assertTrue(p.allowImmediate(pkg, 2000))
    }

    @Test fun appsAreIndependent() {
        val p = BlockPolicy()
        p.onScreenBlock(pkg, 1000)
        assertTrue(p.allowImmediate("com.instagram.android", 1100))
    }
}
