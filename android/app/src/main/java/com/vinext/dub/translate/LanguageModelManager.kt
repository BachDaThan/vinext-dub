package com.vinext.dub.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class LanguagePack(
    val code: String,
    val labelVi: String,
    val mlKitCode: String
)

class LanguageModelManager {

    private val modelManager = RemoteModelManager.getInstance()

    val supportedPacks: List<LanguagePack> = listOf(
        LanguagePack("vi", "Tiếng Việt (Vietsub sẵn - không dịch)", TranslateLanguage.ENGLISH),
        LanguagePack("en", "Tiếng Anh -> Tiếng Việt", TranslateLanguage.ENGLISH),
        LanguagePack("zh", "Tiếng Trung -> Tiếng Việt", TranslateLanguage.CHINESE),
        LanguagePack("ja", "Tiếng Nhật -> Tiếng Việt", TranslateLanguage.JAPANESE),
        LanguagePack("ko", "Tiếng Hàn -> Tiếng Việt", TranslateLanguage.KOREAN)
    )

    suspend fun isDownloaded(pack: LanguagePack): Boolean {
        val model = TranslateRemoteModel.Builder(pack.mlKitCode).build()
        return suspendCancellableCoroutine { cont ->
            modelManager.isModelDownloaded(model)
                .addOnSuccessListener { downloaded -> if (cont.isActive) cont.resume(downloaded) }
                .addOnFailureListener { if (cont.isActive) cont.resume(false) }
        }
    }

    suspend fun download(pack: LanguagePack) {
        val model = TranslateRemoteModel.Builder(pack.mlKitCode).build()
        val conditions = DownloadConditions.Builder().build()
        suspendCancellableCoroutine<Unit> { cont ->
            modelManager.download(model, conditions)
                .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        }
    }

    suspend fun delete(pack: LanguagePack) {
        val model = TranslateRemoteModel.Builder(pack.mlKitCode).build()
        suspendCancellableCoroutine<Unit> { cont ->
            modelManager.deleteDownloadedModel(model)
                .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        }
    }
}
