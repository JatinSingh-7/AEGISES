# AEGISES On-Device ML Evaluation Report

**Date:** 2026-12-26  
**Model Artifact:** `app/src/main/assets/scam_classifier.tflite` (8,852 bytes, TFLite v3 FlatBuffer executed via Google AI Edge LiteRT)  
**Metadata & Featurizer:** `app/src/main/assets/scam_classifier_meta.json`  
**Training Script:** `tools/ml/train_scam_classifier.py`  
**Authored Hinglish Evaluation Set (NOT real-world data):** `tools/ml/hinglish_test_authored.json` (120 messages, strictly excluded from training)

## 1. Datasets & Licensing (Verified)

| Source | License | Synthetic / Authored? | Rows Loaded | Usage |
|---|---|---|---:|---|
| [UCI SMS Spam Collection](https://archive.ics.uci.edu/static/public/228/sms+spam+collection.zip) | CC BY 4.0 | No (real SMS) | 5574 | 80% Train / 20% Real Held-Out Test |
| [bolewara/hinglish-scam-text-dataset](https://huggingface.co/datasets/bolewara/hinglish-scam-text-dataset/resolve/main/data.json) | CC BY 4.0 | No (curated + hand-written Hinglish) | 3787 | Deduplicated against UCI; Train + Real Held-Out Test |
| [Ridham115/indian-scam-sms-synthetic-audited](https://huggingface.co/datasets/Ridham115/indian-scam-sms-synthetic-audited/resolve/main/data/synthetic_audited.csv) | CC BY 4.0 | **Yes (LLM-generated, audited)** | 1580 | **Training ONLY (strictly excluded from all real test sets)** |
| `tools/ml/hinglish_test_authored.json` | Project-authored | **Yes — Written for testing, NOT real-world data** | 120 | **Held-out Hinglish evaluation ONLY (0 rows in training; asserted)** |

- Deduplication across normalized message texts yielded **5231 unique real/hand-written messages** and **1580 unique synthetic messages**.
- Real/non-synthetic records were prioritized over synthetic records on any overlap. Zero synthetic messages appear in the real test splits, and zero rows from `hinglish_test_authored.json` appear in training (`assert len(train_keys & authored_keys) == 0`).

## 2. Feature Pipeline & Architecture

- **Input normalization:** lowercase ASCII, preserve Devanagari (`U+0900..U+097F`), mask URLs (`__url__`), Indian currency (`__curr__`), phone numbers (`__phone__`), and 3–8 digit numbers (`__num__`).
- **Hashing vectorizer:** Deterministic UTF-8 FNV-1a 32-bit hashing into `2,048` float32 features covering word unigrams, word bigrams, and character 3–4 grams, weighted by training IDF and L2-normalized. Identical preprocessing is implemented in Kotlin (`TextFeatureExtractor.kt`).
- **Classifier:** L2-regularized Logistic Regression (`C=3.0`, class-balanced, synthetic sample weight `0.75`), exported directly as a 2-op TFLite v3 graph (`FULLY_CONNECTED` → `LOGISTIC`) for Google AI Edge LiteRT (`CompiledModel`).

## 3. Measured Metrics by Language

### A. Real Held-Out Test Splits (Zero Synthetic Leakage)

| Language | Split Type | Test N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC |
|---|---|---:|---:|---:|---:|---:|
| **English** | Real held-out (UCI + curated) | 1040 (132 / 908) | **0.9457** | **0.9242** | **0.9349** | **0.9964** |
| **Hinglish** | Real/hand-written held-out (`bolewara`) | 12 (5 / 7) | **1.0000** | **1.0000** | **1.0000** | **1.0** |
| **Hindi (Devanagari)** | Real held-out | **0** | N/A | N/A | N/A | N/A |

### B. Authored Hinglish Stress Test (Written for Testing — NOT Real-World Data)

> **Important provenance disclosure:** The 120 Hinglish messages in `tools/ml/hinglish_test_authored.json` were **written specifically for testing, not collected from real-world SMS logs**. They are strictly excluded from training (`0` overlap) and include 60 diverse Indian scams (KYC, OTP, UPI refund, electricity disconnect, KBC/lottery, fake jobs, loans, investments, digital arrest, APK lures, delivery/bank/family impersonation) and 60 normal everyday Hinglish chats (30 general chats + 30 normal chats mentioning SBI, HDFC, ICICI, Airtel, Jio, Paytm, PhonePe, UPI, or bills).

| Evaluation Slice | Provenance | N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC | Confusion (TN / FP / FN / TP) |
|---|---|---:|---:|---:|---:|---:|---|
| **Authored Hinglish (All 120)** | **Written for testing (NOT real-world)** | 120 (60 / 60) | **1.0000** | **0.8333** | **0.9091** | **0.9803** | TN=60, FP=0, FN=10, TP=50 |
| Normal Hinglish chats (general) | Written for testing (negatives only) | 30 (0 / 30) | — | — | — | — | False positives: **0 / 30** |
| Normal Hinglish chats mentioning banks/telecom | Written for testing (negatives only) | 30 (0 / 30) | — | — | — | — | False positives: **0 / 30** |

### C. Synthetic-Only Sanity Check (NOT Real-World Accuracy)

| Language | Split Type | Val N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC |
|---|---|---:|---:|---:|---:|---:|
| Hindi (Devanagari) | **Synthetic audited hold-out ONLY** | 43 (23 / 20) | 0.75 | 0.913 | 0.8235 | 0.9196 |

## 4. Honest Assessment & Rule-Override Policy

1. **English:** Strong real-world held-out performance (N=1040). Safe to contribute meaningfully alongside deterministic rules.
2. **Hinglish:** The real held-out `bolewara` slice is small (N=12), so we added an independent 120-message authored Hinglish test set (`tools/ml/hinglish_test_authored.json`, **written for testing, not real-world data**) kept completely out of training. On this 120-message set, standalone ML achieved **1.0000 precision** (0/60 false positives across general chats and bank/telecom-mention chats) and **0.8333 recall** (50/60 scams detected; 10/60 ML false negatives, especially conversational Indian scams like digital arrest, family emergencies, and APK lures). That recall gap confirms why AEGISES's `HybridDetectionEngine` pairs ML with deterministic Indian scam rules, link analysis, and TRAI sender-header checks (requiring **both** organisation impersonation **and** a risky request before flagging personal-number bank/telecom mentions).
3. **Hindi (Devanagari):** No public, openly licensed real-world Hindi Devanagari SMS scam test corpus was available at build time. The synthetic-only validation score above **does not represent real-world accuracy**. Consequently, AEGISES explicitly caps ML influence on Devanagari messages and relies primarily on deterministic Hindi scam rules, sender-header validation, and link analysis.
4. **Strong Evidence Overrides ML:** Across all languages, deterministic high-confidence evidence (e.g., personal 10-digit number impersonating SBI/HDFC/RBI/UIDAI with a risky request, lookalike/Punycode bank domain, explicit OTP/PIN harvesting + urgency, APK link) overrides a low ML probability, and genuine TRAI headers NEVER bypass content checks.
