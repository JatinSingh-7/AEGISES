# AEGISES Architecture

## Overview
AEGISES is an offline-first, single-module Android security application built in **Kotlin** with **Jetpack Compose (Material 3)**, **MVVM + Clean Architecture**, **Hilt**, **Coroutines & Flow**, **Room encrypted with SQLCipher**, **DataStore**, **WorkManager**, **ML Kit OCR (Latin + Devanagari)**, and **Google AI Edge LiteRT**. There is **no backend server**.

## Layer Breakdown

```
com.aegises.app
├── core/
│   ├── designsystem/       # Material 3 Dark (graphite/navy) & Light tokens, typography, shapes, spacing, motion, reusable state views
│   ├── security/           # KeystorePassphraseManager (AES-256-GCM wrapping SQLCipher key), NetworkDisclosurePolicy
│   └── util/               # LocaleHelper (EN/HI runtime locales), ConnectivityObserver
├── domain/
│   ├── model/              # Pure Kotlin domain models (ThreatVerdict, SenderHeaderAnalysis, LinkAnalysis, AppAuditReport, ApkScanReport, FraudCluster, etc.)
│   └── engine/             # Pure deterministic & on-device ML engines:
│                           #   IndianSenderHeaderParser, ScamRulesEngine, LinkAnalyzer,
│                           #   TextFeatureExtractor, OnDeviceMlClassifier (LiteRT),
│                           #   HybridDetectionEngine, FraudIntelligenceEngine,
│                           #   AppScannerEngine, SafeApkAnalyzer, OfflineAssistantEngine
├── data/
│   ├── local/              # AegisesDatabase (Room + SQLCipher), Entities, DAOs, SettingsDataStore
│   └── repository/         # AegisesRepository (privacy-minimized storage, permission history diffing, weekly reports, delete-all)
├── service/
│   ├── sms/                # Default SMS App suite: SmsDeliverReceiver, MmsDeliverReceiver, ComposeSmsActivity, HeadlessSmsSendService, SmsPassiveReceiver, SmsManagerHelper
│   ├── notification/       # AegisesNotificationListener (per-app allowlist + hidden content handling), NotificationHelper
│   ├── ocr/                # ScreenshotOcrEngine (ML Kit Latin + Devanagari merged on-device)
│   └── advanced/           # AegisesLocalVpnService (DNS-only TUN, zero decryption), DnsAndSniParser, ShizukuBridge, BehaviourCollector + BehaviourMonitorWorker
├── di/                     # Hilt AppModule
└── ui/                     # Feature-organized MVVM screens & ViewModels:
                            #   home/, messages/, apps/, history/, assistant/, settings/, navigation/
```

## Detection Pipeline & Safety Invariants
1. **Indian TRAI Header Parser:** Parses `XX-YYYYYY` and `XX-YYYYYY-{P,S,T,G}`, matches against a registry of Indian banks, UPI apps, utilities, telecoms, and government departments, flags personal mobile numbers impersonating institutions, and flags `-P` promotional senders issuing urgent KYC/block alerts. **A genuine header never skips content or link checks.**
2. **Multilingual Rules Engine:** Deterministic patterns covering English, Hindi (Devanagari), and Hinglish across OTP/PIN harvesting, KYC/PAN/Aadhaar blocks, UPI collect/QR refund traps, electricity/SIM shutdowns, digital arrest/police/customs impersonation, APK/AnyDesk lures, KBC/lottery, fake part-time jobs, instant loans, guaranteed-return investments, fake payment credits, urgency pressure, and spam.
3. **Link Analyzer (0–100):** Offline detection of Punycode (`xn--`), homoglyphs, Levenshtein typosquatting and brand lookalikes against Indian banking/gov domains, raw IP URLs, shorteners, high-abuse TLDs, `@` tricks, and direct `.apk` links. Optional opt-in live inspection manually follows up to 5 redirects while blocking loopback, RFC1918, link-local/metadata (`169.254.0.0/16`), CGNAT (`100.64.0.0/10`), and IPv6 ULA (`fc00::/7`) SSRF targets, and inspects X.509 certificate details. **HTTPS alone never marks a link safe.**
4. **On-Device ML (`scam_classifier.tflite`):** Trained in `tools/ml/` on CC BY 4.0 datasets with zero synthetic leakage in real test splits, executed via Google AI Edge LiteRT (`CompiledModel`) using identical FNV-1a 2048-dim TF-IDF features. Strong deterministic evidence always overrides ML; Hindi ML weight is explicitly capped per `docs/ML_REPORT.md`.
5. **Fraud Intelligence:** Cross-links shared domains, phone numbers, sender IDs, and suspicious apps across Messages, Links, Local VPN lookups, and Installed Apps using deduplicated unique scan IDs and peak (`MAX`) scoring so alerts are **never double counted**.
6. **App & Safe APK Auditing:** Audits all installed apps against AEGISES's hand-curated category permission baseline (`play_permission_baseline.json`) without ever calling an app malicious solely from permissions. User-picked APKs are inspected statically (never executed) with 150 MB size cap, ZIP bomb guards (10,000 entries, 300 MB uncompressed, 100:1 ratio), and Zip-Slip path traversal rejection.
