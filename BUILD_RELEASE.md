# SENTINEL X — Android Release Build Guide

- **Platform:** Native Android (Kotlin + Jetpack Compose) — no React/Capacitor wrapper required
- **Application ID:** `com.sentinelx.app`
- **Version:** `4.0` (`versionCode = 4`)
- **SDK:** `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37`
- **Permissions (minimal):** `USE_BIOMETRIC`, `POST_NOTIFICATIONS`, `ACCESS_NETWORK_STATE`
- **Backup Protection:** `android:allowBackup="false"` with explicit exclusions in `data_extraction_rules.xml` and `backup_rules.xml`

## Included Modules
1. Security Dashboard (SOC)
2. Firewall Center (local app-initiated URL filtering)
3. Network Security Center
4. Threat Detection Center
5. SOC Operations Center (incidents, timeline, JSON/PDF reports)
6. Mobile Device Protection Center (checklists, safe Settings intents, `BiometricPrompt` check)
7. Backup & Recovery Center v4.0 (AES-256-GCM encrypted vault backup, validation, preview, history)
8. Encrypted Vault (local AES-256-GCM / Android Keystore)

## 1. Build via Android Studio (Recommended)
1. Export/download this project and extract it locally (or clone from GitHub).
2. Open the **root folder** (containing `settings.gradle.kts`, `build.gradle.kts`, and `app/`) in Android Studio.
3. Wait for Gradle Sync to finish (Android Studio generates `local.properties` automatically).
4. Select **Build → Generate Signed App Bundle / APK...**
5. Choose **APK** (direct install) or **Android App Bundle** (Google Play Store).
6. Select or create your upload keystore (keep it backed up securely; key alias: `upload`).
7. Pick the **`release`** variant and click **Create**.
   - Signed APK output: `app/release/app-release.apk` (or `app/build/outputs/apk/release/app-release.apk`)
   - Signed AAB output: `app/release/app-release.aab`

## 2. Build via Gradle CLI
Place your upload keystore at `my-upload-key.jks` in the project root (with key alias `upload`), or set `KEYSTORE_PATH` to its location.

### macOS / Linux
```bash
export KEYSTORE_PATH="$(pwd)/my-upload-key.jks"
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

### Windows (PowerShell)
```powershell
$env:KEYSTORE_PATH="$PWD\my-upload-key.jks"
$env:STORE_PASSWORD="your-store-password"
$env:KEY_PASSWORD="your-key-password"
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
```
*(If `gradlew.bat` is not present on Windows, use Android Studio's Build menu above.)*

## 3. Debug APK & Unit Tests
```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
- Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Security Reminders
- Never commit `.jks` keystores, signing passwords, or private API keys to source control.
- Future updates must increment `versionCode` in `app/build.gradle.kts` and be signed with the same upload keystore.
- Vault data stays local and encrypted; never export passwords, OTPs, UPI PINs, or CVVs into plaintext backups.
