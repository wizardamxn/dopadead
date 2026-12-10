package dev.unscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesFileTest {
    @Test fun shippedFileHasAllApps() {
        assertEquals(listOf("youtube", "instagram", "tiktok", "facebook", "snapchat"), TestRules.all.map { it.key })
    }

    @Test fun everyIdIsQualifiedForItsPackage() {
        for (app in TestRules.all) for (pkg in app.packages) for (rule in app.rulesFor(pkg)) {
            rule.viewId?.let { assertTrue("${app.key}/${rule.name}: $it", it.startsWith("$pkg:id/")) }
            rule.insideViewId?.let { assertTrue("${app.key}/${rule.name}: $it", it.startsWith("$pkg:id/")) }
        }
    }

    @Test fun tiktokIsWholeApp() {
        val t = TestRules.app("tiktok")
        assertTrue(t.wholeApp)
        assertTrue("com.zhiliaoapp.musically" in t.packages)
        assertTrue("com.ss.android.ugc.trill" in t.packages)
    }

    @Test fun singleStringOrListBothParse() {
        val apps = RulesParser.parse(
            """{"apps":[{"key":"a","label":"A","packages":"x.y","rules":[
                 {"name":"r1","viewId":"v"},
                 {"name":"r2","trigger":"click","desc":["One","Two"],"selected":true}]}]}""",
        )
        val rules = apps.single().rulesFor("x.y")
        assertEquals("x.y:id/v", rules[0].viewId)
        assertEquals(Trigger.SCREEN, rules[0].trigger)
        assertEquals(listOf("One", "Two"), rules[1].desc)
        assertEquals(true, rules[1].selected)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownTriggerIsRejected() {
        RulesParser.parse("""{"apps":[{"key":"a","label":"A","packages":["x"],"rules":[{"name":"r","trigger":"swipe","viewId":"v"}]}]}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun appWithoutRulesMustBeWholeApp() {
        RulesParser.parse("""{"apps":[{"key":"a","label":"A","packages":["x"]}]}""")
    }
}

class InstagramTest {
    private val ig = "com.instagram.android"
    private val app = TestRules.app("instagram")
    private fun id(name: String) = "$ig:id/$name"

    private fun tabBar(reelsSelected: Boolean) = FakeNode(
        viewId = id("tab_bar"),
        children = listOf(
            FakeNode(viewId = id("feed_tab"), desc = "Home", isSelected = !reelsSelected),
            FakeNode(viewId = id("clips_tab"), desc = "Reels", isSelected = reelsSelected),
            FakeNode(viewId = id("profile_tab"), desc = "Profile"),
        ),
    )

    @Test fun reelsViewerIsBlocked() {
        val tree = FakeUiTree(FakeNode(children = listOf(FakeNode(viewId = id("clips_viewer_view_pager")))))
        assertEquals("reels-viewer", Matcher.matchScreen(app, ig, tree)?.name)
    }

    @Test fun reelsTabSelectedIsBlocked() {
        val tree = FakeUiTree(FakeNode(children = listOf(FakeNode(viewId = id("list")), tabBar(reelsSelected = true))))
        assertEquals("reels-tab-selected", Matcher.matchScreen(app, ig, tree)?.name)
    }

    @Test fun homeFeedIsNotBlocked() {
        val tree = FakeUiTree(
            FakeNode(children = listOf(
                FakeNode(viewId = id("list"), children = listOf(FakeNode(text = "Reels"), FakeNode(text = "Watch more Reels"))),
                tabBar(reelsSelected = false),
            )),
        )
        assertNull(Matcher.matchScreen(app, ig, tree))
    }

    @Test fun tappingReelsTabIsBlocked() {
        val bar = tabBar(reelsSelected = false)
        assertNotNull(Matcher.matchClick(app, ig, bar.children[1]))
    }

    @Test fun tappingHomeTabIsNotBlocked() {
        val bar = tabBar(reelsSelected = false)
        assertNull(Matcher.matchClick(app, ig, bar.children[0]))
    }

    // The loop bug: Back on the Reels tab backgrounded Instagram, which reopened on Reels.
    @Test fun blockOnReelsTabEscapesToHomeTab() {
        val tree = FakeUiTree(FakeNode(children = listOf(FakeNode(viewId = id("list")), tabBar(reelsSelected = true))))
        val target = Matcher.escapeTarget(app, ig, tree) as FakeNode
        assertEquals(id("feed_tab"), target.viewId)
        assertTrue(target.click())
        assertTrue(target.clicked)
    }

    @Test fun reelFromDmHasNoTabBarSoBackIsUsed() {
        val tree = FakeUiTree(FakeNode(children = listOf(FakeNode(viewId = id("clips_viewer_view_pager")))))
        assertNull(Matcher.escapeTarget(app, ig, tree))
    }
}

class EscapeTest {
    @Test fun youtubeHomeTabFoundInsidePivotBar() {
        val tree = FakeUiTree(FakeNode(children = listOf(
            FakeNode(text = "Home"), // a video titled "Home" in the feed must not be picked
            FakeNode(viewId = yt("pivot_bar"), children = listOf(
                FakeNode(desc = "Home", isSelected = false),
                FakeNode(desc = "Shorts", isSelected = true),
            )),
        )))
        val target = Matcher.escapeTarget(TestRules.app("youtube"), YT, tree) as FakeNode
        assertEquals("Home", target.desc)
        assertNull(target.text)
    }

    @Test fun everyEscapeIdIsQualifiedForItsPackage() {
        for (app in TestRules.all) for (pkg in app.packages) for (r in app.escapeFor(pkg)) {
            listOfNotNull(r.viewId, r.insideViewId).forEach { assertTrue(it, it.startsWith("$pkg:id/")) }
        }
    }

    @Test fun everyTabbedAppHasAnEscape() {
        for (app in TestRules.all.filter { !it.wholeApp }) assertTrue(app.key, app.escapeFor(app.packages[0]).isNotEmpty())
    }
}

class FacebookSnapchatTest {
    @Test fun facebookReelsTabSelected() {
        val fb = "com.facebook.katana"
        val tree = FakeUiTree(FakeNode(children = listOf(
            FakeNode(desc = "Home, tab 1 of 6"),
            FakeNode(desc = "Reels, tab 2 of 6", isSelected = true),
        )))
        assertNotNull(Matcher.matchScreen(TestRules.app("facebook"), fb, tree))
    }

    @Test fun facebookFeedHeadingIsNotBlocked() {
        val fb = "com.facebook.katana"
        val tree = FakeUiTree(FakeNode(children = listOf(
            FakeNode(desc = "Home, tab 1 of 6", isSelected = true),
            FakeNode(desc = "Reels, tab 2 of 6"),
            FakeNode(text = "Reels and short videos"),
        )))
        assertNull(Matcher.matchScreen(TestRules.app("facebook"), fb, tree))
    }

    @Test fun snapchatSpotlightSelected() {
        val sc = "com.snapchat.android"
        val tree = FakeUiTree(FakeNode(children = listOf(
            FakeNode(desc = "Chat"),
            FakeNode(desc = "Spotlight", isSelected = true),
        )))
        assertNotNull(Matcher.matchScreen(TestRules.app("snapchat"), sc, tree))
    }
}

class EscalationTest {
    private val pkg = "com.google.android.youtube"

    @Test fun firstBlockIsBack() {
        assertEquals(BlockPolicy.Escape.BACK, BlockPolicy().onScreenBlock(pkg, 1000))
    }

    @Test fun repeatAfterSettleWithinFourSecondsIsHome() {
        val p = BlockPolicy()
        p.onScreenBlock(pkg, 1000)
        assertTrue(p.allowImmediate(pkg, 2500)) // settle window over
        assertEquals(BlockPolicy.Escape.HOME, p.onScreenBlock(pkg, 2500))
    }

    @Test fun repeatMuchLaterIsBackAgain() {
        val p = BlockPolicy()
        p.onScreenBlock(pkg, 1000)
        assertEquals(BlockPolicy.Escape.BACK, p.onScreenBlock(pkg, 9000))
    }

    @Test fun clickIsNotAStrike() {
        val p = BlockPolicy()
        p.onClickBlock(pkg, 1000)
        assertFalse(p.allowImmediate(pkg, 1500))
        assertEquals(BlockPolicy.Escape.BACK, p.onScreenBlock(pkg, 2100))
    }

    @Test fun wholeAppHasShortPause() {
        val p = BlockPolicy()
        p.onWholeAppBlock("com.zhiliaoapp.musically", 1000)
        assertFalse(p.allowImmediate("com.zhiliaoapp.musically", 1300))
        assertTrue(p.allowImmediate("com.zhiliaoapp.musically", 1700))
    }
}

class StatsTest {
    @Test fun countsUpWithinADay() {
        assertEquals(1, Stats.next(null, 0, "2026-12-10"))
        assertEquals(6, Stats.next("2026-12-10", 5, "2026-12-10"))
    }

    @Test fun resetsAtMidnight() {
        assertEquals(1, Stats.next("2026-12-09", 40, "2026-12-10"))
        assertEquals(0, Stats.countFor("2026-12-09", 40, "2026-12-10"))
        assertEquals(40, Stats.countFor("2026-12-10", 40, "2026-12-10"))
    }
}

class OemTest {
    @Test fun knownMakersHaveSettings() {
        for (m in listOf("Xiaomi", "POCO", "samsung", "OnePlus", "realme", "vivo", "HUAWEI", "HONOR")) {
            val brand = Oem.brandFor(m)
            assertNotNull(m, brand)
            brand!!.screens.forEach { assertTrue(it, it.split('/').size == 2) }
        }
    }

    @Test fun stockAndroidPhonesHaveNone() {
        assertNull(Oem.brandFor("Google"))
        assertNull(Oem.brandFor("motorola"))
    }
}
