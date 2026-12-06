plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.santhosh.island"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.santhosh.island"
        minSdk = 26
        // 33 on purpose: sideloaded app, avoids Android 14 foreground-service-type rules
        targetSdk = 33
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
