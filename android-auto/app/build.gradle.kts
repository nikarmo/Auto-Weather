import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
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

android {
    namespace = "com.nikarmo.autoweather"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nikarmo.autoweather"
        minSdk = 26
        targetSdk = 35
        versionCode = 25
        versionName = "1.4.3"

        buildConfigField("String", "OPENWEATHER_API_KEY", "\"$safeOwmKey\"")
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"$safeGoogleMapsKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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

    kotlinOptions {
        jvmTarget = "17"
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

    // Core & Companion One UI Compose UI
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
