# Unscroll (dopadead)

Android app that blocks short-form feeds: YouTube Shorts, Instagram Reels, TikTok, Facebook Reels, Snapchat Spotlight.
Kotlin, no libraries. Uses an Accessibility Service to read the screen and press Back/Home.

- **Website:** https://dopadead.netlify.app (source in [site/](site/); deploy with `npx netlify-cli deploy --dir site --prod`)
- **Download:** [latest APK](https://github.com/wizardamxn/dopadead/releases/latest/download/Unscroll.apk). Release builds need `keys/` (not in Git) and `.\build.ps1 assembleRelease`.
- **Plan & phases:** [PLAN.md](PLAN.md)
- **Block rules:** [app/src/main/assets/rules.json](app/src/main/assets/rules.json). Edit this file when an app renames things.
- **Status:** Phase 1 (YouTube) tested on a phone. Phase 2 (more apps), the Reels-loop fix, Phase 4 (soft Lockdown) and Phase 5 (keep-it-running checklist) built, waiting for phone testing. Phase 3 (browsers) skipped for now.

## Build (PowerShell)

The JDK and Android SDK live in `tools\` inside this folder (ignored by Git).

```powershell
.\build.ps1
```

Runs the tests and builds `app\build\outputs\apk\debug\app-debug.apk`.

## Install on a phone

- **USB (recommended):** `.\build.ps1 installDebug`
- **From a file:** Play Protect → More details → Install anyway. On Android 13+: App info → ⋮ → Allow restricted settings.

## Inspector

Turn on Inspector in the app, open the screen, then:
`.\tools\android-sdk\platform-tools\adb.exe logcat -s Unscroll`
