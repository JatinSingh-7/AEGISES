# AEGISES Privacy & Data Minimization

## Core Privacy Commitments
1. **100% On-Device Processing:** All message scanning, TRAI header checking, OCR (ML Kit Latin + Devanagari), LiteRT ML inference, installed-app auditing, and static APK inspection run locally on your phone.
2. **No Backend, Accounts, Ads, or Analytics:** AEGISES contains no user login, no cloud sync, no ad SDKs, and no telemetry or analytics SDKs.
3. **Encrypted Local Storage:** Scan history, trusted senders, app snapshots, permission history, behaviour signals, and contacted domains are stored in a **Room database encrypted with SQLCipher**. The 32-byte random database key is wrapped using an **AES-256-GCM key stored in Android Keystore** (`KeystorePassphraseManager`).
4. **Excluded from Cloud & Device Backups:** `android:allowBackup="false"`, `res/xml/backup_rules.xml`, and `res/xml/data_extraction_rules.xml` exclude all databases, shared preferences, and app files from Google Cloud Backup and device-to-device transfers.
5. **Strict Message Data Minimization:** Scan history records store only a truncated snippet (maximum 240 characters) alongside verdict metadata and reasons. Full SMS conversations are read directly from Android's `Telephony.Sms` provider only when you grant permission and are not duplicated into a secondary unencrypted archive.

## Opt-In Network Use & Explicit Disclosures
By default, **AEGISES makes zero network requests.** Network access is used **only** for features the user explicitly turns on, with a clear disclosure shown before any packet leaves the device:
- **Live link inspection (opt-in, default OFF):** Sends a direct HEAD/TLS request from your phone to the URL you choose to inspect in order to follow redirects (blocking all local/private/metadata IP ranges against SSRF) and inspect the remote X.509 certificate. Only the chosen URL leaves your phone; no message body or user identifier is sent.
- **Rule list updates (opt-in, default OFF):** Checks for updated sender/rule definitions without sending personal data, messages, or device identifiers.
- **Advanced Mode Local VPN (opt-in, default OFF):** Captures only DNS domain lookups locally via a loopback TUN interface and forwards UDP DNS queries to `1.1.1.1:53`. No TLS interception, no root certificate installation, and no traffic decryption are ever performed.

## Permissions & Graceful Degradation
Every optional permission is requested with a plain explanation, and AEGISES remains useful even if the user declines all optional permissions (manual text paste, screenshot OCR via Android's Photo Picker, offline link checks, APK scanning via SAF, offline safety guide, and emergency 1930 help all work with zero runtime permissions).

## Delete-All Control
In **Settings → Delete all AEGISES data**, the user can permanently wipe all encrypted database tables, trusted senders, app snapshots, permission history, contacted domains, temporary APK/OCR caches, and preferences in one step.
