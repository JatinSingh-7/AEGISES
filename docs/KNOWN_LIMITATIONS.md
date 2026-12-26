# AEGISES Known Limitations & Platform Constraints

## 1. Google Play Store Permission & Policy Restrictions
- **Google Play Store Listing Scraping Prohibited:** Verified against `https://play.google.com/robots.txt` on `2026-12-26` (disallows `/store/apps/datasafety*`, `/store/xhr`, `/apps`) and Google Play Terms of Service. AEGISES therefore does **not** scrape Play Store listings; instead, `tools/play_baseline/build_permission_baseline.py` builds our own hand-curated category permission baseline (`app/src/main/assets/play_permission_baseline.json`), explicitly labeled in the UI as **AEGISES Curated Category Profiles (2026-12-26)**.
- **Play Store Distribution Restrictions for Sensitive Permissions:** Publishing an app to Google Play that requests `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `QUERY_ALL_PACKAGES`, `PACKAGE_USAGE_STATS`, or `BIND_VPN_SERVICE` requires Google Play policy declaration & review (for example, `SMS` permissions are restricted to apps declared as the user's **Default SMS handler**, and `QUERY_ALL_PACKAGES` is restricted to security/antivirus apps with prominent disclosure). For personal sideloading, F-Droid, or enterprise distribution, these permissions work directly after user consent.

## 2. Android Platform & Hardware Limits
- **Notification Hidden Content (Android 15+ OTP Redaction & Lock-Screen Privacy):** Android intentionally redacts sensitive OTP notifications and lock-screen private notification text from `NotificationListenerService`. AEGISES detects these hidden placeholders gracefully rather than misclassifying them as safe, and advises manual paste or screenshot OCR.
- **Local VPN DNS-Only Mode:** To avoid breaking TLS certificate pinning in Indian banking/UPI apps and to strictly uphold our no-decryption privacy guarantee, `AegisesLocalVpnService` routes only DNS queries (`10.215.173.2/32`) through TUN. Apps that bypass system DNS via hardcoded DoH/DoT or direct IP connections will not have their domains logged by the local DNS VPN.
- **Shizuku Availability:** Advanced CPU (`dumpsys cpuinfo`) and sensor AppOps (`dumpsys appops`) checks require the user to install and start the third-party Shizuku service via Wireless Debugging or ADB. If Shizuku stops after a device reboot, AEGISES detects the dead binder and falls back gracefully to Basic mode.
- **MMS Media Attachments:** As a Default SMS app, `MmsDeliverReceiver` receives `WAP_PUSH_DELIVER`, parses readable PDU metadata, notifies the user, and logs an inbox notice so MMS alerts are never silently dropped, but full carrier MMSC APN binary MMS media download/rendering is not implemented and requires physical carrier SIM testing.

## 3. Machine Learning Dataset Limitations
- **Hindi (Devanagari) Real Test Data:** As documented in `docs/ML_REPORT.md`, no large publicly licensed (CC BY / MIT) real-world Hindi Devanagari SMS scam test corpus was available. Synthetic audited data (`Ridham115/indian-scam-sms-synthetic-audited`, CC BY 4.0) was used strictly for training and **excluded from real test sets**. Consequently, AEGISES caps ML weight for Devanagari (`0.20`) and relies primarily on deterministic Hindi rules, TRAI sender validation, and link analysis.
- **Hinglish Test Sample Size:** The held-out real/hand-written Hinglish test split contains `N = 12` samples (`bolewara/hinglish-scam-text-dataset`), which has high statistical variance; deterministic Indian scam rules therefore remain primary for Hinglish.

## 4. What Requires a Physical Phone to Fully Verify
- Real carrier cellular SMS/MMS delivery (`SMS_DELIVER` over GSM/LTE radio, multipart regional Unicode SMS from Indian DLT headers, and carrier MMSC MMS).
- Live third-party WhatsApp / UPI app notifications arriving on a logged-in personal device.
- Wireless Debugging Shizuku pairing + real `dumpsys appops` / `dumpsys cpuinfo` telemetry across real apps.
- Real Play Store vs. sideloaded installer attribution (`com.android.vending` vs. OEM stores) across everyday Indian banking/UPI apps.
