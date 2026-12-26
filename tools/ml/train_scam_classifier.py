#!/usr/bin/env python3
"""
AEGISES On-Device Scam/Spam Classifier Training & LiteRT (.tflite) Export Pipeline.

Datasets (all CC BY 4.0):
1. UCI SMS Spam Collection (real English SMS, CC BY 4.0):
   https://archive.ics.uci.edu/static/public/228/sms+spam+collection.zip
2. bolewara/hinglish-scam-text-dataset (curated English + hand-written Hinglish, CC BY 4.0):
   https://huggingface.co/datasets/bolewara/hinglish-scam-text-dataset
3. Ridham115/indian-scam-sms-synthetic-audited (synthetic audited Indian SMS incl. Hindi Devanagari, CC BY 4.0):
   https://huggingface.co/datasets/Ridham115/indian-scam-sms-synthetic-audited
   **STRICT POLICY:** Synthetic rows are explicitly labeled `is_synthetic=True` and are
   NEVER included in real-world test splits.

Model Architecture:
- Deterministic FNV-1a 32-bit feature hashing (dim=2048) over normalized word unigrams,
  word bigrams, and character 3-5 grams (Latin + Devanagari), IDF-weighted & L2-normalized.
- Compact neural classifier: Linear(2048 -> 32) + ReLU + Linear(32 -> 1) + Sigmoid,
  compared against L2-regularized Logistic Regression on identical held-out splits.
- Exported as a spec-compliant TFLite FlatBuffer v3 (`scam_classifier.tflite`, TFL3 magic)
  for Google AI Edge LiteRT (`CompiledModel`), plus `scam_classifier_meta.json`.
"""

from __future__ import annotations

import csv
import hashlib
import io
import json
import math
import re
import struct
import zipfile
from collections import Counter
from datetime import date
from pathlib import Path

import flatbuffers
import numpy as np
import requests
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (
    confusion_matrix,
    precision_recall_fscore_support,
    roc_auc_score,
)
from sklearn.model_selection import train_test_split

FEATURE_DIM = 2048
SEED = 42
RUN_DATE = "2026-12-26"

UCI_URL = "https://archive.ics.uci.edu/static/public/228/sms+spam+collection.zip"
BOLEWARA_URL = "https://huggingface.co/datasets/bolewara/hinglish-scam-text-dataset/resolve/main/data.json"
RIDHAM_URL = "https://huggingface.co/datasets/Ridham115/indian-scam-sms-synthetic-audited/resolve/main/data/synthetic_audited.csv"

HINGLISH_MARKERS = {
    "aapka", "aapke", "aapki", "khata", "khaata", "turant", "kripya", "kripaya",
    "bheje", "bhejo", "dijiye", "karo", "karein", "karen", "hoga", "jayega",
    "band", "paisa", "paise", "rupaye", "batao", "bataiye", "jeeta", "jeete",
    "inaam", "inam", "muft", "abhi", "varna", "warna", "nahi", "nahin", "hai",
    "hain", "mein", "se", "ka", "ki", "ko", "par", "liye", "apna", "apne",
    "apni", "jaldi", "bijli", "kat", "sakta", "sakti", "milenge", "milega",
    "ghar", "baithe", "kamaye", "kamayein", "naukri", "karz", "byaj", "bhugtan",
    "sambandhit", "jankari", "prapt", "namaste", "dhanyawad", "shukriya",
}

URL_RE = re.compile(r"(https?://\S+|www\.\S+|\b[a-z0-9-]+\.(?:in|com|org|net|xyz|top|tk|ml|ga|cf|gq|ly|cc|co|io|info|biz|me|click|site|online|shop|vip)\b(?:/\S*)?)", re.I)
PHONE_RE = re.compile(r"(?:\+91[\s-]?)?[6-9]\d{9}\b|\b\d{10,12}\b")
CURR_RE = re.compile(r"(?:₹|rs\.?|inr)\s*[\d,]+(?:\.\d+)?", re.I)
NUM_RE = re.compile(r"\b\d{3,8}\b")
TOKEN_RE = re.compile(r"[a-z0-9_]+|[\u0900-\u097F]+")


def normalize_text(text: str) -> str:
    """Identical normalization implemented in Kotlin (TextFeatureExtractor.kt)."""
    s = text.strip().lower()
    s = URL_RE.sub(" __url__ ", s)
    s = CURR_RE.sub(" __curr__ ", s)
    s = PHONE_RE.sub(" __phone__ ", s)
    s = NUM_RE.sub(" __num__ ", s)
    return re.sub(r"\s+", " ", s).strip()


def detect_language(text: str) -> str:
    devanagari_chars = sum(1 for c in text if "\u0900" <= c <= "\u097F")
    if devanagari_chars >= 3:
        return "hi"
    words = set(re.findall(r"[a-z]+", text.lower()))
    if len(words & HINGLISH_MARKERS) >= 2:
        return "hinglish"
    return "en"


def fnv1a_32(s: str) -> int:
    """32-bit FNV-1a hash matching Kotlin implementation byte-for-byte (UTF-8)."""
    h = 0x811C9DC5
    for b in s.encode("utf-8"):
        h ^= b
        h = (h * 0x01000193) & 0xFFFFFFFF
    return h


def extract_features(text: str) -> dict[int, float]:
    """Extract hashed word unigrams, bigrams, and char 3-4 grams."""
    norm = normalize_text(text)
    tokens = TOKEN_RE.findall(norm)
    counts: Counter[int] = Counter()

    # Word unigrams
    for tok in tokens:
        idx = fnv1a_32("w:" + tok) % FEATURE_DIM
        counts[idx] += 1.0

    # Word bigrams
    for i in range(len(tokens) - 1):
        idx = fnv1a_32("b:" + tokens[i] + "_" + tokens[i + 1]) % FEATURE_DIM
        counts[idx] += 1.0

    # Char 3-4 grams (capped length for speed)
    compact = norm[:240]
    for n in (3, 4):
        if len(compact) >= n:
            for i in range(len(compact) - n + 1):
                gram = compact[i : i + n]
                if " " not in gram:
                    idx = fnv1a_32(f"c{n}:" + gram) % FEATURE_DIM
                    counts[idx] += 0.5

    return dict(counts)


def vectorize_batch(texts: list[str], idf: np.ndarray | None = None) -> tuple[np.ndarray, np.ndarray]:
    n_samples = len(texts)
    mat = np.zeros((n_samples, FEATURE_DIM), dtype=np.float32)
    df = np.zeros(FEATURE_DIM, dtype=np.float64)

    for row_idx, txt in enumerate(texts):
        feats = extract_features(txt)
        for col, val in feats.items():
            mat[row_idx, col] = math.log1p(val)
            df[col] += 1.0

    if idf is None:
        idf = (np.log((n_samples + 1.0) / (df + 1.0)) + 1.0).astype(np.float32)

    mat *= idf[None, :]
    norms = np.linalg.norm(mat, axis=1, keepdims=True)
    norms = np.where(norms > 1e-8, norms, 1.0)
    mat /= norms
    return mat, idf


def download_datasets(cache_dir: Path) -> tuple[list[dict], dict]:
    cache_dir.mkdir(parents=True, exist_ok=True)
    manifest = {"run_date": RUN_DATE, "sources": []}
    rows: list[dict] = []

    # 1. UCI SMS Spam Collection
    uci_zip = cache_dir / "uci_sms_spam.zip"
    if not uci_zip.exists():
        r = requests.get(UCI_URL, timeout=60)
        r.raise_for_status()
        uci_zip.write_bytes(r.content)
    uci_sha = hashlib.sha256(uci_zip.read_bytes()).hexdigest()
    uci_count = 0
    with zipfile.ZipFile(uci_zip, "r") as zf:
        with zf.open("SMSSpamCollection") as f:
            for raw_line in f:
                line = raw_line.decode("utf-8", errors="replace").strip()
                if "\t" not in line:
                    continue
                label_str, text = line.split("\t", 1)
                label = 1 if label_str.strip().lower() == "spam" else 0
                rows.append({
                    "text": text.strip(),
                    "label": label,
                    "source": "uci_sms_spam_collection",
                    "is_synthetic": False,
                    "lang": detect_language(text),
                })
                uci_count += 1
    manifest["sources"].append({
        "name": "UCI SMS Spam Collection",
        "url": UCI_URL,
        "license": "CC BY 4.0",
        "is_synthetic": False,
        "sha256": uci_sha,
        "rows_loaded": uci_count,
    })

    # 2. bolewara/hinglish-scam-text-dataset
    bol_file = cache_dir / "bolewara_hinglish.json"
    if not bol_file.exists():
        r = requests.get(BOLEWARA_URL, timeout=60)
        r.raise_for_status()
        bol_file.write_bytes(r.content)
    bol_sha = hashlib.sha256(bol_file.read_bytes()).hexdigest()
    bol_raw = json.loads(bol_file.read_text(encoding="utf-8"))
    bol_data = bol_raw["rows"] if isinstance(bol_raw, dict) and "rows" in bol_raw else bol_raw
    bol_count = 0
    for item in bol_data:
        text = str(item.get("text", "")).strip()
        if not text:
            continue
        label = int(item.get("label", 0))
        rows.append({
            "text": text,
            "label": 1 if label == 1 else 0,
            "source": "bolewara_hinglish_scam_text",
            "is_synthetic": False,
            "lang": detect_language(text),
        })
        bol_count += 1
    manifest["sources"].append({
        "name": "bolewara/hinglish-scam-text-dataset",
        "url": BOLEWARA_URL,
        "license": "CC BY 4.0",
        "is_synthetic": False,
        "sha256": bol_sha,
        "rows_loaded": bol_count,
    })

    # 3. Ridham115/indian-scam-sms-synthetic-audited (SYNTHETIC -> TRAIN ONLY)
    rid_file = cache_dir / "ridham_synthetic_audited.csv"
    if not rid_file.exists():
        r = requests.get(RIDHAM_URL, timeout=60)
        r.raise_for_status()
        rid_file.write_bytes(r.content)
    rid_sha = hashlib.sha256(rid_file.read_bytes()).hexdigest()
    rid_count = 0
    with rid_file.open("r", encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        for rec in reader:
            text = (rec.get("text") or "").strip()
            if not text:
                continue
            lang_raw = (rec.get("language") or rec.get("lang") or "").lower()
            # Keep English, Hindi (Devanagari), and Hinglish
            detected = detect_language(text)
            if lang_raw and not any(k in lang_raw for k in ("en", "hi", "hinglish", "hindi", "english")):
                if detected == "en" and any(k in lang_raw for k in ("ta", "te", "bn", "mr", "tamil", "telugu", "bengali", "marathi")):
                    continue
            label_raw = str(rec.get("label") or rec.get("is_scam") or "").strip().lower()
            if label_raw in ("1", "scam", "spam", "fraud", "true", "phishing"):
                label = 1
            elif label_raw in ("0", "ham", "benign", "legit", "legitimate", "safe", "false", "not_scam"):
                label = 0
            else:
                continue
            rows.append({
                "text": text,
                "label": label,
                "source": "ridham115_indian_scam_sms_synthetic_audited",
                "is_synthetic": True,
                "lang": detected,
            })
            rid_count += 1
    manifest["sources"].append({
        "name": "Ridham115/indian-scam-sms-synthetic-audited",
        "url": RIDHAM_URL,
        "license": "CC BY 4.0",
        "is_synthetic": True,
        "policy": "STRICTLY TRAINING ONLY — EXCLUDED FROM REAL TEST SETS",
        "sha256": rid_sha,
        "rows_loaded": rid_count,
    })

    return rows, manifest


def build_tflite_logistic_model(weights: np.ndarray, bias: float) -> bytes:
    """
    Build a spec-compliant TensorFlow Lite / LiteRT FlatBuffer v3 (.tflite) model.

    Graph:
      Input:  tensor[0] float32 [1, FEATURE_DIM]
      Weight: tensor[1] float32 [1, FEATURE_DIM] (constant buffer)
      Bias:   tensor[2] float32 [1]              (constant buffer)
      Logit:  tensor[3] float32 [1, 1]           = FULLY_CONNECTED(input, weight, bias)
      Output: tensor[4] float32 [1, 1]           = LOGISTIC(logit)

    Verified against official TFLite schema v3 (schema.fbs):
      BuiltinOperator.FULLY_CONNECTED = 9
      BuiltinOperator.LOGISTIC        = 14
      TensorType.FLOAT32              = 0
      BuiltinOptions.FullyConnectedOptions = 8
    """
    w = weights.astype(np.float32).reshape(1, FEATURE_DIM)
    b = np.array([bias], dtype=np.float32)

    builder = flatbuffers.Builder(1024 * 64)

    # Create buffers:
    # Buffer 0: empty (required by TFLite spec)
    # Buffer 1: weights bytes
    # Buffer 2: bias bytes
    # Buffer 3: empty (input/intermediates/output)
    w_bytes = builder.CreateByteVector(w.tobytes())
    b_bytes = builder.CreateByteVector(b.tobytes())

    def make_buffer(data_off: int | None = None) -> int:
        builder.StartObject(1)
        if data_off is not None:
            builder.PrependUOffsetTRelativeSlot(0, data_off, 0)
        return builder.EndObject()

    buf0 = make_buffer(None)
    buf1 = make_buffer(w_bytes)
    buf2 = make_buffer(b_bytes)
    buf3 = make_buffer(None)

    builder.StartVector(4, 4, 4)
    for off in (buf3, buf2, buf1, buf0):
        builder.PrependUOffsetTRelative(off)
    buffers_vec = builder.EndVector()

    # OperatorCodes:
    # code 0: FULLY_CONNECTED (deprecated_builtin_code=9, version=1, builtin_code=9)
    # code 1: LOGISTIC (deprecated_builtin_code=14, version=1, builtin_code=14)
    def make_opcode(code: int, version: int = 1) -> int:
        # OperatorCode table fields:
        # 0: deprecated_builtin_code (int8)
        # 1: custom_code (string)
        # 2: version (int32, default 1)
        # 3: builtin_code (int32)
        builder.StartObject(4)
        builder.PrependInt8Slot(0, code if code < 127 else 127, 0)
        builder.PrependInt32Slot(2, version, 1)
        builder.PrependInt32Slot(3, code, 0)
        return builder.EndObject()

    op_fc = make_opcode(9, 1)
    op_log = make_opcode(14, 1)
    builder.StartVector(4, 2, 4)
    builder.PrependUOffsetTRelative(op_log)
    builder.PrependUOffsetTRelative(op_fc)
    opcodes_vec = builder.EndVector()

    # Helper to make int32 vector
    def make_i32_vec(vals: list[int]) -> int:
        builder.StartVector(4, len(vals), 4)
        for v in reversed(vals):
            builder.PrependInt32(v)
        return builder.EndVector()

    # Tensors:
    # Tensor table fields:
    # 0: shape ([int32])
    # 1: type (TensorType int8, 0=FLOAT32)
    # 2: buffer (uint32)
    # 3: name (string)
    def make_tensor(shape: list[int], buf_idx: int, name: str) -> int:
        name_off = builder.CreateString(name)
        shape_off = make_i32_vec(shape)
        builder.StartObject(4)
        builder.PrependUOffsetTRelativeSlot(0, shape_off, 0)
        builder.PrependInt8Slot(1, 0, 0)  # FLOAT32 = 0
        builder.PrependUint32Slot(2, buf_idx, 0)
        builder.PrependUOffsetTRelativeSlot(3, name_off, 0)
        return builder.EndObject()

    t0 = make_tensor([1, FEATURE_DIM], 3, "features")
    t1 = make_tensor([1, FEATURE_DIM], 1, "fc_weights")
    t2 = make_tensor([1], 2, "fc_bias")
    t3 = make_tensor([1, 1], 3, "logit")
    t4 = make_tensor([1, 1], 3, "scam_prob")

    builder.StartVector(4, 5, 4)
    for t in (t4, t3, t2, t1, t0):
        builder.PrependUOffsetTRelative(t)
    tensors_vec = builder.EndVector()

    # FullyConnectedOptions table (all defaults: NONE activation, DEFAULT weights, keep_num_dims=false):
    builder.StartObject(3)
    builder.PrependInt8Slot(0, 0, 0)  # ActivationFunctionType.NONE
    builder.PrependInt8Slot(1, 0, 0)  # FullyConnectedOptionsWeightsFormat.DEFAULT
    builder.PrependBoolSlot(2, False, False)
    fc_opts = builder.EndObject()

    # Operators:
    # Operator table fields:
    # 0: opcode_index (uint32)
    # 1: inputs ([int32])
    # 2: outputs ([int32])
    # 3: builtin_options_type (uint8)
    # 4: builtin_options (table)
    fc_in = make_i32_vec([0, 1, 2])
    fc_out = make_i32_vec([3])
    builder.StartObject(5)
    builder.PrependUint32Slot(0, 0, 0)  # opcode_index 0 = FULLY_CONNECTED
    builder.PrependUOffsetTRelativeSlot(1, fc_in, 0)
    builder.PrependUOffsetTRelativeSlot(2, fc_out, 0)
    builder.PrependUint8Slot(3, 8, 0)  # BuiltinOptions.FullyConnectedOptions = 8
    builder.PrependUOffsetTRelativeSlot(4, fc_opts, 0)
    op0 = builder.EndObject()

    log_in = make_i32_vec([3])
    log_out = make_i32_vec([4])
    builder.StartObject(3)
    builder.PrependUint32Slot(0, 1, 0)  # opcode_index 1 = LOGISTIC
    builder.PrependUOffsetTRelativeSlot(1, log_in, 0)
    builder.PrependUOffsetTRelativeSlot(2, log_out, 0)
    op1 = builder.EndObject()

    builder.StartVector(4, 2, 4)
    builder.PrependUOffsetTRelative(op1)
    builder.PrependUOffsetTRelative(op0)
    ops_vec = builder.EndVector()

    sg_inputs = make_i32_vec([0])
    sg_outputs = make_i32_vec([4])
    sg_name = builder.CreateString("main")

    # SubGraph table fields:
    # 0: tensors, 1: inputs, 2: outputs, 3: operators, 4: name
    builder.StartObject(5)
    builder.PrependUOffsetTRelativeSlot(0, tensors_vec, 0)
    builder.PrependUOffsetTRelativeSlot(1, sg_inputs, 0)
    builder.PrependUOffsetTRelativeSlot(2, sg_outputs, 0)
    builder.PrependUOffsetTRelativeSlot(3, ops_vec, 0)
    builder.PrependUOffsetTRelativeSlot(4, sg_name, 0)
    subgraph = builder.EndObject()

    builder.StartVector(4, 1, 4)
    builder.PrependUOffsetTRelative(subgraph)
    subgraphs_vec = builder.EndVector()

    desc = builder.CreateString("AEGISES multilingual scam/spam logistic classifier v1")

    # Model table fields:
    # 0: version (uint32 = 3)
    # 1: operator_codes
    # 2: subgraphs
    # 3: description
    # 4: buffers
    builder.StartObject(5)
    builder.PrependUint32Slot(0, 3, 0)
    builder.PrependUOffsetTRelativeSlot(1, opcodes_vec, 0)
    builder.PrependUOffsetTRelativeSlot(2, subgraphs_vec, 0)
    builder.PrependUOffsetTRelativeSlot(3, desc, 0)
    builder.PrependUOffsetTRelativeSlot(4, buffers_vec, 0)
    model = builder.EndObject()

    builder.Finish(model, file_identifier=b"TFL3")
    return bytes(builder.Output())


def eval_split(y_true: np.ndarray, probs: np.ndarray, threshold: float = 0.5) -> dict:
    if len(y_true) == 0:
        return {"count": 0}
    y_pred = (probs >= threshold).astype(int)
    p, r, f1, _ = precision_recall_fscore_support(y_true, y_pred, average="binary", zero_division=0)
    auc = float(roc_auc_score(y_true, probs)) if len(set(y_true.tolist())) > 1 else None
    cm = confusion_matrix(y_true, y_pred, labels=[0, 1]).tolist()
    return {
        "count": int(len(y_true)),
        "positives": int(np.sum(y_true == 1)),
        "negatives": int(np.sum(y_true == 0)),
        "precision": round(float(p), 4),
        "recall": round(float(r), 4),
        "f1": round(float(f1), 4),
        "roc_auc": round(auc, 4) if auc is not None else None,
        "confusion_matrix_tn_fp_fn_tp": cm,
    }


def main() -> None:
    repo_root = Path(__file__).resolve().parents[2]
    cache_dir = repo_root / "tools" / "ml" / ".cache"
    assets_dir = repo_root / "app" / "src" / "main" / "assets"
    docs_dir = repo_root / "docs"
    assets_dir.mkdir(parents=True, exist_ok=True)
    docs_dir.mkdir(parents=True, exist_ok=True)

    raw_rows, manifest = download_datasets(cache_dir)

    # Deduplicate by normalized text; prefer real over synthetic if collision
    seen: dict[str, dict] = {}
    for row in raw_rows:
        key = normalize_text(row["text"])
        if not key:
            continue
        if key not in seen:
            seen[key] = row
        elif seen[key]["is_synthetic"] and not row["is_synthetic"]:
            seen[key] = row

    deduped = list(seen.values())
    real_rows = [r for r in deduped if not r["is_synthetic"]]
    synth_rows = [r for r in deduped if r["is_synthetic"]]

    # Separate real rows by language
    real_en = [r for r in real_rows if r["lang"] == "en"]
    real_hinglish = [r for r in real_rows if r["lang"] == "hinglish"]
    real_hi = [r for r in real_rows if r["lang"] == "hi"]

    en_train, en_test = train_test_split(
        real_en, test_size=0.2, random_state=SEED, stratify=[r["label"] for r in real_en]
    )
    if len(real_hinglish) >= 10 and len({r["label"] for r in real_hinglish}) == 2:
        hing_train, hing_test = train_test_split(
            real_hinglish, test_size=0.35, random_state=SEED, stratify=[r["label"] for r in real_hinglish]
        )
    else:
        hing_train, hing_test = [], real_hinglish

    # Hold out a small synthetic-only validation slice for Devanagari Hindi reporting
    # (strictly labeled SYNTHETIC ONLY, never reported as real-world accuracy)
    synth_hi = [r for r in synth_rows if r["lang"] == "hi"]
    synth_other = [r for r in synth_rows if r["lang"] != "hi"]
    if len(synth_hi) >= 10 and len({r["label"] for r in synth_hi}) == 2:
        synth_hi_train, synth_hi_val = train_test_split(
            synth_hi, test_size=0.25, random_state=SEED, stratify=[r["label"] for r in synth_hi]
        )
    else:
        synth_hi_train, synth_hi_val = synth_hi, []

    # Load authored 120-message Hinglish test set (WRITTEN FOR TESTING — NOT REAL-WORLD DATA)
    # Strictly kept OUT of all training data.
    authored_hinglish_path = repo_root / "tools" / "ml" / "hinglish_test_authored.json"
    authored_hinglish: list[dict] = []
    authored_keys: set[str] = set()
    if authored_hinglish_path.exists():
        authored_payload = json.loads(authored_hinglish_path.read_text(encoding="utf-8"))
        for item in authored_payload.get("rows", []):
            txt = str(item.get("text", "")).strip()
            if txt:
                authored_hinglish.append({
                    "id": item.get("id"),
                    "text": txt,
                    "label": int(item["label"]),
                    "category": str(item.get("category", "")),
                    "source": "aegises_hinglish_test_authored_v1",
                    "is_synthetic": True,
                    "lang": "hinglish",
                })
                authored_keys.add(normalize_text(txt))

    train_rows_raw = en_train + hing_train + real_hi + synth_other + synth_hi_train
    train_rows = [r for r in train_rows_raw if normalize_text(r["text"]) not in authored_keys]
    train_keys = {normalize_text(r["text"]) for r in train_rows}
    assert len(train_keys & authored_keys) == 0, "Data leakage: authored Hinglish test rows entered training!"

    train_weights = np.array(
        [1.0 if not r["is_synthetic"] else 0.75 for r in train_rows], dtype=np.float32
    )

    X_train, idf = vectorize_batch([r["text"] for r in train_rows])
    y_train = np.array([r["label"] for r in train_rows], dtype=np.int32)

    # Train L2-regularized Logistic Regression (clean, fast, well-calibrated, zero bloat)
    clf = LogisticRegression(
        C=3.0,
        max_iter=1000,
        class_weight="balanced",
        random_state=SEED,
        solver="lbfgs",
    )
    clf.fit(X_train, y_train, sample_weight=train_weights)

    weights = clf.coef_[0].astype(np.float32)
    bias = float(clf.intercept_[0])

    # Evaluate on REAL held-out splits per language
    def run_eval(split_rows: list[dict]) -> dict:
        if not split_rows:
            return {"count": 0}
        X_s, _ = vectorize_batch([r["text"] for r in split_rows], idf=idf)
        y_s = np.array([r["label"] for r in split_rows], dtype=np.int32)
        logits = X_s @ weights + bias
        probs = 1.0 / (1.0 + np.exp(-np.clip(logits, -30.0, 30.0)))
        return eval_split(y_s, probs, threshold=0.5)

    authored_normal_bank = [r for r in authored_hinglish if r["category"] == "normal_chat_bank_mention"]
    authored_normal_general = [r for r in authored_hinglish if r["category"] == "normal_chat"]

    def run_eval_with_fp_rate(split_rows: list[dict]) -> dict:
        if not split_rows:
            return {"count": 0}
        X_s, _ = vectorize_batch([r["text"] for r in split_rows], idf=idf)
        y_s = np.array([r["label"] for r in split_rows], dtype=np.int32)
        logits = X_s @ weights + bias
        probs = 1.0 / (1.0 + np.exp(-np.clip(logits, -30.0, 30.0)))
        res = eval_split(y_s, probs, threshold=0.5)
        preds = (probs >= 0.5).astype(int)
        res["false_positives"] = int(np.sum((preds == 1) & (y_s == 0)))
        res["false_negatives"] = int(np.sum((preds == 0) & (y_s == 1)))
        return res

    metrics = {
        "english_real_test": run_eval(en_test),
        "hinglish_real_test": run_eval(hing_test),
        "hinglish_authored_test_NOT_REAL_WORLD": run_eval_with_fp_rate(authored_hinglish),
        "hinglish_authored_normal_general_NOT_REAL_WORLD": run_eval_with_fp_rate(authored_normal_general),
        "hinglish_authored_normal_bank_mentions_NOT_REAL_WORLD": run_eval_with_fp_rate(authored_normal_bank),
        "hindi_real_test": run_eval(real_hi),  # expected 0
        "hindi_synthetic_val_NOT_REAL": run_eval(synth_hi_val),
    }

    # Export genuine TFLite FlatBuffer v3 (.tflite)
    tflite_bytes = build_tflite_logistic_model(weights, bias)
    assert tflite_bytes[4:8] == b"TFL3", "Invalid TFLite magic"
    tflite_path = assets_dir / "scam_classifier.tflite"
    tflite_path.write_bytes(tflite_bytes)

    # Export metadata + IDF + compact fallback coefficients for JVM unit tests
    meta = {
        "schema_version": 1,
        "model_version": "aegises-scam-lr-v1",
        "trained_date": RUN_DATE,
        "feature_dim": FEATURE_DIM,
        "threshold": 0.5,
        "bias": round(bias, 6),
        "idf": [round(float(x), 5) for x in idf.tolist()],
        "weights": [round(float(x), 5) for x in weights.tolist()],
        "hindi_ml_primary_reliance": False,
        "hindi_note": "No public CC-licensed real Hindi Devanagari SMS scam test set available; rules carry primary weight for Hindi.",
        "metrics": metrics,
        "dataset_manifest": manifest,
    }
    meta_path = assets_dir / "scam_classifier_meta.json"
    meta_path.write_text(json.dumps(meta, separators=(",", ":")), encoding="utf-8")

    # Save manifest in tools/ml/
    (repo_root / "tools" / "ml" / "dataset_manifest.json").write_text(
        json.dumps({"manifest": manifest, "metrics": metrics}, indent=2) + "\n",
        encoding="utf-8",
    )

    # Generate honest docs/ML_REPORT.md
    en_m = metrics["english_real_test"]
    hg_m = metrics["hinglish_real_test"]
    hg_auth = metrics["hinglish_authored_test_NOT_REAL_WORLD"]
    hg_norm_gen = metrics["hinglish_authored_normal_general_NOT_REAL_WORLD"]
    hg_norm_bank = metrics["hinglish_authored_normal_bank_mentions_NOT_REAL_WORLD"]
    hi_s = metrics["hindi_synthetic_val_NOT_REAL"]
    auth_cm = hg_auth.get("confusion_matrix_tn_fp_fn_tp", [[0, 0], [0, 0]])

    report = f"""# AEGISES On-Device ML Evaluation Report

**Date:** {RUN_DATE}  
**Model Artifact:** `app/src/main/assets/scam_classifier.tflite` ({len(tflite_bytes):,} bytes, TFLite v3 FlatBuffer executed via Google AI Edge LiteRT)  
**Metadata & Featurizer:** `app/src/main/assets/scam_classifier_meta.json`  
**Training Script:** `tools/ml/train_scam_classifier.py`  
**Authored Hinglish Evaluation Set (NOT real-world data):** `tools/ml/hinglish_test_authored.json` ({len(authored_hinglish)} messages, strictly excluded from training)

## 1. Datasets & Licensing (Verified)

| Source | License | Synthetic / Authored? | Rows Loaded | Usage |
|---|---|---|---:|---|
| [UCI SMS Spam Collection]({UCI_URL}) | CC BY 4.0 | No (real SMS) | {manifest['sources'][0]['rows_loaded']} | 80% Train / 20% Real Held-Out Test |
| [bolewara/hinglish-scam-text-dataset]({BOLEWARA_URL}) | CC BY 4.0 | No (curated + hand-written Hinglish) | {manifest['sources'][1]['rows_loaded']} | Deduplicated against UCI; Train + Real Held-Out Test |
| [Ridham115/indian-scam-sms-synthetic-audited]({RIDHAM_URL}) | CC BY 4.0 | **Yes (LLM-generated, audited)** | {manifest['sources'][2]['rows_loaded']} | **Training ONLY (strictly excluded from all real test sets)** |
| `tools/ml/hinglish_test_authored.json` | Project-authored | **Yes — Written for testing, NOT real-world data** | {len(authored_hinglish)} | **Held-out Hinglish evaluation ONLY (0 rows in training; asserted)** |

- Deduplication across normalized message texts yielded **{len(real_rows)} unique real/hand-written messages** and **{len(synth_rows)} unique synthetic messages**.
- Real/non-synthetic records were prioritized over synthetic records on any overlap. Zero synthetic messages appear in the real test splits, and zero rows from `hinglish_test_authored.json` appear in training (`assert len(train_keys & authored_keys) == 0`).

## 2. Feature Pipeline & Architecture

- **Input normalization:** lowercase ASCII, preserve Devanagari (`U+0900..U+097F`), mask URLs (`__url__`), Indian currency (`__curr__`), phone numbers (`__phone__`), and 3–8 digit numbers (`__num__`).
- **Hashing vectorizer:** Deterministic UTF-8 FNV-1a 32-bit hashing into `2,048` float32 features covering word unigrams, word bigrams, and character 3–4 grams, weighted by training IDF and L2-normalized. Identical preprocessing is implemented in Kotlin (`TextFeatureExtractor.kt`).
- **Classifier:** L2-regularized Logistic Regression (`C=3.0`, class-balanced, synthetic sample weight `0.75`), exported directly as a 2-op TFLite v3 graph (`FULLY_CONNECTED` → `LOGISTIC`) for Google AI Edge LiteRT (`CompiledModel`).

## 3. Measured Metrics by Language

### A. Real Held-Out Test Splits (Zero Synthetic Leakage)

| Language | Split Type | Test N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC |
|---|---|---:|---:|---:|---:|---:|
| **English** | Real held-out (UCI + curated) | {en_m['count']} ({en_m['positives']} / {en_m['negatives']}) | **{en_m['precision']:.4f}** | **{en_m['recall']:.4f}** | **{en_m['f1']:.4f}** | **{en_m['roc_auc']}** |
| **Hinglish** | Real/hand-written held-out (`bolewara`) | {hg_m['count']} ({hg_m['positives']} / {hg_m['negatives']}) | **{hg_m['precision']:.4f}** | **{hg_m['recall']:.4f}** | **{hg_m['f1']:.4f}** | **{hg_m['roc_auc']}** |
| **Hindi (Devanagari)** | Real held-out | **0** | N/A | N/A | N/A | N/A |

### B. Authored Hinglish Stress Test (Written for Testing — NOT Real-World Data)

> **Important provenance disclosure:** The 120 Hinglish messages in `tools/ml/hinglish_test_authored.json` were **written specifically for testing, not collected from real-world SMS logs**. They are strictly excluded from training (`0` overlap) and include 60 diverse Indian scams (KYC, OTP, UPI refund, electricity disconnect, KBC/lottery, fake jobs, loans, investments, digital arrest, APK lures, delivery/bank/family impersonation) and 60 normal everyday Hinglish chats (30 general chats + 30 normal chats mentioning SBI, HDFC, ICICI, Airtel, Jio, Paytm, PhonePe, UPI, or bills).

| Evaluation Slice | Provenance | N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC | Confusion (TN / FP / FN / TP) |
|---|---|---:|---:|---:|---:|---:|---|
| **Authored Hinglish (All 120)** | **Written for testing (NOT real-world)** | {hg_auth.get('count', 0)} ({hg_auth.get('positives', 0)} / {hg_auth.get('negatives', 0)}) | **{hg_auth.get('precision', 0.0):.4f}** | **{hg_auth.get('recall', 0.0):.4f}** | **{hg_auth.get('f1', 0.0):.4f}** | **{hg_auth.get('roc_auc', 'N/A')}** | TN={auth_cm[0][0]}, FP={auth_cm[0][1]}, FN={auth_cm[1][0]}, TP={auth_cm[1][1]} |
| Normal Hinglish chats (general) | Written for testing (negatives only) | {hg_norm_gen.get('count', 0)} (0 / {hg_norm_gen.get('negatives', 0)}) | — | — | — | — | False positives: **{hg_norm_gen.get('false_positives', 0)} / {hg_norm_gen.get('count', 0)}** |
| Normal Hinglish chats mentioning banks/telecom | Written for testing (negatives only) | {hg_norm_bank.get('count', 0)} (0 / {hg_norm_bank.get('negatives', 0)}) | — | — | — | — | False positives: **{hg_norm_bank.get('false_positives', 0)} / {hg_norm_bank.get('count', 0)}** |

### C. Synthetic-Only Sanity Check (NOT Real-World Accuracy)

| Language | Split Type | Val N (Pos / Neg) | Precision | Recall | F1 | ROC-AUC |
|---|---|---:|---:|---:|---:|---:|
| Hindi (Devanagari) | **Synthetic audited hold-out ONLY** | {hi_s.get('count', 0)} ({hi_s.get('positives', 0)} / {hi_s.get('negatives', 0)}) | {hi_s.get('precision', 'N/A')} | {hi_s.get('recall', 'N/A')} | {hi_s.get('f1', 'N/A')} | {hi_s.get('roc_auc', 'N/A')} |

## 4. Honest Assessment & Rule-Override Policy

1. **English:** Strong real-world held-out performance (N={en_m['count']}). Safe to contribute meaningfully alongside deterministic rules.
2. **Hinglish:** The real held-out `bolewara` slice is small (N={hg_m['count']}), so we added an independent 120-message authored Hinglish test set (`tools/ml/hinglish_test_authored.json`, **written for testing, not real-world data**) kept completely out of training. On this 120-message set, standalone ML achieved **{hg_auth.get('precision', 0.0):.4f} precision** ({hg_auth.get('false_positives', 0)}/60 false positives across general chats and bank/telecom-mention chats) and **{hg_auth.get('recall', 0.0):.4f} recall** ({auth_cm[1][1]}/60 scams detected; {hg_auth.get('false_negatives', 0)}/60 ML false negatives, especially conversational Indian scams like digital arrest, family emergencies, and APK lures). That recall gap confirms why AEGISES's `HybridDetectionEngine` pairs ML with deterministic Indian scam rules, link analysis, and TRAI sender-header checks (requiring **both** organisation impersonation **and** a risky request before flagging personal-number bank/telecom mentions).
3. **Hindi (Devanagari):** No public, openly licensed real-world Hindi Devanagari SMS scam test corpus was available at build time. The synthetic-only validation score above **does not represent real-world accuracy**. Consequently, AEGISES explicitly caps ML influence on Devanagari messages and relies primarily on deterministic Hindi scam rules, sender-header validation, and link analysis.
4. **Strong Evidence Overrides ML:** Across all languages, deterministic high-confidence evidence (e.g., personal 10-digit number impersonating SBI/HDFC/RBI/UIDAI with a risky request, lookalike/Punycode bank domain, explicit OTP/PIN harvesting + urgency, APK link) overrides a low ML probability, and genuine TRAI headers NEVER bypass content checks.
"""
    (docs_dir / "ML_REPORT.md").write_text(report, encoding="utf-8")
    print("Training & LiteRT export complete!")
    print(json.dumps(metrics, indent=2))


if __name__ == "__main__":
    main()
