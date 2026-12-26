# Play Store Category Permission Baseline Tool

## Terms of Service & `robots.txt` Compliance
Before building the permission baseline dataset, we checked Google Play's `robots.txt` (`https://play.google.com/robots.txt`, verified `2026-12-26`) and Google Play Terms of Service:
- `robots.txt` explicitly disallows `/store/apps/datasafety*`, `/store/xhr`, and `/apps`.
- Google Play's Terms of Service prohibit unauthorized automated scraping or harvesting of Play Store listings.

Accordingly, **AEGISES does not scrape Google Play listings.**

## Hand-Curated Category Profiles
Instead, `build_permission_baseline.py` deterministically validates and builds `app/src/main/assets/play_permission_baseline.json` from AEGISES's own hand-authored category permission profiles (`source: "aegises_hand_curated_category_profiles"`, `collection_date: "2026-12-26"`), covering 11 Android app categories (Banking & UPI, Messaging, Social, Utility/Tools, Finance/Lending, Shopping/Delivery, Games, Media/Photo, Navigation/Maps, Productivity/News, General) plus 18 common Indian reference apps.

In the app UI, every Play Store comparison explicitly displays the label **"AEGISES Curated Category Baseline (2026-12-26)"** and never claims to be live scraped Play Store data, and never calls an app malicious solely because of its requested permissions.
