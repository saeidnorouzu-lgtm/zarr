package com.example.data.api

import android.util.Log
import com.example.data.model.EconomicCalendarItem
import com.example.data.model.EconomicEvent
import com.example.data.model.EconomicOccurrence
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object EconomicCalendarApiClient {

    private const val TAG = "EconomicCalendarApi"
    private const val DEFAULT_BASE_URL = "https://ntrading.ir/gold/ap/calender/calender.php"
    private const val CALENDAR_GET_URL = "https://ntrading.ir/gold/ap/calender/calender_get.php"
    private const val COUNTRIES = "25,32,6,37,72,22,17,39,14,10,35,43,36,110,11,26,12,4,5,56"
    private const val RATE_LIMIT_BUCKET = "economic_calendar"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    @Volatile
    internal var baseUrlOverride: String? = null

    private fun resolvedBaseUrl(): String = baseUrlOverride ?: DEFAULT_BASE_URL

    private val calendarSingleFlight = SingleFlightGroup<String, Result<List<EconomicCalendarItem>>>()

    private val client: OkHttpClient
        get() = NetworkClientProvider.calendarClient

    private val backgroundClient: OkHttpClient
        get() = NetworkClientProvider.calendarBackgroundClient

    /**
     * فراخوانی در پس‌زمینه بدون نمایش به کاربر هنگام باز شدن صفحه اصلی
     * این اسکریپت سمت سرور تقویم اقتصادی را به‌روزرسانی می‌کند.
     * هم از طریق GET و هم از طریق پردازش مستقیم و بومی داده‌ها با سرور نهایی همگام‌سازی انجام می‌شود.
     */
    suspend fun preloadEconomicCalendarInBackground() = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Starting background economic calendar update: $CALENDAR_GET_URL")
            val getRequest = Request.Builder()
                .url(CALENDAR_GET_URL)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                .addHeader("Accept", "*/*")
                .build()

            backgroundClient.newCall(getRequest).execute().use { response ->
                Log.d(TAG, "GET request to calender_get.php finished with status: ${response.code}")
            }

            // اجرای سینک مستقیم داده‌ها به عنوان موتور دوم بومی (Native Dual Engine)
            syncCalendarDataNatively()

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Notice on background economic calendar update: ${e::class.java.simpleName}")
        }
    }

    private data class CalendarSyncTask(
        val name: String,
        val filename: String,
        val start: String,
        val end: String
    )

    private fun formatIsoDateParam(cal: Calendar, isEnd: Boolean): String {
        val y = cal.get(Calendar.YEAR)
        val m = String.format(Locale.US, "%02d", cal.get(Calendar.MONTH) + 1)
        val d = String.format(Locale.US, "%02d", cal.get(Calendar.DAY_OF_MONTH))
        val time = if (isEnd) "23%3A59%3A59.999" else "00%3A00%3A00.000"
        return "$y-$m-${d}T$time%2B03%3A30"
    }

    private fun getSyncDateRanges(): List<CalendarSyncTask> {
        val now = Calendar.getInstance()

        val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
        val today = now.clone() as Calendar
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }

        val currentDayOfWeek = now.get(Calendar.DAY_OF_WEEK)
        val distToMonday = if (currentDayOfWeek == Calendar.SUNDAY) -6 else (Calendar.MONDAY - currentDayOfWeek)

        val mondayThisWeek = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, distToMonday) }
        val sundayThisWeek = (mondayThisWeek.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }

        val mondayNextWeek = (mondayThisWeek.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 7) }
        val sundayNextWeek = (mondayNextWeek.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }

        return listOf(
            CalendarSyncTask("دیروز", "yesterday.json", formatIsoDateParam(yesterday, false), formatIsoDateParam(yesterday, true)),
            CalendarSyncTask("امروز", "today.json", formatIsoDateParam(today, false), formatIsoDateParam(today, true)),
            CalendarSyncTask("فردا", "tomorrow.json", formatIsoDateParam(tomorrow, false), formatIsoDateParam(tomorrow, true)),
            CalendarSyncTask("این هفته", "this_week.json", formatIsoDateParam(mondayThisWeek, false), formatIsoDateParam(sundayThisWeek, true)),
            CalendarSyncTask("هفته آینده", "next_week.json", formatIsoDateParam(mondayNextWeek, false), formatIsoDateParam(sundayNextWeek, true))
        )
    }

    private suspend fun syncCalendarDataNatively() = withContext(Dispatchers.IO) {
        val tasks = getSyncDateRanges()
        var successCount = 0

        for (task in tasks) {
            try {
                val apiUrl = "https://endpoints.investing.com/pd-instruments/v1/calendars/economic/events/occurrences?domain_id=1&limit=200&start_date=${task.start}&end_date=${task.end}&country_ids=$COUNTRIES"
                val investReq = Request.Builder()
                    .url(apiUrl)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                    .addHeader("Accept", "application/json")
                    .build()

                backgroundClient.newCall(investReq).execute().use { invResp ->
                    if (invResp.isSuccessful) {
                        val body = invResp.body?.string() ?: ""
                        if (body.isNotBlank()) {
                            val invJson = JSONObject(body)
                            val eventsData = if (invJson.has("data")) invJson.get("data") else invJson

                            val postPayload = JSONObject().apply {
                                put("filename", task.filename)
                                put("data", eventsData)
                            }.toString()

                            val postReq = Request.Builder()
                                .url(CALENDAR_GET_URL)
                                .post(postPayload.toRequestBody(JSON_MEDIA_TYPE))
                                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                                .build()

                            backgroundClient.newCall(postReq).execute().use { saveResp ->
                                if (saveResp.isSuccessful) {
                                    successCount++
                                    Log.d(TAG, "Successfully synced ${task.name} (${task.filename}) to server.")
                                }
                            }
                        }
                    }
                }
                kotlinx.coroutines.delay(1000L)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Error syncing ${task.filename}: ${t::class.java.simpleName}")
            }
        }

        if (successCount == tasks.size) {
            try {
                val completePayload = JSONObject().put("action", "complete_update").toString()
                val completeReq = Request.Builder()
                    .url(CALENDAR_GET_URL)
                    .post(completePayload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                backgroundClient.newCall(completeReq).execute().close()
                Log.d(TAG, "All calendar files updated and finalized on server.")
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Error notifying complete_update: ${t::class.java.simpleName}")
            }
        }
    }

    /**
     * Fetch economic calendar events from API
     */
    suspend fun fetchCalendar(
        period: String = "today",
        currency: String? = null,
        importance: String? = null
    ): Result<List<EconomicCalendarItem>> = withContext(Dispatchers.IO) {
        val urlBuilder = StringBuilder(resolvedBaseUrl()).append("?period=").append(period)

        if (!currency.isNullOrBlank() && currency != "ALL") {
            urlBuilder.append("&currency=").append(currency)
        }

        if (!importance.isNullOrBlank() && importance != "ALL") {
            urlBuilder.append("&importance=").append(importance)
        }

        val url = urlBuilder.toString()
        calendarSingleFlight.execute(url) {
            fetchCalendarNetwork(url)
        }
    }

    private suspend fun fetchCalendarNetwork(url: String): Result<List<EconomicCalendarItem>> {
        try {
            val res = NetworkClientProvider.executeConditionalGet(
                client = client,
                url = url,
                bucketKey = RATE_LIMIT_BUCKET,
                headers = mapOf(
                    "User-Agent" to "GoldCalculator-Android/1.0",
                    "Accept" to "application/json"
                ),
                respectCooldown = true,
                maxRetriesOn5xx = 1
            )
            if (!res.isSuccess) {
                return Result.failure(Exception("HTTP error ${res.statusCode}"))
            }

            val bodyStr = res.body ?: ""
            if (bodyStr.isBlank()) {
                return Result.success(emptyList())
            }

            val json = JSONObject(bodyStr)
                val eventsArray = json.optJSONArray("events")
                val occurrencesArray = json.optJSONArray("occurrences")

                val eventsMap = mutableMapOf<Int, EconomicEvent>()
                if (eventsArray != null) {
                    for (i in 0 until eventsArray.length()) {
                        val obj = eventsArray.getJSONObject(i)
                        val eventId = obj.optInt("event_id", 0)
                        if (eventId > 0) {
                            eventsMap[eventId] = EconomicEvent(
                                eventId = eventId,
                                category = obj.optString("category", ""),
                                countryId = obj.optInt("country_id", 0),
                                currency = obj.optString("currency", ""),
                                description = cleanHtmlDescription(obj.optString("description", "")),
                                eventMetaTitle = obj.optString("event_meta_title", ""),
                                eventTranslated = obj.optString("event_translated", ""),
                                importance = obj.optString("importance", "low").lowercase(),
                                longName = obj.optString("long_name", ""),
                                shortName = obj.optString("short_name", ""),
                                pageLink = obj.optString("page_link", ""),
                                source = obj.optString("source", ""),
                                sourceUrl = obj.optString("source_url", ""),
                                eventType = obj.optString("event_type", ""),
                                eventCycleSuffix = obj.optString("event_cycle_suffix", "")
                            )
                        }
                    }
                }

                val itemsList = mutableListOf<EconomicCalendarItem>()
                if (occurrencesArray != null) {
                    for (i in 0 until occurrencesArray.length()) {
                        val obj = occurrencesArray.getJSONObject(i)
                        val occurrenceId = obj.optLong("occurrence_id", 0L)
                        val eventId = obj.optInt("event_id", 0)
                        val event = eventsMap[eventId] ?: continue

                        val occurrenceTime = obj.optString("occurrence_time", "")
                        val actual = if (obj.has("actual") && !obj.isNull("actual")) obj.optDouble("actual") else null
                        val forecast = if (obj.has("forecast") && !obj.isNull("forecast")) obj.optDouble("forecast") else null
                        val previous = if (obj.has("previous") && !obj.isNull("previous")) obj.optDouble("previous") else null
                        val previousRevised = if (obj.has("previous_revised_from") && !obj.isNull("previous_revised_from")) obj.optDouble("previous_revised_from") else null
                        val unit = obj.optString("unit", "")
                        val precision = obj.optInt("precision", 1)
                        val actualToForecast = obj.optString("actual_to_forecast", "neutral")
                        val refPeriod = obj.optString("reference_period", "")

                        val (timeIran, dateShamsi, dayNameFa) = parseUtcToIranDateTime(occurrenceTime)

                        val title = when {
                            event.eventTranslated.isNotBlank() -> event.eventTranslated
                            event.shortName.isNotBlank() -> event.shortName
                            else -> event.longName
                        }

                        val currencyCode = event.currency.uppercase()
                        val countryFlag = getCurrencyFlag(currencyCode)
                        val countryNameFa = getCurrencyCountryName(currencyCode)
                        val categoryFa = getCategoryFa(event.category)
                        val impactSummary = generateMarketImpactAnalysis(title, event.category, currencyCode, event.importance, actual, forecast, previous)

                        itemsList.add(
                            EconomicCalendarItem(
                                occurrenceId = occurrenceId,
                                eventId = eventId,
                                title = title,
                                longName = event.longName.ifEmpty { title },
                                currency = currencyCode,
                                countryFlag = countryFlag,
                                countryNameFa = countryNameFa,
                                importance = event.importance,
                                category = event.category,
                                categoryFa = categoryFa,
                                description = event.description,
                                occurrenceTimeUtc = occurrenceTime,
                                timeIran = timeIran,
                                dateShamsi = dateShamsi,
                                dayOfWeekFa = dayNameFa,
                                actual = actual,
                                forecast = forecast,
                                previous = previous,
                                previousRevisedFrom = previousRevised,
                                unit = unit,
                                precision = precision,
                                actualToForecast = actualToForecast,
                                referencePeriod = refPeriod,
                                source = event.source,
                                sourceUrl = event.sourceUrl,
                                isReleased = actual != null,
                                impactOnGoldSummary = impactSummary
                            )
                        )
                    }
                }

                // Sort occurrences chronologically
                itemsList.sortBy { it.occurrenceTimeUtc }
                return Result.success(itemsList)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching economic calendar: ${e::class.java.simpleName}")
            val rawMsg = e.localizedMessage ?: e.message ?: "خطا در اتصال به سرور"
            val sanitizedMsg = rawMsg.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
            return Result.failure(Exception(sanitizedMsg, e))
        }
    }

    private fun cleanHtmlDescription(raw: String): String {
        return raw.replace("&lt;BR/&gt;", "\n")
            .replace("&lt;br/&gt;", "\n")
            .replace("&lt;BR/&gt;&lt;BR/&gt;", "\n\n")
            .replace("<br>", "\n")
            .replace("<br/>", "\n")
            .replace("<br />", "\n")
            .replace("&lt;/BR&gt;", "")
            .replace("&#039;", "'")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace(Regex("<a [^>]+>"), "")
            .replace("</a>", "")
            .replace("\\r\\n", "\n")
            .replace("\r", "")
            .trim()
    }

    private fun parseUtcToIranDateTime(isoUtc: String): Triple<String, String, String> {
        return try {
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = isoFormat.parse(isoUtc) ?: return Triple("00:00", "", "")

            val tehranTz = TimeZone.getTimeZone("Asia/Tehran")
            val tehranCalendar = Calendar.getInstance(tehranTz).apply {
                time = date
            }

            val hour = tehranCalendar.get(Calendar.HOUR_OF_DAY)
            val minute = tehranCalendar.get(Calendar.MINUTE)
            val timeIran = String.format(Locale.US, "%02d:%02d", hour, minute)

            val gy = tehranCalendar.get(Calendar.YEAR)
            val gm = tehranCalendar.get(Calendar.MONTH) + 1
            val gd = tehranCalendar.get(Calendar.DAY_OF_MONTH)
            val dayOfWeek = tehranCalendar.get(Calendar.DAY_OF_WEEK)

            val jalali = PersianFormatters.gregorianToJalali(gy, gm, gd)
            val dateShamsi = String.format(Locale.US, "%d/%02d/%02d", jalali.year, jalali.month, jalali.day)

            val dayNameFa = when (dayOfWeek) {
                Calendar.SATURDAY -> "شنبه"
                Calendar.SUNDAY -> "یک‌شنبه"
                Calendar.MONDAY -> "دوشنبه"
                Calendar.TUESDAY -> "سه‌شنبه"
                Calendar.WEDNESDAY -> "چهارشنبه"
                Calendar.THURSDAY -> "پنج‌شنبه"
                Calendar.FRIDAY -> "جمعه"
                else -> ""
            }

            Triple(timeIran, dateShamsi, dayNameFa)
        } catch (e: Exception) {
            Triple("00:00", "", "")
        }
    }

    fun getCurrencyFlag(currency: String): String {
        return when (currency.uppercase()) {
            "USD" -> "🇺🇸"
            "EUR" -> "🇪🇺"
            "GBP" -> "🇬🇧"
            "JPY" -> "🇯🇵"
            "AUD" -> "🇦🇺"
            "CAD" -> "🇨🇦"
            "CHF" -> "🇨🇭"
            "CNY" -> "🇨🇳"
            "NZD" -> "🇳🇿"
            "BRL" -> "🇧🇷"
            "INR" -> "🇮🇳"
            "KRW" -> "🇰🇷"
            "RUB" -> "🇷🇺"
            "ZAR" -> "🇿🇦"
            "HKD" -> "🇭🇰"
            "SGD" -> "🇸🇬"
            else -> "🌐"
        }
    }

    fun getCurrencyCountryName(currency: String): String {
        return when (currency.uppercase()) {
            "USD" -> "ایالات متحده آمریکا"
            "EUR" -> "منطقه یورو"
            "GBP" -> "بریتانیا"
            "JPY" -> "ژاپن"
            "AUD" -> "استرالیا"
            "CAD" -> "کانادا"
            "CHF" -> "سوئیس"
            "CNY" -> "چین"
            "NZD" -> "نیوزیلند"
            "BRL" -> "برزیل"
            "INR" -> "هندوستان"
            "KRW" -> "کره جنوبی"
            "RUB" -> "روسیه"
            "ZAR" -> "آفریقای جنوبی"
            "HKD" -> "هنگ‌کنگ"
            "SGD" -> "سنگاپور"
            else -> currency
        }
    }

    fun getCategoryFa(category: String): String {
        return when (category.lowercase()) {
            "employment" -> "اشتغال و کار"
            "inflation" -> "تورم و قیمت‌ها"
            "economic_activity" -> "فعالیت اقتصادی و PMI"
            "central_banks" -> "بانک مرکزی و بهره"
            "balance" -> "تراز تجاری و حساب جاری"
            "credit" -> "اعتبار و وام‌ها"
            "confidence_index" -> "شاخص اعتماد"
            "bonds" -> "حراج اوراق قرضه"
            else -> "شاخص کلان"
        }
    }

    private fun generateMarketImpactAnalysis(
        title: String,
        category: String,
        currency: String,
        importance: String,
        actual: Double?,
        forecast: Double?,
        previous: Double?
    ): String {
        val cur = currency.uppercase()
        val isUsd = cur == "USD"

        return when {
            title.contains("Nonfarm", ignoreCase = true) || title.contains("ADP", ignoreCase = true) || title.contains("JOLTS", ignoreCase = true) -> {
                if (actual != null && forecast != null) {
                    if (actual > forecast) {
                        "رقم بالاتر از انتظار نشان‌دهنده استحکام بازار کار آمریکا است؛ معمولاً موجب صعود شاخص دلار (DXY) و افت یا اصلاح انس جهانی طلا می‌گردد."
                    } else {
                        "رقم کمتر از پیش‌بینی نشان‌دهنده رکود و کاهش اشتغال است؛ باعث تضعیف دلار و جهش قیمت طلا می‌شود."
                    }
                } else {
                    "از کلیدی‌ترین گزارش‌های ماهانه فدرال رزرو؛ رشد این شاخص به نفع دلار و به ضرر طلا، و کاهش آن محرک صعود اونس طلاست."
                }
            }
            category == "inflation" || title.contains("CPI", ignoreCase = true) || title.contains("PPI", ignoreCase = true) -> {
                if (isUsd) {
                    if (actual != null && forecast != null && actual > forecast) {
                        "تورم بالاتر از انتظار احتمال بالا ماندن نرخ بهره فدرال رزرو را افزایش می‌دهد (تقویت دلار و فشار بر طلا)."
                    } else if (actual != null && forecast != null && actual < forecast) {
                        "افت تورم فضا را برای کاهش نرخ بهره آماده کرده و محرک صعود انس طلا خواهد بود."
                    } else {
                        "شاخص تورم مصرف‌کننده و تولیدکننده؛ جهت‌دهنده اصلی تصمیمات نرخ بهره فدرال رزرو و نوسانات طلای جهانی."
                    }
                } else {
                    "شاخص سنجش تغییرات قیمت کالا و خدمات مصرفی؛ افزایش آن باعث انتظارات انقباضی بانک مرکزی و تقویت ارز $cur می‌شود."
                }
            }
            category == "central_banks" || title.contains("Interest Rate", ignoreCase = true) -> {
                "تصمیم‌گیری نرخ بهره بانک مرکزی؛ افزایش نرخ بهره معمولاً باعث تقویت ارز ملی و کاهش نرخ، محرک دارایی‌های بدون بهره نظیر طلاست."
            }
            category == "economic_activity" || title.contains("PMI", ignoreCase = true) || title.contains("GDP", ignoreCase = true) -> {
                "شاخص رشد اقتصادی و PMI؛ اعداد بالای ۵۰ نشانه رونق و زیر ۵۰ نشانه رکود اقتصادی است. رشد قوی‌تر موجب تقویت ارز $cur می‌شود."
            }
            title.contains("Crude Oil", ignoreCase = true) || title.contains("Inventories", ignoreCase = true) -> {
                "گزارش ذخایر نفت؛ افزایش ذخایر نشانه کاهش تقاضا (افت قیمت نفت) و کاهش ذخایر محرک افزایش قیمت انرژی و نفت خام است."
            }
            else -> {
                "شاخص مهم اثرگذار بر نوسانات جفت‌ارزهای مرتبط با $cur و بازار کالایی."
            }
        }
    }
}
