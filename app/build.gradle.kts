plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "au.com.testdataservices.opentds.smscapture"
    compileSdk = 35

    defaultConfig {
        applicationId = "au.com.testdataservices.opentds.smscapture"
        minSdk = 29

        // Do NOT raise this to 37 or above. On Android 17, an app that targets API 37+
        // is given texts containing one-time codes three hours late, and those are the
        // texts this app exists to catch. See "Android 17" in README.md.
        targetSdk = 34

        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        // The target version is held back on purpose (above), and the app is not on Google Play.
        disable += setOf("OldTargetApi", "ExpiredTargetSdkVersion")
    }
}

// The app itself has no third-party dependencies: only Android and the Kotlin standard library.
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
