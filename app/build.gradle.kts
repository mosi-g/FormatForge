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
        versionCode = 11
        versionName = "1.5.0"
    }
    // One APK per ABI plus a universal APK. Splits are the only ABI
    // mechanism (ndk.abiFilters must not be combined with splits).
    // NOTE: the pinned FFmpegKit AAR ships native libraries only for
    // arm64-v8a and x86_64 (verified from the AAR). The armeabi-v7a
    // and x86 APKs install and open, but conversion is unavailable
    // there and the app says so instead of crashing.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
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

// Per-ABI versionCode offsets so splits and the universal APK
// install/update correctly side by side: base * 10 + abi code,
// universal keeps the base code.
val abiVersionCodes = mapOf(
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86" to 3,
    "x86_64" to 4,
)
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters
                .firstOrNull { it.filterType.name == "ABI" }?.identifier
            val code = abiVersionCodes[abi]
            if (code != null) {
                output.versionCode.set(
                    (output.versionCode.get() ?: 0) * 10 + code,
                )
            }
        }
    }
}
