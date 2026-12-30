plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.formatforge.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.formatforge.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.4.0"
        // ARM64 only, per project requirement. One ABI mechanism only.
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    // Pinned exact version. GPL variant, so this app is GPL-3.0.
    implementation(libs.ffmpegkit)
    implementation(libs.smart.exception.common)
    implementation(libs.smart.exception.java)
    testImplementation(libs.junit)
}
