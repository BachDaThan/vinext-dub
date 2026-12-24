package com.vinext.dub.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.vinext.dub.core.LruTranslationCache
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Offline ML Kit translator (EN/ZH/JA/KO -> VI) with 200-entry RAM LRU cache
 * for instant 0ms hits on repeated subtitle frames.
 */
class SubtitleTranslator {

    private val cache = LruTranslationCache(maxSize = 200)
    private val translators = mutableMapOf<String, Translator>()

    private fun toMlKitLang(code: String): String = when (code.lowercase()) {
        "zh" -> TranslateLanguage.CHINESE
        "ja" -> TranslateLanguage.JAPANESE
        "ko" -> TranslateLanguage.KOREAN
        else -> TranslateLanguage.ENGLISH
    }

    private fun getTranslator(sourceCode: String): Translator {
        return translators.getOrPut(sourceCode.lowercase()) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(toMlKitLang(sourceCode))
                .setTargetLanguage(TranslateLanguage.VIETNAMESE)
                .build()
            Translation.getClient(options)
        }
    }

    suspend fun translateOffline(text: String, sourceCode: String): String {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return ""

        val cacheKey = "${sourceCode.lowercase()}:$cleaned"
        cache.get(cacheKey)?.let { return it }

        val translator = getTranslator(sourceCode)
        val conditions = DownloadConditions.Builder().build()

        suspendCancellableCoroutine<Unit> { cont ->
            translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        }

        val translated = suspendCancellableCoroutine<String> { cont ->
            translator.translate(cleaned)
                .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        }

        cache.put(cacheKey, translated)
        return translated
    }

    fun clearCache() {
        cache.clear()
    }

    fun close() {
        translators.values.forEach { it.close() }
        translators.clear()
    }
}
