package com.vinext.dub.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.vinext.dub.core.LogoBlacklist
import com.vinext.dub.core.SubtitleRole
import com.vinext.dub.core.SubtitleZoneClassifier
import com.vinext.dub.core.TextRegion
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DetectedSubtitle(
    val text: String,
    val region: TextRegion,
    val role: SubtitleRole
)

/**
 * Multi-script ML Kit OCR detector (Latin, Chinese, Japanese, Korean)
 * with automatic static-logo blacklisting and dialogue/caption zone classification.
 */
class SubtitleDetector {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val chineseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    private val japaneseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    private val koreanRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }

    private val logoBlacklist = LogoBlacklist()

    private fun recognizerFor(langCode: String): TextRecognizer {
        return when (langCode.lowercase()) {
            "zh" -> chineseRecognizer
            "ja" -> japaneseRecognizer
            "ko" -> koreanRecognizer
            else -> latinRecognizer
        }
    }

    suspend fun detect(
        bitmap: Bitmap,
        sourceLangCode: String,
        nowMs: Long
    ): List<DetectedSubtitle> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = recognizerFor(sourceLangCode)
        val visionText = suspendCancellableCoroutine<Text> { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }

        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        val isPortrait = bitmap.height > bitmap.width
        val results = mutableListOf<DetectedSubtitle>()

        for (block in visionText.textBlocks) {
            val box = block.boundingBox ?: continue
            val text = block.text.trim()
            if (text.isEmpty()) continue

            val region = TextRegion(
                left = (box.left / w).coerceIn(0f, 1f),
                top = (box.top / h).coerceIn(0f, 1f),
                right = (box.right / w).coerceIn(0f, 1f),
                bottom = (box.bottom / h).coerceIn(0f, 1f)
            )

            // Ignore system status bar, navigation bar, and edge UI cutouts
            if (region.bottom <= 0.06f || region.top >= 0.94f ||
                region.right <= 0.05f || region.left >= 0.95f
            ) {
                continue
            }

            // In portrait mode, keep OCR inside the top video player area
            // to avoid reading titles, buttons, comments, and recommended feeds.
            if (isPortrait && region.bottom > 0.38f) {
                continue
            }

            // Ignore standalone clock / battery / status bar tokens (e.g. "08:59", "96%", "LTE")
            if (isSystemStatusNoise(text)) {
                continue
            }

            if (logoBlacklist.observeAndIsBlacklisted(text, region, nowMs)) {
                continue
            }

            val role = SubtitleZoneClassifier.classify(region)
            results.add(DetectedSubtitle(text = text, region = region, role = role))
        }

        return results.sortedBy { it.region.top }
    }

    private fun isSystemStatusNoise(text: String): Boolean {
        val t = text.trim()
        if (t.length <= 2) return true
        if (t.contains("bit.ly/", ignoreCase = true) ||
            t.contains("http://", ignoreCase = true) ||
            t.contains("https://", ignoreCase = true) ||
            t.contains("www.", ignoreCase = true)
        ) {
            return true
        }
        return Regex("""^\d{1,2}:\d{2}(\s?[AP]M)?$""", RegexOption.IGNORE_CASE).matches(t) ||
            Regex("""^\d{1,3}%$""").matches(t) ||
            Regex("""^(VoLTE|LTE|4G|5G|Wi-?Fi)$""", RegexOption.IGNORE_CASE).matches(t)
    }

    fun resetBlacklist() {
        logoBlacklist.clear()
    }

    fun close() {
        latinRecognizer.close()
        chineseRecognizer.close()
        japaneseRecognizer.close()
        koreanRecognizer.close()
    }
}
