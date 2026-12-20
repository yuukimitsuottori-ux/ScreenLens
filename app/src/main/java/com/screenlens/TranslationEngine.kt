package com.screenlens

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

object TranslationEngine {
    private val translators = mutableMapOf<String, Translator>()

    private val langId by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.5f).build()
        )
    }

    private fun translator(src: String, tgt: String): Translator = synchronized(translators) {
        translators.getOrPut("$src>$tgt") {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(src)
                    .setTargetLanguage(tgt)
                    .build()
            )
        }
    }

    suspend fun ensureModel(src: String, tgt: String) {
        translator(src, tgt).downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
    }

    private suspend fun detect(text: String): String? {
        val tag = langId.identifyLanguage(text).await()
        if (tag == "und") return null
        return TranslateLanguage.fromLanguageTag(tag.substringBefore('-'))
    }

    /** Return null kalau tidak perlu diterjemahkan (bahasa sama / tidak terdeteksi). */
    suspend fun translate(text: String, source: String, target: String): String? {
        val src = if (source == "auto") (detect(text) ?: return null) else source
        if (src == target) return null
        val t = translator(src, target)
        t.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
        return t.translate(text).await()
    }
}
