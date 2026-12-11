import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use(::load)
}

fun signingProp(propKey: String, envKey: String): String? =
    keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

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
    signingConfigs {
        val storePath = signingProp("storeFile", "VIME_KEYSTORE_PATH")
        val storePass = signingProp("storePassword", "VIME_KEYSTORE_PASSWORD")
        val alias = signingProp("keyAlias", "VIME_KEY_ALIAS")
        val keyPass = signingProp("keyPassword", "VIME_KEY_PASSWORD")
        if (storePath != null && storePass != null && alias != null && keyPass != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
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
