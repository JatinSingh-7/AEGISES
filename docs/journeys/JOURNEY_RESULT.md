# Journey: AEGISES Core Protection Flows

Device: `emulator-5554` (`Medium_Phone_API_37.0`, Android 17 / API 37, 1080×2400)  
APK: `app/build/outputs/apk/debug/app-debug.apk`

## Results

### Action: Verify the app launches on the Home screen showing AEGISES and a security status section ✅
- **Commands**:
  - `android install --device emulator-5554 --apks app/build/outputs/apk/debug/app-debug.apk`
  - `adb -s emulator-5554 shell am start -n com.aegises.app/.MainActivity`
  - `android screen capture --device emulator-5554 -o docs/journeys/01_home_dark.png`
  - `android layout --device emulator-5554 --flat`
- **Screenshot**: [01_home_dark.png](01_home_dark.png)
- **Comment**: Confirmed both visually and via layout tree. Displays AEGISES top bar, one status summary block, one primary recommended next step, list-led quick-check tools, Emergency 1930 shortcut, and 5-tab bottom navigation (`Home`, `Messages`, `Apps`, `History`, `Settings`). Visual review caught dark status bar icons on dark theme and singular verb ("1 app need review"), both subsequently fixed in code.

### Action: Tap "Paste message or SMS" on the Home screen ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 540 1161`
  - `android screen capture --device emulator-5554 -o docs/journeys/02_manual_scan.png`
- **Screenshot**: [02_manual_scan.png](02_manual_scan.png)
- **Comment**: Opened `Scan message or SMS` screen with optional sender ID field, message text field, and disabled primary action button until text is entered.

### Action: Enter a suspicious Indian KYC scam message with a personal number sender and tap "Check for scam signals" ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 540 485`
  - `adb -s emulator-5554 shell input text "+919876543210"`
  - `adb -s emulator-5554 shell input tap 540 811`
  - `adb -s emulator-5554 shell input text "Dear%sSBI%scustomer%syour%sYONO%sKYC%sexpired.%sShare%sOTP%sat%shttps://sbi-kyc-update.xyz"`
  - `adb -s emulator-5554 shell input keyevent 111`
  - `adb -s emulator-5554 shell input tap 540 1116`
- **Comment**: Executed hybrid detection engine (rules + TRAI sender parser + link analyzer + on-device LiteRT ML classifier) and persisted scan record to encrypted Room SQLCipher database.

### Action: Verify the Threat analysis screen displays "Likely scam", a high risk score, and plain-language reasons ✅
- **Commands**:
  - `android screen capture --device emulator-5554 -o docs/journeys/03_threat_result_dark.png`
  - `adb -s emulator-5554 shell input swipe 540 1900 540 500 500`
  - `android screen capture --device emulator-5554 -o docs/journeys/03b_threat_result_actions.png`
- **Screenshot**: [03_threat_result_dark.png](03_threat_result_dark.png)
- **Comment**: Confirmed `100 / 100` score, `Likely scam` badge (shield-X icon + text), and plain-language reasons: OTP/PIN harvest, Bank KYC suspension lure, personal mobile number impersonating SBI, lookalike domain `sbi-kyc-update.xyz` vs `sbi.co.in`, `.xyz` TLD, and strong-evidence ML override.

### Action: Open Emergency Help (1930) and verify 1930 helpline and cybercrime.gov.in options are shown ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 540 1856`
  - `android screen capture --device emulator-5554 -o docs/journeys/04_emergency_1930.png`
- **Screenshot**: [04_emergency_1930.png](04_emergency_1930.png)
- **Comment**: Verified Golden Hour notice, `Call 1930 National Cybercrime Helpline` button, `Report on cybercrime.gov.in` button, post-payment/OTP steps, and post-click/APK steps. Visual review improved button border contrast inside `errorContainer`.

### Action: Tap the "Messages" bottom navigation tab and verify graceful permission-denied state ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 320 2232`
  - `android screen capture --device emulator-5554 -o docs/journeys/05_messages.png`
- **Screenshot**: [05_messages.png](05_messages.png)
- **Comment**: Verified manual scanners (Paste / OCR / Link), Default SMS protection card (`Set as Default SMS app`), and plain-language `SMS permission not granted` card with both `Allow SMS access` and `Paste manually` fallback.

### Action: Tap the "Apps" bottom navigation tab and verify installed apps audit list and "Scan APK" button ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 540 2232`
  - `android screen capture --device emulator-5554 -o docs/journeys/06_apps.png`
- **Screenshot**: [06_apps.png](06_apps.png)
- **Comment**: Verified real installed app audit, `Baseline: AEGISES Curated Category Profiles (2026-12-26)`, `Scan APK`, `Behaviour`, `Permission history over time`, system-app toggle, and filter chips. Visual review caught "Spam" label on low-caution apps and updated app badge copy to "Caution".

### Action: Tap the "History" bottom navigation tab and verify the scanned KYC scam appears in encrypted history ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 760 2232`
  - `android screen capture --device emulator-5554 -o docs/journeys/07_history.png`
- **Screenshot**: [07_history.png](07_history.png)
- **Comment**: Verified `+919876543210` (`Likely scam • 100`) persisted in encrypted Room DB with `Weekly report`, `Clear`, individual delete icon, and verdict filter chips.

### Action: Tap the "Settings" bottom navigation tab and test Light theme toggle ✅
- **Commands**:
  - `adb -s emulator-5554 shell input tap 980 2232`
  - `android screen capture --device emulator-5554 -o docs/journeys/08_settings.png`
  - `adb -s emulator-5554 shell input tap 348 813`
  - `adb -s emulator-5554 shell input tap 100 2232`
  - `android screen capture --device emulator-5554 -o docs/journeys/09_home_light.png`
- **Screenshots**: [08_settings.png](08_settings.png), [09_home_light.png](09_home_light.png)
- **Comment**: Verified English / हिन्दी (Hindi) chips, Dark / Light / System chips, Automatic SMS toggle, Default SMS app button, Notification listener toggle, per-app toggles (WhatsApp, WhatsApp Business, Telegram, etc.), and live Light theme rendering on Home showing the newly detected `1 high-risk scam alert`.
