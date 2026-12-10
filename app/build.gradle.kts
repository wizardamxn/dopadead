plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.unscroll"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.unscroll"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.6.0-phase5"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // No runtime libraries on purpose: the APK is just Kotlin + the Android framework.
    testImplementation("junit:junit:4.13.2")
    // Android's built-in org.json is a stub in plain JVM tests; this is the real one, tests only.
    testImplementation("org.json:json:20240303")
}
