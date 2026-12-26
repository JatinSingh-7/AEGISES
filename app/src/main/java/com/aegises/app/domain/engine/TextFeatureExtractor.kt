package com.aegises.app.domain.engine

import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Deterministic UTF-8 FNV-1a 32-bit feature extractor that mirrors `tools/ml/train_scam_classifier.py`
 * byte-for-byte so on-device LiteRT inference receives identical features to training.
 */
object TextFeatureExtractor {

    const val FEATURE_DIM = 2048

    private val URL_RE = Regex(
        "(https?://\\S+|www\\.\\S+|\\b[a-z0-9-]+\\.(?:in|com|org|net|xyz|top|tk|ml|ga|cf|gq|ly|cc|co|io|info|biz|me|click|site|online|shop|vip)\\b(?:/\\S*)?)",
        RegexOption.IGNORE_CASE,
    )
    private val PHONE_RE = Regex("(?:\\+91[\\s-]?)?[6-9]\\d{9}\\b|\\b\\d{10,12}\\b")
    private val CURR_RE = Regex("(?:₹|rs\\.?|inr)\\s*[\\d,]+(?:\\.\\d+)?", RegexOption.IGNORE_CASE)
    private val NUM_RE = Regex("\\b\\d{3,8}\\b")
    private val TOKEN_RE = Regex("[a-z0-9_]+|[\\u0900-\\u097F]+")
    private val WS_RE = Regex("\\s+")

    fun normalizeText(text: String): String {
        var s = text.trim().lowercase()
        s = URL_RE.replace(s, " __url__ ")
        s = CURR_RE.replace(s, " __curr__ ")
        s = PHONE_RE.replace(s, " __phone__ ")
        s = NUM_RE.replace(s, " __num__ ")
        return WS_RE.replace(s, " ").trim()
    }

    fun fnv1a32(s: String): Int {
        var h: Long = 0x811C9DC5L
        for (b in s.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toLong() and 0xFFL)
            h = (h * 0x01000193L) and 0xFFFFFFFFL
        }
        return h.toInt()
    }

    private fun bucket(key: String): Int {
        val unsigned = fnv1a32(key).toLong() and 0xFFFFFFFFL
        return (unsigned % FEATURE_DIM.toLong()).toInt()
    }

    fun vectorize(text: String, idf: FloatArray): FloatArray {
        val vec = FloatArray(FEATURE_DIM)
        val norm = normalizeText(text)
        if (norm.isEmpty()) return vec

        val tokens = TOKEN_RE.findAll(norm).map { it.value }.toList()
        val counts = HashMap<Int, Float>(64)

        for (tok in tokens) {
            val idx = bucket("w:$tok")
            counts[idx] = (counts[idx] ?: 0f) + 1f
        }
        for (i in 0 until tokens.size - 1) {
            val idx = bucket("b:${tokens[i]}_${tokens[i + 1]}")
            counts[idx] = (counts[idx] ?: 0f) + 1f
        }

        val compact = if (norm.length > 240) norm.substring(0, 240) else norm
        for (n in intArrayOf(3, 4)) {
            if (compact.length >= n) {
                for (i in 0..(compact.length - n)) {
                    val gram = compact.substring(i, i + n)
                    if (!gram.contains(' ')) {
                        val idx = bucket("c$n:$gram")
                        counts[idx] = (counts[idx] ?: 0f) + 0.5f
                    }
                }
            }
        }

        var sumSq = 0.0
        for ((idx, raw) in counts) {
            val weighted = ln(1.0 + raw.toDouble()).toFloat() * (if (idx < idf.size) idf[idx] else 1f)
            vec[idx] = weighted
            sumSq += weighted.toDouble() * weighted.toDouble()
        }

        val l2 = sqrt(sumSq).toFloat()
        if (l2 > 1e-8f) {
            for (i in vec.indices) {
                if (vec[i] != 0f) vec[i] /= l2
            }
        }
        return vec
    }
}
