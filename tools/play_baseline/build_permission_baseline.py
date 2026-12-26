#!/usr/bin/env python3
"""
AEGISES Play Store Category Permission Baseline Builder.

Terms & robots.txt compliance check:
- Verified against https://play.google.com/robots.txt on 2026-12-26:
  Google Play disallows automated crawling of /store/apps/datasafety*, /store/xhr, and /apps,
  and Google Play Terms of Service prohibit unauthorized automated scraping of Play listings.
- Therefore, automated scraping of Google Play listings is NOT performed.
- Instead, this script deterministically compiles and validates AEGISES's own hand-curated
  Android app-category permission profiles and reference app profiles, explicitly labeled as
  `aegises_hand_curated_category_profiles` with collection date metadata.

Output:
  app/src/main/assets/play_permission_baseline.json
"""

from __future__ import annotations

import json
from datetime import date
from pathlib import Path

COLLECTION_DATE = "2026-12-26"

BASELINE_DATA = {
    "schema_version": 1,
    "source": "aegises_hand_curated_category_profiles",
    "source_label": "AEGISES Curated Category Profiles (Hand-Built)",
    "collection_date": COLLECTION_DATE,
    "play_store_scraping_status": "disallowed_by_play_tos_and_robots_txt",
    "notes": (
        "Google Play robots.txt disallows /store/apps/datasafety*, /store/xhr, and /apps, "
        "and Google Play Terms of Service prohibit automated scraping. These permission baselines "
        "were authored by the AEGISES team based on standard Android API requirements per category "
        "and are clearly labeled as AEGISES hand-curated profiles, not scraped Play Store data."
    ),
    "categories": {
        "BANKING_UPI": {
            "display_name": "Banking & UPI",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.CAMERA",
                "android.permission.READ_PHONE_STATE",
                "android.permission.SEND_SMS",
                "android.permission.USE_BIOMETRIC",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
            ],
            "unusual_permissions": [
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.REQUEST_INSTALL_PACKAGES",
                "android.permission.RECORD_AUDIO",
                "android.permission.READ_CALL_LOG",
                "android.permission.PROCESS_OUTGOING_CALLS",
                "android.permission.QUERY_ALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 4,
        },
        "MESSAGING": {
            "display_name": "Messaging & SMS",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.READ_CONTACTS",
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.READ_SMS",
                "android.permission.SEND_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO",
            ],
            "unusual_permissions": [
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.BIND_DEVICE_ADMIN",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 6,
        },
        "SOCIAL": {
            "display_name": "Social & Communication",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO",
                "android.permission.READ_CONTACTS",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.ACCESS_COARSE_LOCATION",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CALL_LOG",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 5,
        },
        "UTILITY_TOOL": {
            "display_name": "Utility, Flashlight, Calculator & Tools",
            "expected_permissions": [
                "android.permission.VIBRATE",
                "android.permission.WAKE_LOCK",
                "android.permission.CAMERA",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CONTACTS",
                "android.permission.READ_CALL_LOG",
                "android.permission.RECORD_AUDIO",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_BACKGROUND_LOCATION",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.REQUEST_INSTALL_PACKAGES",
                "android.permission.READ_PHONE_STATE",
            ],
            "typical_dangerous_count_max": 1,
        },
        "LENDING_FINANCE": {
            "display_name": "Finance & Digital Lending",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.CAMERA",
                "android.permission.USE_BIOMETRIC",
                "android.permission.POST_NOTIFICATIONS",
            ],
            "unusual_permissions": [
                "android.permission.READ_CONTACTS",
                "android.permission.READ_CALL_LOG",
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_EXTERNAL_STORAGE",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 2,
        },
        "SHOPPING_DELIVERY": {
            "display_name": "Shopping & Delivery",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.CAMERA",
                "android.permission.POST_NOTIFICATIONS",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CONTACTS",
                "android.permission.READ_CALL_LOG",
                "android.permission.RECORD_AUDIO",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 3,
        },
        "GAMES": {
            "display_name": "Games",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.VIBRATE",
                "android.permission.POST_NOTIFICATIONS",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CONTACTS",
                "android.permission.READ_CALL_LOG",
                "android.permission.CAMERA",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 1,
        },
        "MEDIA_PHOTO": {
            "display_name": "Media, Audio & Photography",
            "expected_permissions": [
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO",
                "android.permission.READ_MEDIA_AUDIO",
                "android.permission.POST_NOTIFICATIONS",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CONTACTS",
                "android.permission.READ_CALL_LOG",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 4,
        },
        "NAVIGATION_MAPS": {
            "display_name": "Maps & Navigation",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.POST_NOTIFICATIONS",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CONTACTS",
                "android.permission.READ_CALL_LOG",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 3,
        },
        "PRODUCTIVITY_NEWS": {
            "display_name": "Productivity, Docs & News",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.CAMERA",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CALL_LOG",
                "android.permission.ACCESS_BACKGROUND_LOCATION",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 2,
        },
        "GENERAL": {
            "display_name": "General Application",
            "expected_permissions": [
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.POST_NOTIFICATIONS",
            ],
            "unusual_permissions": [
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS",
                "android.permission.SEND_SMS",
                "android.permission.READ_CALL_LOG",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.BIND_DEVICE_ADMIN",
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ],
            "typical_dangerous_count_max": 3,
        },
    },
    "reference_apps": {
        "com.phonepe.app": {"category": "BANKING_UPI", "display_name": "PhonePe"},
        "com.google.android.apps.nbu.paisa.user": {"category": "BANKING_UPI", "display_name": "Google Pay"},
        "net.one97.paytm": {"category": "BANKING_UPI", "display_name": "Paytm"},
        "in.org.npci.upiapp": {"category": "BANKING_UPI", "display_name": "BHIM"},
        "com.sbi.lotusintouch": {"category": "BANKING_UPI", "display_name": "YONO SBI"},
        "com.snapwork.hdfc": {"category": "BANKING_UPI", "display_name": "HDFC Bank"},
        "com.csam.icici.bank.imobile": {"category": "BANKING_UPI", "display_name": "iMobile Pay"},
        "com.whatsapp": {"category": "MESSAGING", "display_name": "WhatsApp"},
        "org.telegram.messenger": {"category": "MESSAGING", "display_name": "Telegram"},
        "com.google.android.apps.messaging": {"category": "MESSAGING", "display_name": "Google Messages"},
        "com.instagram.android": {"category": "SOCIAL", "display_name": "Instagram"},
        "in.amazon.mShop.android.shopping": {"category": "SHOPPING_DELIVERY", "display_name": "Amazon India"},
        "com.flipkart.android": {"category": "SHOPPING_DELIVERY", "display_name": "Flipkart"},
        "in.swiggy.android": {"category": "SHOPPING_DELIVERY", "display_name": "Swiggy"},
        "com.application.zomato": {"category": "SHOPPING_DELIVERY", "display_name": "Zomato"},
        "com.google.android.apps.maps": {"category": "NAVIGATION_MAPS", "display_name": "Google Maps"},
        "com.digilocker.android": {"category": "PRODUCTIVITY_NEWS", "display_name": "DigiLocker"},
        "in.gov.umang.negd.g2c": {"category": "PRODUCTIVITY_NEWS", "display_name": "UMANG"},
    },
}


def validate_baseline(data: dict) -> None:
    assert data["schema_version"] == 1
    assert data["source"] == "aegises_hand_curated_category_profiles"
    assert date.fromisoformat(data["collection_date"])
    assert len(data["categories"]) >= 10
    for cat_key, cat in data["categories"].items():
        overlap = set(cat["expected_permissions"]) & set(cat["unusual_permissions"])
        if overlap:
            raise ValueError(f"Category {cat_key} has overlapping expected/unusual permissions: {overlap}")
    for pkg, meta in data["reference_apps"].items():
        if meta["category"] not in data["categories"]:
            raise ValueError(f"Reference app {pkg} references unknown category {meta['category']}")


def main() -> None:
    validate_baseline(BASELINE_DATA)
    repo_root = Path(__file__).resolve().parents[2]
    out_path = repo_root / "app" / "src" / "main" / "assets" / "play_permission_baseline.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(BASELINE_DATA, indent=2, sort_keys=False) + "\n", encoding="utf-8")
    print(f"Wrote validated baseline ({len(BASELINE_DATA['categories'])} categories, "
          f"{len(BASELINE_DATA['reference_apps'])} reference apps) to {out_path}")


if __name__ == "__main__":
    main()
