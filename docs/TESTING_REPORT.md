# AEGISES Testing & Verification Report

**Date:** 2026-12-26  
**Build Variant:** `debug` (`app/build/outputs/apk/debug/app-debug.apk`, ~94.5 MB)  
**Target Test Device:** Android Emulator `emulator-5554` (`Medium_Phone_API_37.0`, Android 17 / API 37, 1080×2400)

## 1. JVM Unit Tests (`./gradlew testDebugUnitTest`)

**Result:** **24 / 24 PASSED (0 failures, 0 skipped)**

| Test Suite | Scope Verified | Status |
|---|---|---|
| `IndianSenderHeaderParserTest` | TRAI `-P`, `-S`, `-T`, `-G` suffixes; known Indian bank/UPI/gov org matching; `-P` urgent KYC mismatch; personal 10-digit mobile impersonation warning; benign personal SMS | Passed |
| `ScamRulesEngineTest` | English, Hindi (Devanagari), and Hinglish rules: OTP/PIN harvest, Bank KYC block, UPI collect/QR refund, electricity/SIM cut, digital arrest, APK/AnyDesk lure, lottery/KBC, fake jobs, loans, investments, fake payment credit, urgency, spam, benign hard-negatives | Passed |
| `LinkAnalyzerTest` | Punycode (`xn--`), Indian bank lookalikes (`sbi-kyc-update.xyz`), direct IP URLs, APK download links, shorteners, HTTPS-never-proves-safety note, SSRF guard blocking `127.0.0.1`, `10.0.0.1`, `172.16.0.5`, `192.168.1.1`, `169.254.169.254`, `100.64.0.1`, `0.0.0.0`, `::1`, `fc00::1`, `fe80::1`, `localhost`, `router.local` | Passed |
| `HybridDetectionAndMlTest` | Bundled `scam_classifier.tflite` (`TFL3` header validation); genuine TRAI header (`AD-SBIINB-S`) never skips content/link checks; ML classifier English spam vs ham separation; `FraudIntelligenceEngine` cross-linking without double counting | Passed |
| `SafeApkAndDnsParserTest` | Static APK Zip-Slip path traversal block (`../../system/evil.so`), >150 MB size limit block, mining native lib detection (`libxmrig_worker.so`), DNS QNAME wire parser (`pool.minexmr.com`), TLS ClientHello SNI parser (`sbi-kyc-update.xyz`), mining-pool suspicious-evidence flagging | Passed |
| `OfflineAssistantAndViewModelTest` | Rule-based offline assistant EN/HI/Hinglish routing & explicit non-AI notice; `HistoryViewModel` verdict filtering and offline `ConnectivityObserver` flow state | Passed |

## 2. On-Device Instrumented Tests (`emulator-5554`, `am instrument`)

**Result:** **5 / 5 PASSED in 12.082s**

| Test | Verification Target | Status |
|---|---|---|
| `AegisesDatabaseTest#keystorePassphraseManagerWrapsAndUnwrapsConsistently` | Real Android Keystore AES-256-GCM wrapping & unwrapping of 32-byte DB key | Passed |
| `AegisesDatabaseTest#encryptedSqlCipherDatabaseOpensWritesAndReads` | Real native SQLCipher `4.22.0` encrypted Room DB create, insert, query, delete | Passed |
| `AegisesDatabaseTest#onDeviceLiteRtClassifierRunsRealTfliteInferenceOnDevice` | Real native Google AI Edge LiteRT `2.5.0` (`CompiledModel`) running `scam_classifier.tflite` on Android | Passed |
| `AegisesDatabaseTest#insertsUpdatesDeletesAndClearsScanRecordsAndTrustedSenders` | Room `ScanRecordDao` & `TrustedSenderDao` CRUD, feedback, delete-all | Passed |
| `AegisesNavigationTest#bottomNavigationSwitchesBetweenAllFiveTabs` | Jetpack Compose UI navigation across Home, Messages, Apps, History, Settings, Home | Passed |

## 3. Android Lint (`./gradlew lintDebug`)

- Ran full Android Lint (`app/build/reports/lint-results-debug.html` & `.sarif`).
- Surfaced and fixed:
  - 1 `NewApi` finding: added `Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q` guard for `AppOpsManager.unsafeCheckOpNoThrow` in `BehaviourMonitorWorker.kt` (falling back to `checkOpNoThrow` on API 26–28).
  - 2 `MissingPermission` Lint warnings in `NotificationHelper.kt` (already guarded by `canPostNotifications()` + `runCatching`).
- Remaining findings are non-blocking informational warnings (`UnusedResources`, `GradleDependency`, `OldTargetApi` targeting 35 on compileSdk 37).

## 4. Emulator Journeys & Visual Review (`docs/journeys/JOURNEY_RESULT.md`)

Executed full interactive journey on `emulator-5554` using `android install`, `android layout`, `android screen capture`, and `adb shell input`:
- Verified Dark theme (`01_home_dark.png` -> `01_home_dark_polished.png`), Light theme (`09_home_light.png`), Manual Scan (`02_manual_scan.png`), Threat Result (`03_threat_result_dark.png`, `100/100 Likely scam` with full OTP + KYC + personal-number impersonation + `sbi-kyc-update.xyz` lookalike reasons), Emergency 1930 (`04_emergency_1930.png`), Messages permission-denied state & Default SMS card (`05_messages.png`), Installed App Scanner (`06_apps.png`), Encrypted History (`07_history.png`), and Settings (`08_settings.png`).
- Visual review caught and resolved 4 real UX defects before final build:
  1. Excluded AEGISES itself from sideloaded-app self-flagging on Home.
  2. Fixed status bar icon contrast in Dark mode via `WindowCompat.getInsetsController`.
  3. Fixed singular grammar ("1 app needs review").
  4. Changed low-caution app badge label from "Spam" to "Caution" and strengthened Emergency button outline contrast inside `errorContainer`.

## 5. Offline Python Tools Verification

- `tools/play_baseline/build_permission_baseline.py`: Verified `https://play.google.com/robots.txt` disallows Play listing crawling; built & validated `app/src/main/assets/play_permission_baseline.json` (11 categories, 18 reference apps, `2026-12-26`).
- `tools/ml/train_scam_classifier.py`: Trained on verified CC BY 4.0 datasets (zero synthetic leakage in real test splits), exported `app/src/main/assets/scam_classifier.tflite` (TFL3 FlatBuffer) and `scam_classifier_meta.json`, generated `docs/ML_REPORT.md` (English real held-out F1 = `0.9349`, ROC-AUC = `0.9964`, N = 1,040; Hinglish real held-out F1 = `1.0000`, N = 12; Hindi real N = 0 honestly disclosed with rules primary).
