# Auto Weather — Native Android Auto Project

This folder is a complete Android Studio project (`com.nikarmo.autoweather`) using the **Android Car App Library** (`androidx.car.app`) for Android Auto plus a companion One UI Jetpack Compose phone interface.

## Build Automatically in GitHub Actions (No Local Android Studio Needed)

1. Push this repository to GitHub.
2. Open the **Actions** tab → select **Build Android Auto APK & AAB** → click **Run workflow** (it also runs automatically whenever `android-auto/` changes on `main`/`master`).
3. Download **auto-weather-debug-apk** (always built) and/or **auto-weather-release-aab** (built automatically when signing secrets are configured) from the workflow run's **Artifacts** section.

After a build on `main`, the website deployment publishes the APK as `AutoWeather.apk` and describes it in `version.json`, which installed apps check for updates.

- Setting any of the API key secrets below stops this, because the keys could be read from the public APK.
- After you add signing secrets, the signed release APK is published instead. Android refuses to update an app signed with another key, so uninstall the debug build once and install the new one. Keep a copy of the keystore: without it, installed apps can no longer be updated.
- An app installed with `adb install -i com.android.vending` may disappear from Android Auto after an in-app update. To keep it there, install new versions with [AAEnabler](https://github.com/malebuffy/aaenabler) on the phone, or from a computer with `adb install -r -i com.android.vending AutoWeather.apk`.

### Beside navigation

By default the car app registers as a navigation app, which lets it draw the full-screen dashboard but takes the place of the map. **Places → Beside navigation (Android Auto)** in the phone app switches to a second service registered as a weather app, with the same dashboard tiles and a button that reads the forecast aloud. Tabs switch between the current weather, daily rain, daily temperature and the 7-day forecast. Android Auto decides whether to show it next to the map, depending on the screen. Reconnect the phone after switching.

### Optional GitHub Repository Secrets

Go to **Settings → Secrets and variables → Actions** to configure:

- **Weather API keys (optional — can also be entered directly inside the phone app):**
  - `OPENWEATHER_API_KEY`
  - `GOOGLE_MAPS_API_KEY`
- **Google Play release `.aab` signing (optional — enables `auto-weather-release-aab`):**
  - `ANDROID_KEYSTORE_BASE64` — base64-encoded upload keystore (`base64 -w 0 upload-keystore.jks`)
  - `ANDROID_KEYSTORE_PASSWORD` — keystore password
  - `ANDROID_KEY_ALIAS` — key alias
  - `ANDROID_KEY_PASSWORD` — key password

To generate a new Play Store upload keystore locally:
```bash
keytool -genkey -v -keystore upload-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias autoweather
base64 -w 0 upload-keystore.jks
```

## Or Build Locally in Android Studio

1. Download or copy the `android-auto/` folder to your computer.
2. Open **Android Studio** (Ladybug or newer) and select **Open** → choose the `android-auto/` folder.
3. Let Gradle sync download dependencies automatically.
4. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)** (or **Build App Bundle(s)**).

## Testing on Android Auto

- **Desktop Head Unit (DHU):** Install the Android Auto Desktop Head Unit from Android Studio's SDK Manager, install the APK on your phone, enable Android Auto Developer Settings, and start the head unit server.
- **Real Car Head Unit:** Because Android Auto blocks sideloaded `androidx.car.app` template apps even with "Unknown sources" enabled, either install via `adb install -i com.android.vending app-debug.apk` (after uninstalling any previous copy) or upload the signed `app-release.aab` to **Google Play Console → Internal Testing / Internal App Sharing**.
