# AEGISES — Design System (Derived from Stitch Project `7768533138439986218`)

Source Stitch Canvas: https://stitch.google.com/projects/7768533138439986218

## Overview
AEGISES is a calm, grounded, human-crafted Android security product built for everyday smartphone users in India. It prioritizes clarity under stress: when someone receives a suspicious KYC SMS, a fake UPI payment request, or a sideloaded APK warning, the app speaks in plain language, pairs every semantic color with a crisp Material icon and a clear text label, and presents one obvious next action.

- **Primary experience:** Deep graphite-and-navy dark theme engineered for low glare and high legibility, paired with a matching light theme for daytime outdoor readability.
- **Typeface:** Single clean sans-serif family across the entire app (Instrument Sans bundled / system sans-serif fallback) with `tnum` (`tabular-nums`) for risk scores, timestamps, and phone numbers.
- **Touch targets:** Minimum `48dp` height/width on all buttons, list rows, filter chips, and bottom navigation items.
- **Strictly avoided:** Purple gradients, neon glows, glassmorphism (`backdrop-blur`), emoji icons, grids of identical KPI cards, huge hero headings, robot/AI mascots, and marketing filler.

## Color Tokens

### Dark Theme (Graphite & Navy)
- `primary`: `#89D3D1` | `onPrimary`: `#003736` | `primaryContainer`: `#2B7A78` | `onPrimaryContainer`: `#BEFFFC`
- `secondary`: `#B1CADE` | `onSecondary`: `#1A3343` | `secondaryContainer`: `#31495B` | `onSecondaryContainer`: `#9FB8CD`
- `tertiary`: `#FFB694` | `onTertiary`: `#522309` | `tertiaryContainer`: `#9E5F41` | `onTertiaryContainer`: `#FFF0EB`
- `error` (Critical): `#FFB4AB` | `onError`: `#690004` | `errorContainer`: `#930009` | `onErrorContainer`: `#FFDAD5`
- `warning` (Amber): `#FFB77D` | `onWarning`: `#4D2600` | `warningContainer`: `#6E3900` | `onWarningContainer`: `#FFDCC3`
- `verified` (Green): `#79DB8D` | `onVerified`: `#003916` | `verifiedContainer`: `#005323` | `onVerifiedContainer`: `#95F8A7`
- `background` / `surface`: `#0E141D` | `onSurface`: `#DDE2F0`
- `surfaceContainerLowest`: `#080E18`
- `surfaceContainerLow`: `#161C26`
- `surfaceContainer`: `#1A202A`
- `surfaceContainerHigh`: `#242A34`
- `surfaceContainerHighest`: `#2F3540`
- `onSurfaceVariant`: `#BEC9C7` | `outline`: `#889392` | `outlineVariant`: `#3F4948`

### Light Theme
- `primary`: `#00615F` | `onPrimary`: `#FFFFFF` | `primaryContainer`: `#2B7A78` | `onPrimaryContainer`: `#BEFFFC`
- `secondary`: `#496173` | `onSecondary`: `#FFFFFF` | `secondaryContainer`: `#CCE6FB` | `onSecondaryContainer`: `#4F6779`
- `tertiary`: `#81472B` | `onTertiary`: `#FFFFFF` | `tertiaryContainer`: `#9E5F41` | `onTertiaryContainer`: `#FFF0EB`
- `error` (Critical): `#BA1A1A` | `onError`: `#FFFFFF` | `errorContainer`: `#FFDAD5` | `onErrorContainer`: `#930009`
- `warning` (Amber): `#904D00` | `onWarning`: `#FFFFFF` | `warningContainer`: `#FFDCC3` | `onWarningContainer`: `#2F1500`
- `verified` (Green): `#006D30` | `onVerified`: `#FFFFFF` | `verifiedContainer`: `#95F8A7` | `onVerifiedContainer`: `#00210A`
- `background` / `surface`: `#F9F9FF` | `onSurface`: `#161C26`
- `surfaceContainerLowest`: `#FFFFFF`
- `surfaceContainerLow`: `#F0F3FF`
- `surfaceContainer`: `#E8EEFC`
- `surfaceContainerHigh`: `#E3E8F6`
- `surfaceContainerHighest`: `#DDE2F0`
- `onSurfaceVariant`: `#3F4948` | `outline`: `#6F7978` | `outlineVariant`: `#BEC9C7`

## Typography Scale
- `displaySmall`: 32sp / Bold / 38sp lh / -0.5sp ls (risk score readout only)
- `headlineLarge`: 26sp / SemiBold / 32sp lh
- `headlineMedium`: 22sp / SemiBold / 28sp lh
- `titleLarge`: 18sp / SemiBold / 24sp lh
- `titleMedium`: 16sp / SemiBold / 22sp lh
- `titleSmall`: 14sp / SemiBold / 20sp lh
- `bodyLarge`: 16sp / Normal / 24sp lh
- `bodyMedium`: 14sp / Normal / 20sp lh
- `bodySmall`: 12sp / Normal / 16sp lh
- `labelLarge`: 14sp / SemiBold / 20sp lh
- `labelMedium`: 12sp / SemiBold / 16sp lh
- `labelSmall`: 12sp / SemiBold / 14sp lh

## Spacing, Shape & Motion
- Page horizontal margin: `16dp`; spacing scale: `4 / 8 / 12 / 16 / 24 / 32 dp`.
- Shapes: `sm = 4dp`, `default = 8dp`, `md = 12dp`, `lg = 16dp`, `xl = 24dp`, `full = 50%`.
- Motion: `120ms` state changes, `220ms` surface enter, `150ms` exit; respect system reduced motion (`ANIMATOR_DURATION_SCALE == 0f`).
- Navigation: Persistent 5-destination bottom navigation bar: **Home**, **Messages**, **Apps**, **History**, **Settings**.
- Required states on every screen: **Loading**, **Empty**, **Error**, **Offline**, **Permission Denied**.
