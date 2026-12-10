# Builds Unscroll with the JDK and Android SDK kept in .\tools (so nothing depends on AppData).
# Usage: .\build.ps1            -> run tests + build app\build\outputs\apk\debug\app-debug.apk
#        .\build.ps1 installDebug  -> also install on a phone connected over USB
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = (Get-ChildItem "$PSScriptRoot\tools" -Directory -Filter 'jdk-17*' | Select-Object -First 1).FullName
$env:ANDROID_HOME = "$PSScriptRoot\tools\android-sdk"
& "$PSScriptRoot\gradlew.bat" testDebugUnitTest assembleDebug @args
