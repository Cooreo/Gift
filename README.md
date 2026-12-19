# Gift

Gift is a private, local-first period tracker and cycle-prediction app for Android, with a small GitHub Pages download site at **https://cooreo.github.io/Gift**.

- Native Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager, and a Glance widget.
- Minimum Android version: 8.0 / API 26. Target SDK: 35.
- No accounts, advertising, analytics, or health-data uploads. The only network request in the app is the optional, user-triggered check for public update metadata at `https://cooreo.github.io/Gift/latest.json`.
- Cycle dates and logs are stored on-device. Gift is not medical advice and is not a contraceptive.

## Build locally

1. Install Android Studio with Android SDK Platform 35 and Build Tools 35, plus a JDK 17 runtime.
2. Open this repository in Android Studio and allow Gradle sync, or use the checked-in Gradle wrapper:

   ```sh
   ./gradlew testDebugUnitTest
   ./gradlew assembleDebug
   ./gradlew :app:stageWebsiteApk
   ```

3. Install the debug APK from `app/build/outputs/apk/debug/app-debug.apk`, or run the `app` configuration from Android Studio.
4. `:app:stageWebsiteApk` builds a signed release APK and copies it to the repository-root `release/Gift.apk` folder. Release signing requires a private PKCS#12 keystore supplied through `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. Keep the keystore outside the repository.

The JVM unit tests cover prediction rules, manual-period validation, date parsing, and synthetic Flo-like ZIP archives containing both nested JSON and CSV exports.

## First-run experience and data

On first launch, choose Flo ZIP import, manual entry, or a fresh start. The Flo importer scans JSON, CSV, and JSON-in-TXT entries, presents a review before saving, and keeps raw source records locally for information it cannot yet map. Import records are fingerprinted so the same ZIP can be imported only once; imported periods and log dates are also de-duplicated.

The actual Flo export schema can change and is not available as a fixed contract. Gift therefore uses a tolerant parser rather than assuming one layout. If an archive contains no recognizable data, the app offers a safe diagnostic containing file types and up to three field labels per entry—never archive names, filenames, or health-data values. A real Flo export has not been independently verified against this implementation.

Use **Settings → Export my data** to create a ZIP containing JSON, CSV, import history, and raw imported records. **Settings → Delete all data** removes the local database and preferences after confirmation.

## Build the APK and deploy the website

The repository does **not** create GitHub Releases. On `main`, the Android workflow runs tests, builds a signed APK, stages it in the runner at repository-root `release/Gift.apk` (the APK is generated, not committed), updates `site/latest.json`, then bundles the site and APK together for Pages. After a successful build on `main`, the Pages workflow deploys that bundle, so the website's download buttons serve the APK at `/Gift/release/Gift.apk`. The build number supplies `versionCode`; the version name is `1.0.<run_number>`. The same private signing key must be retained for future in-place app updates. Non-main `arena/**` branches stage a debug APK at `release/Gift.apk` and upload a preview bundle as Actions artifacts, but do not deploy the live website.

### One-time GitHub repository settings

1. In **Settings → Pages**, choose **GitHub Actions** as the build and deployment source.
2. Create a private PKCS#12 release keystore outside the repository and back it up securely. For example:

   ```sh
   keytool -genkeypair -v -keystore gift-release.p12 -storetype PKCS12 -alias gift -keyalg RSA -keysize 3072 -validity 10000
   base64 -w 0 gift-release.p12
   ```

   Add these values under **Settings → Secrets and variables → Actions → New repository secret**: `ANDROID_KEYSTORE_BASE64` (the base64 output), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. Do not commit the keystore or passwords. Keep this same signing identity backed up; changing it prevents Android from accepting future APKs as in-place updates.
3. Ensure GitHub Actions are enabled for the repository. Push a commit to `main` to build the APK and deploy the site. The first Pages deployment may take a few minutes; the resulting URL is `https://cooreo.github.io/Gift`.

## Install the APK

Download the latest APK from the website. It is served directly from the deployed `release/Gift.apk` folder; the project does not create GitHub Releases. Open it on Android. If Android asks, enable **Allow from this source** for the browser or file manager used to open the download, then return to the installer. This permission can be turned off again after installation.

## Privacy and safety

All cycle data stays on your phone. App lock is an optional local PIN; when enabled, the home-screen widget hides cycle details. Reminders can be made discreet so notification text says only “Reminder.” Predictions are estimates based on cycle history and are not a diagnosis, medical advice, or contraception. They should not be used to prevent pregnancy.
