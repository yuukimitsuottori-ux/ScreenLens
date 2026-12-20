package com.screenlens

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

class OcrEngine {
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val chinese by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }
    private val japanese by lazy { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) }
    private val korean by lazy { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }

    suspend fun recognize(bitmap: Bitmap, source: String): Text {
        val img = InputImage.fromBitmap(bitmap, 0)
        return when (source) {
            "zh" -> chinese.process(img).await()
            "ja" -> japanese.process(img).await()
            "ko" -> korean.process(img).await()
            "auto" -> {
                val l = latin.process(img).await()
                if (l.text.count { it.isLetterOrDigit() } >= 6) l
                else listOf(chinese, japanese, korean)
                    .map { it.process(img).await() }
                    .maxByOrNull { it.text.length } ?: l
            }
            else -> latin.process(img).await()
        }
    }
}
