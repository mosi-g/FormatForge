plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.formatforge.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.formatforge.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.1.1"
        // ARM64 only, per project requirement. One ABI mechanism only.
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    // Maintained FFmpegKit fork (original arthenica artifacts were removed
    // from Maven Central in April 2025). GPL variant: provides libx264.
    // Pinned exact version. This makes the app GPL-3.0; see README.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.7")
    // FFmpegKitConfig needs smart-exception at runtime; the fork's POM does
    // not reliably pull it in, and without it the first FFmpeg call dies
    // with NoClassDefFoundError: com.arthenica.ffmpegkit.FFmpegKitConfig.
    implementation("com.arthenica:smart-exception-common:0.2.1")
    implementation("com.arthenica:smart-exception-java:0.2.1")
    testImplementation("junit:junit:4.13.2")
}
