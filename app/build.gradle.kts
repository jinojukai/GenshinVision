plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.genshinvision"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.genshinvision"
        minSdk = 23
        // Build a compatibility APK for Android 12 (API 31) while retaining
        // the current compile SDK and dependencies.
        targetSdk = 32
        versionCode = 4
        versionName = "0.3.1"
    }

    buildTypes {
        getByName("debug") {
            // Make the debug signing choice explicit for reproducible test builds.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
