# AEGISES Build Progress

Repository: `https://github.com/JatinSingh-7/AEGISES` (Private)  
Stitch Design Project: `https://stitch.google.com/projects/7768533138439986218`

## Status Tracker
- [x] Environment audit (JDK 25.0.4.1 JBR, Python 3.11.2, Android SDK 34 & 37, Android CLI v1.1.17205650, AVD `Medium_Phone_API_37.0`)
- [x] Private GitHub repository `JatinSingh-7/AEGISES` created and cloned locally
- [x] Stitch Design System (`DESIGN.md`) and 4 core screen specs created and previewed
- [x] Android CLI skills (`android-intent-security`, `android-permissions-security`) installed and official Android docs queried
- [x] Design system implemented in Jetpack Compose (Dark graphite/navy + matching Light theme, dynamic status bar icons, typography, shapes, spacing, motion, Loading/Empty/Error/Offline/Permission-Denied states)
- [x] Encrypted data layer: Room + SQLCipher (`4.22.0`) with AES-256-GCM key in Android Keystore, DataStore, WorkManager, backup exclusions, privacy minimization, delete-all
- [x] Detection engine: Indian TRAI sender header parser (`-P/-S/-T/-G`), known org registry, deterministic scam/spam rules (EN/HI/Hinglish), Link Checker (Punycode, lookalike, typosquatting, IP, shorteners, safe redirect follower with SSRF/private-IP block, TLS cert inspector)
- [x] Manual scanning: text paste, share intents (text + image), screenshot OCR (ML Kit Latin + Devanagari) with editable text
- [x] Fraud intelligence engine: cross-linking messages, links, contacted domains, and apps without double counting
- [x] SMS protection & Default SMS App (`SMS_DELIVER`, `WAP_PUSH_DELIVER`, `ComposeSmsActivity`, `HeadlessSmsSendService`, `SMS_RECEIVED`, inbox, conversations, multipart send, notifications) + `NotificationListenerService` (per-app toggles incl. WhatsApp, hidden-content handling)
- [x] On-device ML classifier: `tools/ml/` CC BY 4.0 training + evaluation (`docs/ML_REPORT.md`) + LiteRT `2.5.0` `CompiledModel` verified live on emulator
- [x] App scanner (installed apps: permissions, cert SHA-256, debug flags, installer, targetSdk, exported components, native libs, mining indicators), safe APK scanner (150 MB cap, ZIP bomb & Zip-Slip path traversal guards, never executed), hand-curated Play category baseline (`tools/play_baseline/`)
- [x] Permission history tracker (granted/revoked/risk delta over time, links to Android App Settings)
- [x] Advanced mode: no-decryption local DNS VPN (`AegisesLocalVpnService`), Shizuku `13.1.5` bridge (CPU & AppOps camera/mic/location with graceful fallback), guided setup, live status
- [x] Dashboard, Offline rule-based safety guide, Emergency 1930 help (`cybercrime.gov.in`), local feedback & trusted senders, History & weekly report, Settings (EN/HI, Dark/Light/System, privacy disclosures, delete-all)
- [x] Verification: 24/24 JVM unit tests passed, 5/5 real on-device instrumented tests passed (Keystore + SQLCipher + LiteRT + Room + 5-tab Compose Navigation), Android Lint run & NewApi/MissingPermission issues fixed, debug APK built (`app-debug.apk`), full emulator journey verified & visually reviewed
- [x] Documentation written: `README.md`, `docs/DESIGN_SYSTEM.md`, `docs/ARCHITECTURE.md`, `docs/PRIVACY.md`, `docs/ML_REPORT.md`, `docs/TESTING_REPORT.md`, `docs/KNOWN_LIMITATIONS.md`, `docs/journeys/JOURNEY_RESULT.md`
- [x] Final clean git commit & push to private GitHub repository `JatinSingh-7/AEGISES`
