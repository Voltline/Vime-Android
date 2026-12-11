plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.voltline.vime"
    compileSdk = 37
    compileSdkMinor = 1
    defaultConfig {
        applicationId = "com.voltline.vime"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1 beta 1"
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        // Test builds for friends: signed with the local debug key until a
        // release key exists. A build signed with another key needs an uninstall first.
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") }
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += listOf("bin", "louds", "binary", "txt", "yaml", "vimeml", "model") }
    packaging { jniLibs { useLegacyPackaging = false } }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.savedstate:savedstate-ktx:1.5.0")
}
