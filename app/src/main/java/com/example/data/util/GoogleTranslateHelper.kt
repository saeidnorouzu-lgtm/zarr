package com.example.data.util

import android.util.Log
import com.example.data.model.NewsItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

object GoogleTranslateHelper {

    private const val TAG = "GoogleTranslateHelper"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * بررسی می‌کند که آیا متن عمدتاً انگلیسی است یا خیر
     */
    fun isEnglishText(text: String): Boolean {
        if (text.isBlank()) return false
        val englishCharCount = text.count { it in 'A'..'Z' || it in 'a'..'z' }
        return englishCharCount > text.length * 0.35
    }

    /**
     * پاکسازی تگ‌های HTML در صورت وجود
     */
    fun cleanHtml(rawText: String): String {
        if (rawText.isBlank()) return ""
        return rawText
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("</?div>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]*>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .trim()
    }

    /**
     * ترجمه متن با استفاده از متد POST سرویس گوگل ترنسلیت با پشتیبانی از متون طولانی
     */
    suspend fun translateText(
        text: String,
        sourceLang: String = "auto",
        targetLang: String = "fa"
    ): Result<String> = withContext(Dispatchers.IO) {
        val clean = cleanHtml(text)
        if (clean.isBlank()) return@withContext Result.success("")

        try {
            // قطعه‌بندی متن بر اساس پاراگراف یا طول برای ترجمه دقیق و بدون خطا
            val chunks = splitTextIntoChunks(clean, maxChunkSize = 1200)
            val translatedChunks = mutableListOf<String>()

            for (chunk in chunks) {
                if (chunk.isBlank()) continue
                val res = translateSingleBlockPost(chunk.trim(), sourceLang, targetLang)
                if (res.isSuccess) {
                    val t = res.getOrNull()
                    if (!t.isNullOrBlank()) {
                        translatedChunks.add(t)
                    } else {
                        translatedChunks.add(chunk)
                    }
                } else {
                    Log.w(TAG, "Chunk translation failed, keeping original chunk: ${res.exceptionOrNull()?.message}")
                    translatedChunks.add(chunk)
                }
            }

            val finalTranslation = translatedChunks.joinToString("\n\n").trim()
            Result.success(finalTranslation)
        } catch (e: Exception) {
            Log.e(TAG, "Error translating text", e)
            Result.failure(e)
        }
    }

    private fun splitTextIntoChunks(text: String, maxChunkSize: Int): List<String> {
        val paragraphs = text.split(Regex("\n+"))
        val result = mutableListOf<String>()
        val currentChunk = StringBuilder()

        for (p in paragraphs) {
            val pTrim = p.trim()
            if (pTrim.isEmpty()) continue

            if (currentChunk.length + pTrim.length + 1 <= maxChunkSize) {
                if (currentChunk.isNotEmpty()) currentChunk.append("\n\n")
                currentChunk.append(pTrim)
            } else {
                if (currentChunk.isNotEmpty()) {
                    result.add(currentChunk.toString())
                    currentChunk.clear()
                }

                if (pTrim.length > maxChunkSize) {
                    // شکستن پاراگراف بسیار طولانی بر اساس نقطه و جمله
                    var remaining = pTrim
                    while (remaining.length > maxChunkSize) {
                        var splitIdx = remaining.lastIndexOf(". ", maxChunkSize)
                        if (splitIdx == -1) splitIdx = remaining.lastIndexOf(" ", maxChunkSize)
                        if (splitIdx == -1) splitIdx = maxChunkSize
                        result.add(remaining.substring(0, splitIdx).trim())
                        remaining = remaining.substring(splitIdx).trim()
                    }
                    if (remaining.isNotEmpty()) {
                        currentChunk.append(remaining)
                    }
                } else {
                    currentChunk.append(pTrim)
                }
            }
        }

        if (currentChunk.isNotEmpty()) {
            result.add(currentChunk.toString())
        }

        return if (result.isEmpty()) listOf(text) else result
    }

    private fun translateSingleBlockPost(
        text: String,
        sourceLang: String,
        targetLang: String
    ): Result<String> {
        return try {
            val formBody = FormBody.Builder()
                .add("client", "gtx")
                .add("sl", sourceLang)
                .add("tl", targetLang)
                .add("dt", "t")
                .add("q", text)
                .build()

            val request = Request.Builder()
                .url("https://translate.googleapis.com/translate_a/single")
                .post(formBody)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .addHeader("Accept", "*/*")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(Exception("HTTP error code: ${response.code}"))
                }

                val bodyStr = response.body?.string()?.trim() ?: ""
                if (bodyStr.isEmpty()) {
                    return Result.failure(Exception("Empty response received from Google Translate"))
                }

                // Response format: [[["translated text","original text",null,null,1],...],null,"en",...]
                val rootArray = JSONArray(bodyStr)
                val sentencesArray = rootArray.optJSONArray(0)
                if (sentencesArray == null || sentencesArray.length() == 0) {
                    return Result.failure(Exception("No translation array in response"))
                }

                val sb = StringBuilder()
                for (i in 0 until sentencesArray.length()) {
                    val sentenceItem = sentencesArray.optJSONArray(i)
                    if (sentenceItem != null) {
                        val translatedSentence = sentenceItem.optString(0, "")
                        sb.append(translatedSentence)
                    }
                }

                val fullTranslation = sb.toString().trim()
                Result.success(fullTranslation)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed single block translation via POST", e)
            Result.failure(e)
        }
    }

    /**
     * ترجمه کامل یک آیتم خبری (عنوان و متن خبر)
     */
    suspend fun translateNewsItem(item: NewsItem): NewsItem = withContext(Dispatchers.IO) {
        val needsContentTranslation = item.content.isNotBlank() && (item.aiTranslation.isBlank() || isEnglishText(item.aiTranslation))
        val needsTitleTranslation = item.title.isNotBlank() && isEnglishText(item.title)

        var translatedContent = item.aiTranslation
        if (needsContentTranslation) {
            val contentRes = translateText(item.content)
            if (contentRes.isSuccess && !contentRes.getOrNull().isNullOrBlank()) {
                translatedContent = contentRes.getOrNull()!!
            }
        }

        // If title is in English and we have translated content, we can also translate title if needed
        var translatedTitle = item.title
        if (needsTitleTranslation) {
            val titleRes = translateText(item.title)
            if (titleRes.isSuccess && !titleRes.getOrNull().isNullOrBlank()) {
                // If title was translated, we can also prepend it or keep it
                translatedTitle = titleRes.getOrNull()!!
            }
        }

        item.copy(
            aiTranslation = translatedContent.ifEmpty { item.content }
        )
    }
}
