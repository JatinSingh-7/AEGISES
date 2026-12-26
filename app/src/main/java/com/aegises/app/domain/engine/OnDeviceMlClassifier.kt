package com.aegises.app.domain.engine

import android.content.Context
import com.aegises.app.domain.model.MlPrediction
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import org.json.JSONObject
import java.io.Closeable
import kotlin.math.exp

/**
 * On-device multilingual scam classifier backed by Google AI Edge LiteRT (`CompiledModel`)
 * running `assets/scam_classifier.tflite` on Android, with a mathematically identical fallback
 * using `assets/scam_classifier_meta.json` when native LiteRT libraries are unavailable (e.g. JVM unit tests).
 *
 * Strictly single-threaded via synchronized lock around LiteRT CompiledModel and reused TensorBuffers.
 */
class OnDeviceMlClassifier(
    private val context: Context? = null,
    private val preloadedMetaJson: String? = null,
) : Closeable {

    private val lock = Any()
    private var idf: FloatArray = FloatArray(TextFeatureExtractor.FEATURE_DIM) { 1f }
    private var fallbackWeights: FloatArray = FloatArray(TextFeatureExtractor.FEATURE_DIM)
    private var fallbackBias: Float = 0f
    private var metaLoaded = false

    private var compiledModel: CompiledModel? = null
    private var inputBuffer: TensorBuffer? = null
    private var outputBuffer: TensorBuffer? = null
    private var litertInitAttempted = false

    companion object {
        const val MODEL_ASSET = "scam_classifier.tflite"
        const val META_ASSET = "scam_classifier_meta.json"
    }

    private fun ensureInitialized() {
        if (!metaLoaded) {
            val raw = preloadedMetaJson ?: runCatching {
                context?.assets?.open(META_ASSET)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (raw != null) {
                parseMeta(raw)
            }
            metaLoaded = true
        }
        val ctx = context
        if (!litertInitAttempted && ctx != null) {
            litertInitAttempted = true
            runCatching {
                val options = CompiledModel.Options(Accelerator.CPU)
                val model = CompiledModel.create(ctx.assets, MODEL_ASSET, options)
                val inBuf = model.createInputBuffers(0).firstOrNull()
                val outBuf = model.createOutputBuffers(0).firstOrNull()
                if (inBuf != null && outBuf != null) {
                    compiledModel = model
                    inputBuffer = inBuf
                    outputBuffer = outBuf
                } else {
                    model.close()
                }
            }
        }
    }

    private fun parseMeta(rawJson: String) {
        // Pure-Kotlin parser so metadata loads identically on both Android and JVM unit tests
        val biasMatch = Regex("\"bias\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)").find(rawJson)
        fallbackBias = biasMatch?.groupValues?.get(1)?.toFloatOrNull() ?: 0f

        parseFloatArray(rawJson, "idf")?.let { arr ->
            if (arr.size == TextFeatureExtractor.FEATURE_DIM) idf = arr
        }
        parseFloatArray(rawJson, "weights")?.let { arr ->
            if (arr.size == TextFeatureExtractor.FEATURE_DIM) fallbackWeights = arr
        }
    }

    private fun parseFloatArray(rawJson: String, fieldName: String): FloatArray? {
        val keyIdx = rawJson.indexOf("\"$fieldName\"")
        if (keyIdx < 0) return null
        val startBracket = rawJson.indexOf('[', keyIdx)
        val endBracket = rawJson.indexOf(']', startBracket)
        if (startBracket < 0 || endBracket <= startBracket) return null
        val slice = rawJson.substring(startBracket + 1, endBracket)
        val parts = slice.split(',')
        val out = FloatArray(parts.size)
        for (i in parts.indices) {
            out[i] = parts[i].trim().toFloatOrNull() ?: 0f
        }
        return out
    }

    fun predict(text: String, isDevanagari: Boolean, isHinglish: Boolean): MlPrediction {
        synchronized(lock) {
            ensureInitialized()
            val features = TextFeatureExtractor.vectorize(text, idf)

            val lang = when {
                isDevanagari -> "hi"
                isHinglish -> "hinglish"
                else -> "en"
            }

            // Per docs/ML_REPORT.md: Hindi Devanagari has no public real-world CC test set -> cap ML weight
            val weightApplied = when (lang) {
                "hi" -> 0.20f
                "hinglish" -> 0.45f
                else -> 0.65f
            }
            val note = when (lang) {
                "hi" -> "Hindi detection relies primarily on deterministic Devanagari rules; ML acts as a low-weight secondary signal."
                "hinglish" -> "Hinglish combines deterministic Indian scam rules with on-device ML."
                else -> null
            }

            val model = compiledModel
            val inBuf = inputBuffer
            val outBuf = outputBuffer
            if (model != null && inBuf != null && outBuf != null) {
                val litertProb = runCatching {
                    inBuf.writeFloat(features)
                    model.run(listOf(inBuf), listOf(outBuf))
                    val out = outBuf.readFloat()
                    out.firstOrNull()?.coerceIn(0f, 1f)
                }.getOrNull()

                if (litertProb != null) {
                    return MlPrediction(
                        scamProbability = litertProb,
                        detectedLanguage = lang,
                        runtimeEngine = "LiteRT",
                        weightApplied = weightApplied,
                        note = note,
                    )
                }
            }

            // Mathematically identical fallback if LiteRT native .so is absent (e.g. JVM unit tests)
            var logit = fallbackBias.toDouble()
            for (i in features.indices) {
                if (features[i] != 0f) {
                    logit += features[i].toDouble() * fallbackWeights[i].toDouble()
                }
            }
            val clamped = logit.coerceIn(-30.0, 30.0)
            val prob = (1.0 / (1.0 + exp(-clamped))).toFloat()
            return MlPrediction(
                scamProbability = prob,
                detectedLanguage = lang,
                runtimeEngine = "LinearFallback",
                weightApplied = weightApplied,
                note = note,
            )
        }
    }

    override fun close() {
        synchronized(lock) {
            runCatching { inputBuffer?.close() }
            runCatching { outputBuffer?.close() }
            runCatching { compiledModel?.close() }
            inputBuffer = null
            outputBuffer = null
            compiledModel = null
        }
    }
}
