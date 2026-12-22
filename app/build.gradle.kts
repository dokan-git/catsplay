plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "hu.catplay"
    compileSdk = 35

    defaultConfig {
        applicationId = "hu.catplay"
        minSdk = 24
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"
    }

    // Rögzített debug-kulcs: így a CI-ben készült APK-k egymásra frissíthetők (a kulcs nyilvános, csak teszteléshez).
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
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
    // Futásidejű függőség nincs: csak a platform és a Kotlin standard könyvtár.
    testImplementation("junit:junit:4.13.2")
}
