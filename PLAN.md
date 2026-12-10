# Unscroll: build plan, phase by phase

## What we're building
Unscroll is an Android app that stops you watching Reels, Shorts and TikTok.

When you open one of those, Unscroll:
1. notices,
2. covers the screen with a "Blocked" card, and
3. presses Back for you.

It's written in **Kotlin**. That's the only language Android lets "watch the screen" apps use. Rust and C++ can't see other apps' screens, so they wouldn't help here.

**How it sees the screen:** Android has a feature called an **Accessibility Service**, which was made for screen readers. A screen reader can read what's on screen and press buttons for you, and Unscroll uses the same feature to read the screen of other apps.

**How it recognises Shorts:** every button and screen in an app has a hidden name, for example YouTube's Shorts player is called `reel_watch_player`. Unscroll looks for those names. Apps sometimes rename them in updates, so Unscroll has a built-in **Inspector** that prints the names on the current screen to a log. When a block stops working, you use it to find the new name.

We build it one phase at a time. Each phase ends with something you can install and try on your phone. We don't start the next phase until the current one works.

---

## Phase 0: Get the tools ready (this PC)
**What happens:** I install what's needed to build Android apps:
- Java (JDK 17)
- the Android SDK (Android's build kit)
- Gradle (the build tool)

**Your part:** Android's SDK asks you to accept Google's licence. I'll stop and ask you before accepting it.

**Done when:** an empty test app builds without errors.

---

## Phase 1: MVP, block YouTube Shorts only
The smallest version that's actually useful.

**What it does:**
- You open YouTube Shorts, either by tapping the Shorts tab or by opening a Short from the Home feed.
- A dark "Blocked" card covers the screen for about a second.
- Unscroll presses Back, and you land back on the YouTube Home feed.
- Normal YouTube videos keep working, even ones with "Shorts" in the title.

**The app screen:** one simple screen with:
- the status: "Blocker is ON" or "OFF"
- a button that opens the Android setting where you switch Unscroll on
- an **Inspector** switch, used to find the hidden screen names (explained above)

**How you test it:**
1. Connect your phone with a USB cable and I give you one command to install the app. Or copy the `.apk` file to the phone and install it from there.
2. Turn Unscroll on in Settings → Accessibility.
3. Open YouTube and tap Shorts. You should get kicked back to Home.

**Done when:** Shorts gets blocked on your phone, and normal videos don't.

---

## Phase 2: More apps
**What it adds:**
- **Instagram Reels:** the Reels tab, and reels opened from DMs or the feed.
- **TikTok:** the whole app is blocked. Opening it sends you straight to your phone's home screen.
- **Facebook Reels** and **Snapchat Spotlight.**
- **A switch for each app** inside Unscroll, so you choose what gets blocked.
- **Block rules moved into a rules file.** When YouTube or Instagram rename something in an update, we just edit that file. No code changes.
- **Loop breaker:** if you keep going back into Shorts, Unscroll sends you to the phone's home screen instead of just pressing Back.

**Done when:** each app is blocked on your phone. Facebook may need one round of checking with Inspector, because its screens are harder to read.

---

## Phase 3: Block them in the browser too
**What it adds:** you can't get around the block by opening youtube.com/shorts, instagram.com/reels or tiktok.com in Chrome, Firefox or Samsung Internet. Unscroll reads the address bar.

**Doesn't block:** searching Google for "youtube shorts".

**Can't block:** links opened inside WhatsApp, Reddit and similar apps. Their built-in browser shows only the site name, not the full address.

**Done when:** those addresses are blocked in all three browsers.

---

## Phase 4: Lockdown (make it hard to turn off)
> **Changed 2026-12-10: built as a soft lock instead.** Only the in-app timer stays: blocked apps can't be switched off inside Unscroll and the delay can't be shortened. No device admin and no Settings guard, so Settings and uninstalling work normally. The text below is the original, stronger design, kept for reference.

**What it adds:**
- **Can't be uninstalled.** Unscroll registers itself as a "device admin". Android won't uninstall a device admin, whether you try from the home screen, the Play Store or anywhere else.
- **Settings is guarded.** While Lockdown is on, any Settings page about Unscroll kicks you out straight away. That includes:
  - the Accessibility switch
  - Force Stop
  - Uninstall
  - Device admin
  - battery pages
- **Cooldown timer.** To turn Lockdown off, you press "Request unlock" and then wait the delay you picked when you turned it on: 1 hour, 6 hours, 24 hours or 72 hours.
  - Changing the phone's clock doesn't speed it up.
  - Rebooting doesn't reset it.
  - Time while the phone is switched off doesn't count.
- **No changing your mind under Lockdown:** you can't switch off blocked apps or shorten the timer. You can add more apps, or make the timer longer.
- **Safety check before arming:** Lockdown only turns on if the blocker and device admin are both active, so you can't lock yourself out halfway through setup.
- **When the timer ends:** an Unlock screen lets you remove the protection and turn the blocker off. Or you re-arm Lockdown.

**Done when:** with Lockdown on, you can't uninstall the app, turn it off, or force-stop it on your phone, and the timer survives a reboot.

**Honest limit:** someone determined can still get around it by booting the phone into "Safe Mode" or by using a PC with developer tools. No app can stop that without rooting the phone.

---

## Phase 5: Polish and reliability
**What it adds:**
- **The full custom-designed screen:** hand-drawn switches, timer chips, cards and a dark theme. No default Android controls, per your rule.
- **Setup checklist** with live status:
  - blocker on
  - device admin on
  - battery saver ignoring Unscroll
  - phone-maker battery killers turned off (Xiaomi, Samsung, Oppo, OnePlus, Vivo, Huawei)

  Each item has a button that takes you to the right page. Without the battery items, some phones silently kill the blocker after a few hours.
- **"Blocked today" counter.**
- **Help card** for Android 13+ phones that refuse to turn the blocker on after installing from a file.

**Done when:** the app looks finished, and the blocker keeps running overnight on your phone.

---

## How each phase is checked
- **Automatic tests on this PC:** the blocking logic, timer and web addresses are checked with fake screens, so mistakes show up without a phone.
- **I build the `.apk` file** and confirm it builds without errors.
- **You try it on your phone.** I can't reach your phone from here. You tell me what got blocked and what didn't. If something isn't blocked, turn on Inspector, and we use the screen names it prints to fix the rules file.

---
---

# Engineering notes (for me; you can skip this)
Decisions from six review rounds, grouped by the phase where each one gets built.

**Phase 0**
- JDK 17 via `winget install Microsoft.OpenJDK.17`.
- Android cmdline-tools from dl.google.com, moved to `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest\`. Set `ANDROID_HOME`; `local.properties` has `sdk.dir`.
- `sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"`. **Ask the user before accepting the licence.**
- Gradle 8.10 → generate the wrapper.
- AGP 8.7, Kotlin 2.0, compileSdk/targetSdk 35, minSdk 26.
- No runtime libraries. Tests only: junit 4.13.2 + `org.json:json:20240303` (Android's `org.json` throws "not mocked" in JVM tests).

**Phase 1**
- **Pure logic vs glue:**
  - `UiTree`/`UiNode` interfaces. The real one wraps `AccessibilityNodeInfo` and is `Closeable`, one per event: `tree.use{}` recycles every fetched node in `close()` on API 26–32.
  - `FakeUiTree` for tests, accepting full IDs only.
- **Lookups:**
  - IDs via the native `findAccessibilityNodeInfosByViewId`.
  - IDs are normalised to `pkg:id/name` when the rules load.
  - Text via our own breadth-first walk: skips branches not visible to the user, capped at depth 30 / 400 nodes. Native text search is empty on Compose screens.
- **YouTube rules:**
  - IDs `reel_watch_player`, `reel_player_page_container`.
  - Click rule: `desc` "Shorts" inside `pivot_bar`.
  - **No `reel_recycler`** until Inspector shows it's not on Home (it may be the Home-feed Shorts shelf).
- **Label matching:** equals the value, or starts with it followed by punctuation or end of text (e.g. "Shorts, tab 2 of 5"). Case-insensitive. Never a substring in the middle.
- **Click matching:** labels searched in the tapped node and its children; `insideViewId` in its parents. A missing source falls through to a screen check.
- **Event intake:**
  - Types: WINDOW_STATE_CHANGED, WINDOW_CONTENT_CHANGED, VIEW_CLICKED, VIEW_SCROLLED.
  - Content-changed and scroll share a 150 ms per-app throttle. State changes and clicks are checked immediately.
  - Feed rules read `rootInActiveWindow` only.
- **Package filter:** set at runtime via `setServiceInfo`, by changing the **existing** `serviceInfo`'s `packageNames`. The list is derived from the rules.
  - Inspector → `null` (all apps).
  - Prefs listener held strongly as a field, filtered by key.
- **Overlay:**
  - Window: `TYPE_ACCESSIBILITY_OVERLAY`, `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN`, touchable.
  - A `showing` flag (a repeat trigger extends the timer); `addView`/`removeView` in try/catch.
  - Removed in `onInterrupt`, `onUnbind` and `onDestroy`.
- **Screen match:** Back, then the card ~1.2 s, then an 800 ms settle window for that package.
- **Click match:**
  - Card now, Back after 200 ms. Suppression starts at the click (~1,000 ms total).
  - The pending Back is cancelled if the foreground package changes.
  - A click match isn't a strike.
- **Inspector:** logcat tag `Unscroll` with ids, classes, text and descriptions.
- **Unit tests:** labels, click container, quiet period, ID normalisation, breadth-first reaching bottom tabs, recycle on close.

**Phase 2**
- **`assets/rules.json`:** each rule is an AND of conditions.
  - Conditions: `viewId`, `text`, `desc` (lists of values, translations allowed), `className`, `selected`, `insideViewId`, `trigger` (screen/click), `wholeApp`, `url`, `allowHidden`.
- **Instagram:** `clips_viewer_view_pager`, `clips_video_container`; click on `desc` "Reels" inside `tab_bar`.
- **Facebook and Snapchat:** tab label + className + selected.
  - Facebook also gets a best-guess full-screen viewer rule for Reels opened from the feed or a link. **Must be verified with Inspector.**
- **TikTok `wholeApp`** (musically, trill, Lite): straight to Home + card, with no Back and no settle window. Short-circuited before reading the tree.
- **Escalation:** Home only if a screen rule matches again after the settle window, within 4 s.
- **Daily stats** keyed by `LocalDate`.

**Phase 3**
- **Address bars:**
  - Chrome `com.android.chrome:id/url_bar`
  - Firefox `org.mozilla.firefox:id/mozac_browser_toolbar_url_view`
  - Samsung `com.sec.android.app.sbrowser:id/location_bar_edit_text`
  - All with `allowHidden: true`.
- **`Url.kt` normalisation:** lowercase; strip scheme and `www.`/`m.`/`mobile.`/`web.`; drop query and fragment.
- **Matching:**
  - Host + path prefix: youtube.com/shorts, instagram.com/reels, instagram.com/reel/, facebook.com/reel.
  - `tiktok.com` and every `*.tiktok.com`.
  - Skipped while the address bar has focus.
- **Tests:** m./mobile./vm. variants, a Google search for "youtube.com/shorts" doesn't match, bare instagram.com doesn't match.

**Phase 4**
- **`AdminReceiver`:** no policies. Refresh the UI on `onDisabled()`, since `removeActiveAdmin()` finishes later.
- **State machine** (OFF / LOCKED / COOLING_DOWN / UNLOCK_READY):
  - Arm and Re-arm require `BlockerService.isRunning` (in-process flag) + admin active.
  - In UNLOCK_READY the guard is off and the toggles are free.
  - Unknown transitions are rejected and tested.
- **Lockdown policy:** enabled targets locked; cooldown can't be shortened; checklist buttons disabled.
- **Guard:**
  - Watched packages:
    - `com.android.settings`
    - Samsung lool/sm_cn
    - `com.miui.securitycenter`
    - `com.coloros.safecenter`, `com.oplus.safecenter`, `com.oplus.battery`
    - `com.vivo.permissionmanager`, `com.huawei.systemmanager`
    - Google, AOSP, Samsung and MIUI package installers
  - Match: case-insensitive `contains("unscroll")` or `startsWith("unscr")`.
  - Scans `getWindows()` (with `flagRetrieveInteractiveWindows`), only while Lockdown is on. Skips the throttle. Cap per window.
- **Guard response:**
  - Card first.
  - Back if any window from the same package has focus; otherwise Home once.
  - Re-check every 150 ms; the card stays up while the window persists, max 5 s.
- **Cooldown:**
  - Saved: `remainingMs`, `lastElapsed`, `lastBootCount`. Wall clock never used.
  - `peek()` is pure and runs the reboot check (BOOT_COUNT changed, or elapsed went backwards; BOOT_COUNT read in try/catch). On a reboot it returns the saved value and calls `sync()`.
  - `sync()`: synchronized, safe to call twice. Persists on state changes, service connect, screen on/off, onResume/onPause, boot, shutdown + QUICKBOOT_POWEROFF (`.commit()`), and a ≥60 s checkpoint.
  - Screen receiver uses `RECEIVER_NOT_EXPORTED` on 33+ and is unregistered in `onDestroy`.
  - UI ticks every 1 s in memory.
- **Manifest:** `RECEIVE_BOOT_COMPLETED`.
- **Tests:** cooldown (reboot both ways, clock change, no disk writes per tick), policy, guard labels.

**Phase 5**
- **Custom Views:** `ToggleView`, `ChipGroupView`, cards, in-page confirm panels. All accessible: role, state, D-pad.
- **Layout:** `ScrollView` (`clipToPadding=false`); insets listener for systemBars + displayCutout (fallback on API 26–29); light status-bar icons.
- **`Oem.kt`:** deep links for Xiaomi, Samsung, Oppo/OnePlus, Vivo and Huawei, with an App Info fallback.
  - `<queries>` lists those packages (no `QUERY_ALL_PACKAGES`).
  - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- **Android 13+ help card:**
  - prefer `adb install -r`
  - App Info ⋮ → Allow restricted settings
  - `adb shell appops set dev.unscroll ACCESS_RESTRICTED_SETTINGS allow`
