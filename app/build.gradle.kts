import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.zip.ZipFile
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
        testInstrumentationRunner = "com.voltline.vime.ParityInstrumentation"
        minSdk = 28
        targetSdk = 36
        versionCode = 5
        versionName = "1.0 beta 4"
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
        debug {
            if (providers.gradleProperty("parityDevice").orNull == "true") applicationIdSuffix = ".parity"
            // -PminifyDebug=true runs the device tests against R8 output, as release ships.
            if (providers.gradleProperty("minifyDebug").orNull == "true") {
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-test.pro")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val releaseKey = signingConfigs.findByName("release")
            if (providers.gradleProperty("distribution").orNull == "true") {
                check(releaseKey != null) { "Distribution requires release signing credentials" }
            }
            signingConfig = releaseKey ?: signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    // Engine assets are copied to internal storage on first launch (EngineData)
    // and read from there, never from the APK, so they ship compressed.
    packaging { jniLibs { useLegacyPackaging = false } }
}

// Use the released archive unless a developer explicitly selects a source build.
val engineAar = providers.gradleProperty("vimeEngineAar").getOrElse("locked").let { option ->
    if (option == "source") return@let null
    if (option != "locked") return@let rootProject.file(option)
    val lock = JsonSlurper().parse(rootProject.file("engine/AndroidRelease.json")) as Map<*, *>
    val revision = rootProject.file("engine/VimeEngine.revision").readText().trim()
    require(lock["engine"] == revision) { "Restore AndroidRelease.json with the engine revision" }
    val archive = rootProject.file("vendor/engine/VimeEngine-$revision.aar")
    require(archive.isFile) { "Run python3 scripts/engine_release.py fetch first" }
    val digest = MessageDigest.getInstance("SHA-256")
    archive.inputStream().buffered().use { stream ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    require(digest.digest().joinToString("") { "%02x".format(it) } == lock["aar_sha256"]) {
        "AAR checksum differs from AndroidRelease.json"
    }
    archive
}
if (engineAar != null) {
    val expected = rootProject.file("engine/VimeEngine.sha256").readText().trim()
    ZipFile(engineAar).use { zip ->
        val marker = requireNotNull(zip.getEntry("META-INF/vime-engine.sha256")) { "Missing engine fingerprint" }
        val actual = zip.getInputStream(marker).bufferedReader().use { it.readText().trim() }
        require(actual == expected) { "Engine AAR does not match engine/VimeEngine.sha256" }
    }
    val hostDirectory = layout.buildDirectory.dir("generated/hostAssets")
    val hostAssets = tasks.register<Sync>("syncHostAssets") {
        from("src/main/assets") { exclude("engine/**") }
        into(hostDirectory)
    }
    tasks.named("preBuild") { dependsOn(hostAssets) }
    android.sourceSets.getByName("main") {
        jniLibs.setSrcDirs(emptyList<String>())
        assets.setSrcDirs(listOf(hostDirectory))
    }
}

dependencies {
    if (engineAar != null) implementation(files(engineAar))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.savedstate:savedstate-ktx:1.5.0")
}
