# MARK LVII — Native Android (Kotlin) starter

This is a native Android application project. It does **not** use WebView, a local browser, FastAPI, or Termux.

## Implemented in this starter
- Native Jetpack Compose HUD layout with the cyan/black/orange visual language.
- Procedural Arc Reactor rendered on Compose Canvas: eight copper coil blocks, eight cyan segments, inner retaining ring, bright core and honeycomb detail.
- Android SpeechRecognizer without forcing `uz-UZ`. On Android 14+ it requests language detection and language switching. Older recognizers use their configured/default recognition language; use the device speech service's language settings if auto-detection is unavailable.
- Android TextToSpeech, preferring the detected speech locale and otherwise inferring a likely language from the response.
- Native PackageManager app discovery and launch intents. The app list is limited to apps with launcher activities. Voice commands such as `open Telegram`, `och Telegram`, `ishga tushir Chrome` are handled locally.
- CPU/RAM/Battery readings from Android system APIs/procfs where available.
- Gemini REST chat using `gemini-2.5-flash`. The API key is encrypted with AES-GCM using Android Keystore.

## Build
Open this folder in Android Studio (Hedgehog or newer), allow Gradle sync, then Run on an Android phone.

Requirements:
- JDK 17
- Android SDK 35
- Android Studio with Kotlin/Compose support

The generated ZIP does not include a prebuilt APK or Gradle wrapper binary. Android Studio will resolve Gradle and dependencies during sync.

## First launch
1. Open Settings (gear icon).
2. Paste your Gemini API key and save.
3. Press MIC / VOICE and grant microphone permission.
4. Use the apps icon to browse launchable apps, or say `open Telegram`.

## Speech language behavior
- The app does not hardcode Uzbek as the STT language.
- Android 14+ language detection/switching is requested from the installed speech-recognition service.
- The recognizer must support the language. Uzbek recognition quality and availability depend on the device's speech provider; Android's API cannot guarantee a high-quality Uzbek model.
- The transcript is sent unchanged. The AI prompt explicitly requires a response in the same language as the user's message, so English speech should remain English.
- If auto detection is unavailable on the phone, set the preferred recognition language in Android's speech service settings. A future iteration can add explicit language buttons and a bundled offline Whisper model.

## Current boundaries
- App launching is implemented; operating another app's internal screen/actions is not. That requires an explicitly enabled Android Accessibility Service and user-granted permission, designed with visible controls and confirmations.
- This is a first native port, not a complete port of every desktop Python action, plugin, memory module, or Gemini Live feature.
- No background wake-word listener yet. Continuous microphone use needs a foreground service and a persistent notification; it is not silently enabled.


## Build APK using GitHub Actions from an Android phone

1. Create a new empty GitHub repository named `Mark-LVII-Android` (do not add a README, license, or .gitignore during creation).
2. Upload the **contents** of this project folder to the repository root. Make sure `.github/workflows/android-apk.yml` is included.
3. Open the repository's **Actions** tab. If prompted, enable GitHub Actions.
4. Select **Build MARK LVII APK** and press **Run workflow**, or wait for the first push-triggered build.
5. Open the completed workflow run, scroll to **Artifacts**, and download `mark-lvii-debug-apk`.
6. Extract the artifact ZIP on Android and install `app-debug.apk`. Allow installation from the browser/files app when Android prompts.

The workflow uses JDK 17, Android SDK 35 and Gradle 8.9. It builds a debug APK and stores it as a 14-day workflow artifact. No Gemini key is required at build time; enter the key in the app's Settings after installation.

Do not commit API keys, signing keystores, passwords, or `local.properties` to the repository.
