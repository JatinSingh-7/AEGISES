# AEGISES Testing & Verification Report

**Date:** 2026-12-26  
**Build Variant:** `debug` (`app/build/outputs/apk/debug/app-debug.apk`)  
**Target Test Device:** Android Emulator `emulator-5554` (`Medium_Phone_API_37.0`, Android 17 / API 37, 1080×2400)

## 1. JVM Unit Tests (`./gradlew testDebugUnitTest`)

**Result:** **34 / 34 PASSED (0 failures, 0 skipped)**

| Test Suite | Scope Verified | Status |
|---|---|---|
| `IndianSenderHeaderParserTest` (8 tests) | TRAI `-P`, `-S`, `-T`, `-G` suffixes; known Indian bank/UPI/gov org matching; `-P` urgent KYC mismatch; personal 10-digit mobile impersonation requiring **both** org claim **and** risky request/threat; personal numbers merely mentioning SBI/HDFC/ICICI/Airtel/Jio/PhonePe/RBI/Income Tax NOT flagged | Passed |
| `ScamRulesEngineTest` | English, Hindi (Devanagari, including QR/cashback PIN trap), and Hinglish rules: OTP/PIN harvest, Bank KYC block, UPI collect/QR refund, electricity/SIM cut, digital arrest, APK/AnyDesk lure, lottery/KBC, fake jobs, loans, investments, fake payment credit, urgency, spam, benign hard-negatives | Passed |
| `LinkAnalyzerTest` | Punycode (`xn--`), Indian bank lookalikes, direct IP URLs, APK download links, shorteners, HTTPS-never-proves-safety note, SSRF guard blocking loopback/RFC1918/link-local/CGNAT/ULA/localhost/`.local`, `.example`/`.test` extraction | Passed |
| `HybridDetectionAndMlTest` | Bundled `scam_classifier.tflite` (`TFL3` header validation); genuine TRAI header (`AD-SBIINB-S`) never skips content/link checks; ML classifier English spam vs ham separation; `FraudIntelligenceEngine` cross-linking without double counting | Passed |
| `SmsLabAndProcessorTest` (4 tests) | Verifies ≥40 synthetic SMS Lab samples (44 total) use strictly made-up numbers (`900001xxxx`) and `.example`/`.test` domains; runs **all 44/44 SMS Lab samples** through the real `HybridDetectionEngine` without hard-coded verdicts (**44/44 matched expected verdicts**); verifies `SmsProtectionStatus` active/inactive diagnostics; verifies normal personal chats mentioning banks/telecom score `LOW_RISK` | Passed |
| `ShizukuAndLocalizationTest` (3 tests) | `ShizukuBridge.parseAdvancedOutputs` CPU spike + AppOps camera/mic/location parsing & system-package exclusion; static assertion that `ShizukuBridge.kt` uses `UserServiceArgs` + `IAegisesShizukuService` with **zero** reflection calls to `newProcess`; 100% key parity and matching format placeholders (`%1$s`/`%1$d`) between `values/strings.xml` and `values-hi/strings.xml` | Passed |
| `SafeApkAndDnsParserTest` | Static APK Zip-Slip path traversal block (`../../system/evil.so`), >150 MB size limit block, mining native lib detection (`libxmrig_worker.so`), DNS QNAME wire parser, TLS ClientHello SNI parser, mining-pool suspicious-evidence flagging | Passed |
| `OfflineAssistantAndViewModelTest` | Rule-based offline assistant EN/HI/Hinglish routing & explicit non-AI notice; `HistoryViewModel` verdict filtering and offline `ConnectivityObserver` flow state | Passed |

## 2. On-Device Instrumented Tests (`emulator-5554`, `am instrument`)

**Result:** **9 / 9 PASSED in 21.607s**

| Test | Verification Target | Status |
|---|---|---|
| `AegisesDatabaseTest#keystorePassphraseManagerWrapsAndUnwrapsConsistently` | Real Android Keystore AES-256-GCM wrapping & unwrapping of 32-byte DB key | Passed |
| `AegisesDatabaseTest#encryptedSqlCipherDatabaseOpensWritesAndReads` | Real native SQLCipher `4.22.0` encrypted Room DB create, insert, query, delete | Passed |
| `AegisesDatabaseTest#roomMigration1To2PreservesExistingScanRecordsWithoutDataLoss` | Creates genuine v1 SQLite database, inserts v1 `scan_records` row, migrates to v2 using real `AegisesDatabase.MIGRATION_1_2` (no destructive fallback), verifies v1 row survives with `isSimulated = false` | Passed |
| `AegisesDatabaseTest#simulatedRecordsStayExcludedFromRealQueriesAndClearSimulatedOnlyDeletesSimulated` | Verifies `observeRealOnly()` and `getRealSince()` exclude `isSimulated = true` rows, and `deleteAllSimulated()` deletes only simulated rows while preserving real history | Passed |
| `AegisesDatabaseTest#incomingSmsProcessorProcessesSimulatedSmsThroughRealEngineWithoutPollutingRealScans` | Runs `IncomingSmsProcessor` with `isSimulated = true` through real `HybridDetectionEngine` + LiteRT on device, confirms simulated save without touching `observeRealScans()` | Passed |
| `AegisesDatabaseTest#onDeviceLiteRtClassifierRunsRealTfliteInferenceOnDevice` | Real native Google AI Edge LiteRT `2.5.0` (`CompiledModel`) running `scam_classifier.tflite` on Android | Passed |
| `AegisesDatabaseTest#insertsUpdatesDeletesAndClearsScanRecordsAndTrustedSenders` | Room `ScanRecordDao` & `TrustedSenderDao` CRUD, feedback, delete-all | Passed |
| `AegisesNavigationTest#bottomNavigationSwitchesBetweenAllFiveTabs` | Jetpack Compose UI navigation across Home, Messages, Apps, History, Settings, Home | Passed |
| `AegisesNavigationTest#debugSmsLabOpensFromSettingsAndRunsSimulatedSample` | Opens Settings → SMS Lab (debug-only), taps Send on a sample, verifies simulated record is saved and cleared via `Clear simulated data` | Passed |

## 3. Android Lint (`./gradlew lintDebug`)

- **Result:** **PASSED** (`0` errors, `0` `MissingTranslation`, `0` `NewApi`, `0` `MissingPermission`).
- Total informational/warning items: `57` (non-blocking: `GradleDependency`, `UnusedResources`, `PluralsCandidate`, `NewerVersionAvailable`, `UseKtx`, `ModifierParameter`, `TypographyDashes`, `MonochromeLauncherIcon`, `OldTargetApi`).

## 4. Real Incoming SMS, SMS Lab & Hindi UI Live Emulator Verification (`emulator-5554`)

1. **Real Incoming SMS Diagnosis & Fix:**
   - Root causes identified: `POST_NOTIFICATIONS` was not requested alongside SMS permissions on Android 13+ (causing threat notifications to silently skip), `SmsManagerHelper` did not separately evaluate `RECEIVE_SMS`, `POST_NOTIFICATIONS`, `FEATURE_TELEPHONY`, and `smsAutoScanEnabled`, and no on-screen diagnostic explained why scanning/alerts were inactive (or how Android 13+ sideloaded Restricted Settings affect SMS permissions).
   - Verified live via `adb -s emulator-5554 emu sms send +919000019888 "Dear SBI customer, your YONO KYC expires today. Update at https://sbi-kyc.example"`: `SmsPassiveReceiver` → `IncomingSmsProcessor` scanned it on-device, saved it to the encrypted SQLCipher database, displayed the **`Likely scam`** badge in the real SMS inbox, and posted a live high-importance (`importance=4`) notification on `aegises_threats` (`NotificationRecord` verified in `dumpsys notification`).
2. **SMS Lab (Debug-only):**
   - Opened from **Settings → SMS Lab (Debug simulator)**, tapped **Send all (44)** on `emulator-5554`: verified **Pass: 44, Fail: 0, 44 simulated saved** running live through `IncomingSmsProcessor` + on-device LiteRT; verified side-by-side Expected/Actual badges and verified **Clear simulated data** reset simulated records to `0`.
3. **Complete Hindi Translation:**
   - Switched language to **हिन्दी (Hindi)** in Settings on `emulator-5554`: visually verified full Hindi UI across Settings, Home, status cards, diagnostics, quick actions, and all 5 bottom navigation tabs (`होम`, `संदेश`, `ऐप्स`, `इतिहास`, `सेटिंग्स`).

## 5. Offline Python Tools & Hinglish ML Evaluation

- `tools/ml/train_scam_classifier.py` + `tools/ml/hinglish_test_authored.json`:
  - Added **120 varied Hinglish test messages** (60 diverse scams + 60 normal chats including 30 mentioning Indian banks/telecoms), **explicitly labeled written for testing — NOT real-world data**, strictly excluded from training (`assert len(train_keys & authored_keys) == 0`).
  - Measured standalone ML on authored Hinglish test set: **Precision = 1.0000**, **Recall = 0.8333** (50/60 scams caught by ML alone; 10 FN covered by deterministic rules), **F1 = 0.9091**, **ROC-AUC = 0.9803**, **0 / 60 false positives** across general and bank/telecom-mention normal chats.
  - Real held-out English test set (N = 1,040): **F1 = 0.9349**, **ROC-AUC = 0.9964**. Full breakdown in `docs/ML_REPORT.md`.

## 6. What Still Needs a Physical Phone

- Real cellular carrier SMS/MMS delivery (multi-part carrier PDUs, TRAI DLT alphanumeric sender headers from Indian operators, MMS WAP Push payloads, dual-SIM subscriptions).
- Android 13+ sideloaded Restricted Settings prompt flow on OEM skins (MIUI/HyperOS, One UI, ColorOS, OxygenOS) and aggressive battery-optimization OEM killers.
- Live Shizuku Wireless Debugging authorization & real `AegisesShizukuUserService` IPC binding against an installed Shizuku daemon (`moe.shizuku.privileged.api`).
- Live third-party WhatsApp / Telegram notifications (including lock-screen hidden notification content) and real camera/gallery screenshots for ML Kit Latin + Devanagari OCR.
- Real cellular/Wi-Fi traffic through `AegisesLocalVpnService` and real Play Store vs. sideloaded installer attribution.
