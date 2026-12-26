# AEGISES

**AEGISES** is an on-device Android security application designed for everyday smartphone users in India. It detects and explains scam messages (English, Hindi Devanagari, and Hinglish), phishing links, sender impersonation, risky installed apps, and suspicious APKs — completely on the phone with **no backend, accounts, ads, or analytics**.

## Key Features
1. **Security Dashboard:** One clear overall protection status, one next recommended action, quick-scan shortcuts, cross-linked fraud patterns, and recent real alerts.
2. **SMS Protection & Default SMS App:** Scans incoming SMS passively (`SMS_RECEIVED`) or operates as the user's **Default SMS App** (`RoleManager.ROLE_SMS`) with a full inbox, conversations, multipart send, incoming `SMS_DELIVER`, MMS `WAP_PUSH_DELIVER`, quick-response `HeadlessSmsSendService`, and `ComposeSmsActivity` so no message is ever lost.
3. **Notification Protection:** `NotificationListenerService` with per-app toggles (including WhatsApp, WhatsApp Business, Telegram, Messages, Gmail, PhonePe, Google Pay) and explicit handling for notifications whose content Android hides.
4. **Indian TRAI Sender Header Check:** Parses `XX-YYYYYY` and `-P`, `-S`, `-T`, `-G` suffixes, matches known Indian banks/UPI/telecom/government entities, and warns when a personal 10-digit mobile number impersonates a bank or government body. A genuine header never skips content or link checks.
5. **Multilingual Scam & Spam Detection (EN / HI / Hinglish):** Hybrid engine combining deterministic Indian scam rules (OTP/PIN harvest, bank KYC block, UPI collect/QR refund, electricity/SIM cut, digital arrest, APK lures, lottery/KBC, fake jobs, loans, investments, fake credit returns, urgency) + on-device **Google AI Edge LiteRT** classifier (`scam_classifier.tflite`). Strong evidence always overrides ML.
6. **Screenshot OCR Scan:** On-device ML Kit OCR supporting both Latin and Devanagari scripts with an editable text review step before scanning.
7. **Link Checker (0–100):** Offline Punycode/homoglyph, Levenshtein typosquatting against Indian banking/government domains, raw IP URLs, shorteners, high-abuse TLDs, and direct `.apk` checks. Optional opt-in live redirect follower (with strict SSRF protection blocking loopback, RFC1918, link-local/metadata, CGNAT, and IPv6 ULA addresses) and TLS certificate inspection. HTTPS alone never marks a link safe.
8. **Installed App Scanner & Safe APK Inspector:** Audits installed apps (permissions, SHA-256 signing cert, debug flags, installer source, targetSdk, exported components, native `.so` libraries, mining indicators) against AEGISES's hand-curated category baseline (`play_permission_baseline.json`). User-picked APKs are inspected statically (never executed) with 150 MB size, ZIP bomb, and Zip-Slip path traversal guards.
9. **Permission History & Behaviour Monitor:** Tracks granted/revoked permissions and risk score changes over time with links to Android App Settings. Basic mode checks 24h data/usage anomalies; optional **Advanced Mode** adds a no-decryption local DNS VPN (`AegisesLocalVpnService`) and Shizuku CPU/sensor AppOps checks with graceful fallback.
10. **Fraud Intelligence:** Cross-links shared domains, phone numbers, sender IDs, and apps across sources without double counting.
11. **Offline Safety Guide & Emergency 1930 Help:** Rule-based offline Q&A (clearly labeled not AI) plus one-tap **1930 National Cybercrime Helpline** dialer, `cybercrime.gov.in` link, and post-click/post-payment action checklists.
12. **Privacy, Languages & Controls:** Encrypted Room database (SQLCipher + Android Keystore AES-256-GCM wrapped key), backup exclusion, English & Hindi UI, Dark (graphite/navy) & Light themes, local feedback & trusted senders, history filters, weekly report, and full **Delete all data**.

## Tech Stack
- **Android:** Kotlin, Jetpack Compose (Material 3), MVVM + Clean Architecture, Hilt, Coroutines & Flow, Room + SQLCipher, DataStore, WorkManager, ML Kit OCR (Latin + Devanagari), Google AI Edge LiteRT (`2.5.0`), Shizuku API (`13.1.5`).
- **Offline Tools (`tools/`):**
  - `tools/ml/train_scam_classifier.py` — Trains and exports `app/src/main/assets/scam_classifier.tflite` on verified CC BY 4.0 datasets (zero synthetic data in real test splits) and generates `docs/ML_REPORT.md`.
  - `tools/play_baseline/build_permission_baseline.py` — Validates and builds `app/src/main/assets/play_permission_baseline.json` (AEGISES hand-curated category profiles, respecting Google Play `robots.txt` and ToS).

## Building & Testing
```powershell
.\gradlew.bat testDebugUnitTest lint assembleDebug
```
Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Documentation
- [Architecture](docs/ARCHITECTURE.md)
- [Design System](docs/DESIGN_SYSTEM.md)
- [Privacy & Data Minimization](docs/PRIVACY.md)
- [ML Evaluation Report](docs/ML_REPORT.md)
- [Testing & Verification Report](docs/TESTING_REPORT.md)
- [Known Limitations & Play Policy Notes](docs/KNOWN_LIMITATIONS.md)
- [Build Progress](docs/PROGRESS.md)
