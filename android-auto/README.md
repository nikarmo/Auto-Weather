# One UI Auto Weather — Native Android Auto Project

This folder is a complete Android Studio project using the **Android Car App Library** (`androidx.car.app`) for Android Auto plus a companion One UI Jetpack Compose phone interface.

## Build the APK Automatically in GitHub Actions (No Local Android Studio Needed)

1. Push this repository to GitHub.
2. Open the **Actions** tab → select **Build Android Auto APK** → click **Run workflow** (it also runs automatically whenever `android-auto/` changes on `main`/`master`).
3. Once finished, download **oneui-auto-weather-debug-apk** from the workflow run's **Artifacts** section and install `app-debug.apk` on your Android phone.

## Or Build Locally in Android Studio

1. Download or copy the `android-auto/` folder to your computer.
2. Open **Android Studio** (Ladybug or newer) and select **Open** → choose the `android-auto/` folder.
3. Let Gradle sync download dependencies automatically.
4. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Your installable APK will be generated at:
   `android-auto/app/build/outputs/apk/debug/app-debug.apk`

## Test on Android Auto

- **Desktop Head Unit (DHU):** Install the Android Auto Desktop Head Unit from Android Studio's SDK Manager (**SDK Tools → Android Auto Desktop Head Unit Emulator**), install the APK on your phone, enable Android Auto Developer Settings, and start the head unit server.
- **In Your Car (Sideloaded Debug APK):** On your phone, open **Settings → Connected devices → Android Auto**, tap the **Version** number 10 times to enable Developer Settings, open the top-right menu → **Developer settings**, and enable **Unknown sources**.

## Connecting Your Own Weather API

All mock data lives in `app/src/main/java/com/nikarmo/autoweather/data/MockWeatherRepository.kt`. Replace it with your API client while keeping `WeatherCityData`, `selectedCity`, and `units` intact.
