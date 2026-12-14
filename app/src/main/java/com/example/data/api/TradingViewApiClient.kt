package com.example.data.api

import android.util.Log
import com.example.data.model.LearningIdeaDetail
import com.example.data.model.LearningIdeaItem
import com.example.data.model.LearningIdeasResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object TradingViewApiClient {

    private const val TAG = "TradingViewApiClient"
    private const val DEFAULT_GET_URL = "https://ntrading.ir/gold/ap/tradingview/tradingview_get.php"
    private const val DEFAULT_DETAIL_URL = "https://ntrading.ir/gold/ap/tradingview/tradingview_detail.php"
    private const val RATE_LIMIT_BUCKET = "tradingview"

    @Volatile
    internal var getUrlOverride: String? = null

    @Volatile
    internal var detailUrlOverride: String? = null

    private val client: OkHttpClient
        get() = NetworkClientProvider.standardClient

    /**
     * تبدیل لینک‌های اسنپ‌شات یا صفحات TradingView به لینک مستقیم فایل تصویری PNG
     */
    fun normalizeImageUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""

        // لینک‌های اسنپ‌شات با ساختار /x/{id}/
        val xMatch = Regex("""(?:tradingview\.com/x/|/x/)([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE).find(trimmed)
        if (xMatch != null) {
            val snapshotId = xMatch.groupValues[1].trim()
            if (snapshotId.isNotEmpty()) {
                val folder = snapshotId.first().lowercaseChar()
                return "https://s3.tradingview.com/snapshots/$folder/$snapshotId.png"
            }
        }

        if (trimmed.startsWith("//")) {
            return "https:$trimmed"
        }
        if (trimmed.startsWith("http://")) {
            return "https://" + trimmed.substring(7)
        }
        return trimmed
    }

    /**
     * دریافت لیست ایده‌های تحلیلی TradingView
     */
    suspend fun fetchIdeas(
        filterDate: String = "all", // all, today, yesterday, week, month
        search: String = "",
        sortBy: String = "date", // date, title, author
        sortOrder: String = "desc", // desc, asc
        page: Int = 1,
        perPage: Int = 20
    ): Result<LearningIdeasResponse> = withContext(Dispatchers.IO) {
        try {
            val urlBuilder = (getUrlOverride ?: DEFAULT_GET_URL).toHttpUrlOrNull()?.newBuilder()
                ?: return@withContext Result.failure(Exception("آدرس API نامعتبر است"))

            urlBuilder.addQueryParameter("filter_date", filterDate)
            if (search.isNotBlank()) {
                urlBuilder.addQueryParameter("search", search.trim())
            }
            urlBuilder.addQueryParameter("sort_by", sortBy)
            urlBuilder.addQueryParameter("sort_order", sortOrder)
            urlBuilder.addQueryParameter("page", page.toString())
            urlBuilder.addQueryParameter("per_page", perPage.toString())

            val res = NetworkClientProvider.executeConditionalGet(
                client = client,
                url = urlBuilder.build().toString(),
                bucketKey = RATE_LIMIT_BUCKET,
                headers = mapOf(
                    "Accept" to "application/json",
                    "User-Agent" to "Mozilla/5.0 (compatible; GoldApp/1.0)"
                ),
                respectCooldown = true,
                maxRetriesOn5xx = 1
            )
            if (!res.isSuccess) {
                return@withContext Result.failure(Exception("خطای سرور: کد ${res.statusCode}"))
            }

            val body = res.body ?: ""
            if (body.isBlank()) {
                return@withContext Result.failure(Exception("پاسخ سرور خالی است"))
            }

            val rootJson = JSONObject(body)
            val success = rootJson.optBoolean("success", false)
            val source = rootJson.optString("source", "")
            val total = rootJson.optInt("total", 0)
            val currPage = rootJson.optInt("page", 1)
            val totalPages = rootJson.optInt("total_pages", 1)
            val currPerPage = rootJson.optInt("per_page", 20)

            val dataArray = rootJson.optJSONArray("data")
            val itemsList = mutableListOf<LearningIdeaItem>()

            if (dataArray != null) {
                for (i in 0 until dataArray.length()) {
                    val itemObj = dataArray.optJSONObject(i) ?: continue
                    itemsList.add(
                        LearningIdeaItem(
                            id = itemObj.optInt("id", i + 1),
                            title = itemObj.optString("title", ""),
                            author = itemObj.optString("author", "TradingView User"),
                            date = itemObj.optString("date", ""),
                            link = itemObj.optString("link", ""),
                            summary = itemObj.optString("summary", ""),
                            image = normalizeImageUrl(itemObj.optString("image", ""))
                        )
                    )
                }
            }

            Result.success(
                LearningIdeasResponse(
                    success = success,
                    source = source,
                    total = total,
                    page = currPage,
                    totalPages = totalPages,
                    perPage = currPerPage,
                    data = itemsList
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching trading ideas: ${e::class.java.simpleName}")
            val rawMsg = e.message ?: "خطا در برقراری ارتباط با سرور"
            val sanitized = rawMsg
                .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                .replace("ntrading", "zarafzar", ignoreCase = true)
            val isOffline = e is java.net.UnknownHostException ||
                rawMsg.contains("Unable to resolve host", ignoreCase = true) ||
                rawMsg.contains("No address associated with hostname", ignoreCase = true)
            val finalMsg = if (isOffline) {
                "عدم دسترسی به اینترنت یا سرور zarafzar"
            } else {
                sanitized
            }
            Result.failure(Exception(finalMsg))
        }
    }

    /**
     * دریافت جزئیات و متن کامل ایده همراه با تصاویر
     */
    suspend fun fetchIdeaDetail(ideaUrl: String): Result<LearningIdeaDetail> = withContext(Dispatchers.IO) {
        try {
            if (ideaUrl.isBlank()) {
                return@withContext Result.failure(Exception("آدرس ایده نمی‌تواند خالی باشد"))
            }

            val urlBuilder = (detailUrlOverride ?: DEFAULT_DETAIL_URL).toHttpUrlOrNull()?.newBuilder()
                ?: return@withContext Result.failure(Exception("آدرس API نامعتبر است"))

            urlBuilder.addQueryParameter("url", ideaUrl.trim())

            val res = NetworkClientProvider.executeConditionalGet(
                client = client,
                url = urlBuilder.build().toString(),
                bucketKey = RATE_LIMIT_BUCKET,
                headers = mapOf(
                    "Accept" to "application/json",
                    "User-Agent" to "Mozilla/5.0 (compatible; GoldApp/1.0)"
                ),
                respectCooldown = true,
                maxRetriesOn5xx = 1
            )
            if (!res.isSuccess) {
                return@withContext Result.failure(Exception("خطا در بارگذاری جزئیات: کد ${res.statusCode}"))
            }

            val body = res.body ?: ""
            if (body.isBlank()) {
                return@withContext Result.failure(Exception("پاسخ سرور خالی است"))
            }

            val rootJson = JSONObject(body)
            val success = rootJson.optBoolean("success", true)
            val title = rootJson.optString("title", "")
            val author = rootJson.optString("author", "")
            val date = rootJson.optString("date", "")
            val content = rootJson.optString("content", "")
            val sourceUrl = rootJson.optString("source_url", ideaUrl)
            val timestamp = rootJson.optString("timestamp", "")

            val imagesList = mutableListOf<String>()
            val imagesArray = rootJson.optJSONArray("images")
            if (imagesArray != null) {
                for (i in 0 until imagesArray.length()) {
                    val imgStr = imagesArray.optString(i, "")
                    val normalized = normalizeImageUrl(imgStr)
                    if (normalized.isNotBlank() && !imagesList.contains(normalized)) {
                        imagesList.add(normalized)
                    }
                }
            }

            // استخراج هر لینک چارت اسنپ‌شات اضافی از متن تحلیل
            val contentXMatches = Regex("""(?:https?://(?:www\.)?tradingview\.com)?/x/([a-zA-Z0-9_-]+)""").findAll(content)
            for (m in contentXMatches) {
                val snapId = m.groupValues[1]
                val snapUrl = normalizeImageUrl("https://www.tradingview.com/x/$snapId/")
                if (snapUrl.isNotBlank() && !imagesList.contains(snapUrl)) {
                    imagesList.add(snapUrl)
                }
            }

            Result.success(
                LearningIdeaDetail(
                    title = title,
                    author = author,
                    date = date,
                    content = content,
                    images = imagesList,
                    sourceUrl = sourceUrl,
                    success = success,
                    timestamp = timestamp
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching idea detail: ${e::class.java.simpleName}")
            val rawMsg = e.message ?: "خطا در بارگذاری جزئیات ایده"
            val sanitized = rawMsg
                .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                .replace("ntrading", "zarafzar", ignoreCase = true)
            val isOffline = e is java.net.UnknownHostException ||
                rawMsg.contains("Unable to resolve host", ignoreCase = true) ||
                rawMsg.contains("No address associated with hostname", ignoreCase = true)
            val finalMsg = if (isOffline) {
                "عدم دسترسی به اینترنت یا سرور zarafzar"
            } else {
                sanitized
            }
            Result.failure(Exception(finalMsg))
        }
    }
}
