import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) {
        f.inputStream().use { load(it) }
    }
}

val rawOwmKey = (
    System.getenv("OPENWEATHER_API_KEY")
        ?: localProps.getProperty("OPENWEATHER_API_KEY")
        ?: ""
).trim()
val safeOwmKey = rawOwmKey.replace("\\", "\\\\").replace("\"", "\\\"")

val rawGoogleMapsKey = (
    System.getenv("GOOGLE_MAPS_API_KEY")
        ?: localProps.getProperty("GOOGLE_MAPS_API_KEY")
        ?: ""
).trim()
val safeGoogleMapsKey = rawGoogleMapsKey.replace("\\", "\\\\").replace("\"", "\\\"")

val rawGeminiKey = (
    System.getenv("GEMINI_API_KEY")
        ?: localProps.getProperty("GEMINI_API_KEY")
        ?: ""
).trim()
val safeGeminiKey = rawGeminiKey.replace("\\", "\\\\").replace("\"", "\\\"")

val rawBuildDate = (System.getenv("APP_BUILD_DATE") ?: "").trim()
val safeBuildDate = rawBuildDate.replace("\\", "\\\\").replace("\"", "\\\"")

val keystorePath = (
    System.getenv("ANDROID_KEYSTORE_PATH")
        ?: localProps.getProperty("ANDROID_KEYSTORE_PATH")
        ?: ""
).trim()
val keystorePassword = (
    System.getenv("ANDROID_KEYSTORE_PASSWORD")
        ?: localProps.getProperty("ANDROID_KEYSTORE_PASSWORD")
        ?: ""
).trim()
val keyAliasValue = (
    System.getenv("ANDROID_KEY_ALIAS")
        ?: localProps.getProperty("ANDROID_KEY_ALIAS")
        ?: ""
).trim()
val keyPasswordValue = (
    System.getenv("ANDROID_KEY_PASSWORD")
        ?: localProps.getProperty("ANDROID_KEY_PASSWORD")
        ?: ""
).trim()
val hasReleaseSigning = keystorePath.isNotEmpty() &&
    file(keystorePath).exists() &&
    keystorePassword.isNotEmpty() &&
    keyAliasValue.isNotEmpty() &&
    keyPasswordValue.isNotEmpty()

android {
    namespace = "com.nikarmo.autoweather"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nikarmo.autoweather"
        minSdk = 26
        targetSdk = 35
        versionCode = 100
        versionName = "1.4.55"

        buildConfigField("String", "OPENWEATHER_API_KEY", "\"$safeOwmKey\"")
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"$safeGoogleMapsKey\"")
        buildConfigField("String", "GEMINI_API_KEY", "\"$safeGeminiKey\"")
        buildConfigField("String", "BUILD_DATE", "\"$safeBuildDate\"")
    }

    signingConfigs {
        getByName("debug") {
            val persistentB64 = file("debug-keystore.b64")
            val persistentDebugKeystore = file("debug.keystore")
            if (persistentB64.exists()) {
                val decodedKeystore = File(
                    System.getProperty("java.io.tmpdir"),
                    "autoweather-persistent-debug.keystore"
                )
                val expectedBytes = Base64.getMimeDecoder().decode(persistentB64.readText())
                if (!decodedKeystore.exists() || !decodedKeystore.readBytes().contentEquals(expectedBytes)) {
                    decodedKeystore.parentFile?.mkdirs()
                    decodedKeystore.writeBytes(expectedBytes)
                }
                storeFile = decodedKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            } else if (persistentDebugKeystore.exists()) {
                storeFile = persistentDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Android Auto Car App Library (1.7.0 adds official WEATHER category support)
    implementation("androidx.car.app:app:1.7.0")
    implementation("androidx.car.app:app-projected:1.7.0")

    // Coroutines for non-blocking live weather & radar tile fetching
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Background IMGW & incoming rain alerts
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Core & Companion One UI Compose UI
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
