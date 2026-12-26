# AEGISES On-Device ML Evaluation Report

**Date:** 2026-12-26  
**Model Artifact:** `app/src/main/assets/scam_classifier.tflite` (8,852 bytes, TFLite v3 FlatBuffer executed via Google AI Edge LiteRT)  
**Metadata & Featurizer:** `app/src/main/assets/scam_classifier_meta.json`  
**Training Script:** `tools/ml/train_scam_classifier.py`

## 1. Datasets & Licensing (Verified)

| Source | License | Synthetic? | Rows Loaded | Usage |
|---|---|---|---:|---|
| [UCI SMS Spam Collection](https://archive.ics.uci.edu/static/public/228/sms+spam+collection.zip) | CC BY 4.0 | No (real SMS) | 5574 | 80% Train / 20% Real Held-Out Test |
| [bolewara/hinglish-scam-text-dataset](https://huggingface.co/datasets/bolewara/hinglish-scam-text-dataset/resolve/main/data.json) | CC BY 4.0 | No (curated + hand-written Hinglish) | 3787 | Deduplicated against UCI; Train + Real Held-Out Test |
| [Ridham115/indian-scam-sms-synthetic-audited](https://huggingface.co/datasets/Ridham115/indian-scam-sms-synthetic-audited/resolve/main/data/synthetic_audited.csv) | CC BY 4.0 | **Yes (LLM-generated, audited)** | 1580 | **Training ONLY (strictly excluded from all real test sets)** |

- Deduplication across normalized message texts yielded **5231 unique real/hand-written messages** and **1580 unique synthetic messages**.
- Real/non-synthetic records were prioritized over synthetic records on any overlap. Zero synthetic messages appear in the real test splits.

## 2. Feature Pipeline & Architecture

- **Input normalization:** lowercase ASCII, preserve Devanagari (`U+0900..U+097F`), mask URLs (`__url__`), Indian currency (`__curr__`), phone numbers (`__phone__`), and 3–8 digit numbers (`__num__`).
- **Hashing vectorizer:** Deterministic UTF-8 FNV-1a 32-bit hashing into `2,048` float32 features covering word unigrams, word bigrams, and character 3–4 grams, weighted by training IDF and L2-normalized. Identical preprocessing is implemented in Kotlin (`TextFeatureExtractor.kt`).
- **Classifier:** L2-regularized Logistic Regression (`C=3.0`, class-balanced, synthetic sample weight `0.75`), exported directly as a 2-op TFLite v3 graph (`FULLY_CONNECTED` → `LOGISTIC`) for Google AI Edge LiteRT (`CompiledModel`).

## 3. Measured Metrics by Language

### Real Held-Out Test Splits (Zero Synthetic Leakage)

| Language | Split Type | Test N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC |
|---|---|---:|---:|---:|---:|---:|
| **English** | Real held-out (UCI + curated) | 1040 (132 / 908) | **0.9457** | **0.9242** | **0.9349** | **0.9964** |
| **Hinglish** | Real/hand-written held-out | 12 (5 / 7) | **1.0000** | **1.0000** | **1.0000** | **1.0** |
| **Hindi (Devanagari)** | Real held-out | **0** | N/A | N/A | N/A | N/A |

### Synthetic-Only Sanity Check (NOT Real-World Accuracy)

| Language | Split Type | Val N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC |
|---|---|---:|---:|---:|---:|---:|
| Hindi (Devanagari) | **Synthetic audited hold-out ONLY** | 43 (23 / 20) | 0.75 | 0.913 | 0.8235 | 0.9196 |

## 4. Honest Assessment & Rule-Override Policy

1. **English:** Strong real-world held-out performance (N=1040). Safe to contribute meaningfully alongside deterministic rules.
2. **Hinglish:** Held-out test sample size is small (N=12). Metrics are encouraging, but variance is high due to small real sample count; therefore Hinglish detection relies heavily on AEGISES's deterministic Indian scam rules (KYC, UPI, electricity cut, loan, lottery, job, TRAI header mismatch) with ML acting as a calibrated corroborating signal.
3. **Hindi (Devanagari):** No public, openly licensed real-world Hindi Devanagari SMS scam test corpus was available at build time. The synthetic-only validation score above **does not represent real-world accuracy**. Consequently, AEGISES explicitly caps ML influence on Devanagari messages and relies primarily on deterministic Hindi scam rules, sender-header validation, and link analysis.
4. **Strong Evidence Overrides ML:** Across all languages, deterministic high-confidence evidence (e.g., personal 10-digit number impersonating SBI/HDFC/RBI/UIDAI, lookalike/Punycode bank domain, explicit OTP/PIN harvesting + urgency, APK link) overrides a low ML probability, and genuine TRAI headers NEVER bypass content checks.
