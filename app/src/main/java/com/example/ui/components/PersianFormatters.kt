package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

object PersianFormatters {
    private val integerFormatter: DecimalFormat by lazy {
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
        }
        DecimalFormat("#,###", symbols)
    }

    /**
     * Formats an exact Toman [Long] value with comma separators (e.g. 18,981,000)
     */
    fun formatCurrency(amount: Long): String {
        return integerFormatter.format(amount)
    }

    /**
     * Formats a [java.math.BigDecimal] value rounded with unified HALF_UP policy to whole Toman with comma separators
     */
    fun formatCurrency(amount: java.math.BigDecimal): String {
        return integerFormatter.format(com.example.data.util.MoneyMath.toToman(amount))
    }

    /**
     * Formats a double value rounded with unified HALF_UP policy to the nearest whole Toman with comma separators (e.g. 18,981,000)
     */
    fun formatCurrency(amount: Double): String {
        if (amount.isNaN() || amount.isInfinite()) return "0"
        val rounded = com.example.data.util.MoneyMath.tomanFromDoubleOrZero(amount)
        return integerFormatter.format(rounded)
    }

    /**
     * Formats a raw number string with thousands separators (parsed via BigDecimal without Double drift)
     */
    fun formatNumber(input: String): String {
        val clean = normalizeToEnglishDigits(input)
        val dec = try {
            java.math.BigDecimal(clean)
        } catch (_: Exception) {
            return input
        }
        return formatCurrency(dec)
    }

    /**
     * Converts English digits to Persian digits
     */
    fun toPersianDigits(text: String): String {
        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val sb = StringBuilder()
        for (ch in text) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else if (ch == '%') {
                sb.append('٪')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Converts a Number to Persian digits
     */
    fun toPersianDigits(number: Number): String {
        return toPersianDigits(number.toString())
    }

    /**
     * Formats weight or count preserving decimal places up to 4 decimals, with optional Persian digits.
     * Examples: 12.5 -> "12.5", 12.50 -> "12.5", 12.0 -> "12", 1234.567 -> "1,234.567"
     */
    fun formatWeight(weight: Double, usePersianDigits: Boolean = false): String {
        if (weight.isNaN() || weight.isInfinite()) return if (usePersianDigits) "۰" else "0"
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
            decimalSeparator = '.'
        }
        val df = DecimalFormat("#,##0.####", symbols)
        val formatted = df.format(weight)
        return if (usePersianDigits) toPersianDigits(formatted) else formatted
    }

    /**
     * Formats timestamp into Shamsi date (مثال: ۱۴۰۵/۰۶/۱۸)
     */
    fun formatPersianDate(timestamp: Long): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = timestamp
        val gy = calendar.get(java.util.Calendar.YEAR)
        val gm = calendar.get(java.util.Calendar.MONTH) + 1
        val gd = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        val jalali = gregorianToJalali(gy, gm, gd)
        val mStr = if (jalali.month < 10) "0${jalali.month}" else "${jalali.month}"
        val dStr = if (jalali.day < 10) "0${jalali.day}" else "${jalali.day}"
        return toPersianDigits("${jalali.year}/$mStr/$dStr")
    }

    /**
     * شروع بامداد روز جاری (ساعت ۰۰:۰۰:۰۰.۰۰۰ به وقت محلی) یا N روز تقویمی قبل.
     * مثال: daysAgo = 0 -> بامداد امروز؛ daysAgo = 6 -> شروع بازه ۷ روز تقویمی اخیر (شامل امروز).
     */
    fun getStartOfDayMillis(daysAgo: Int = 0): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (daysAgo != 0) {
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        }
        return cal.timeInMillis
    }

    /**
     * تبدیل ارقام فارسی و عربی به انگلیسی، تبدیل کاما (,) و ممیز به نقطه (.)
     * و فیلتر کردن ورودی طوری که تنها ارقام 0-9 و حداکثر یک نقطه اعشار مجاز باشند.
     * مثال: "0,600" به "0.600"
     */
    fun sanitizeDecimalInput(input: String): String {
        if (input.isBlank()) return ""
        val persian = "۰۱۲۳۴۵۶۷۸۹"
        val arabic = "٠١٢٣٤٥٦٧٨٩"
        var str = input.trim()
        for (i in 0..9) {
            str = str.replace(persian[i], (i + 48).toChar())
            str = str.replace(arabic[i], (i + 48).toChar())
        }
        // تبدیل انواع کاما و ممیز به نقطه اعشار
        str = str.replace(',', '.').replace('،', '.').replace('٫', '.').replace('٬', '.')

        val sb = StringBuilder()
        var hasDot = false
        for (ch in str) {
            if (ch in '0'..'9') {
                sb.append(ch)
            } else if (ch == '.' && !hasDot) {
                sb.append(ch)
                hasDot = true
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes Persian/Arabic input digits to standard English digits for calculation
     */
    fun normalizeToEnglishDigits(input: String): String {
        var str = input.replace(",", "").replace("٬", "").replace("،", "").replace("٫", ".").trim()
        val persian = "۰۱۲۳۴۵۶۷۸۹"
        val arabic = "٠١٢٣٤٥٦٧٨٩"
        for (i in 0..9) {
            str = str.replace(persian[i], (i + 48).toChar())
            str = str.replace(arabic[i], (i + 48).toChar())
        }
        return str
    }

    /**
     * Formats a percentage value preserving exact decimal places (up to 4 decimals, e.g. 7.05%, 23%, 22.5%, 0.05%)
     */
    fun formatPercent(percent: Double, usePersianDigits: Boolean = false): String {
        if (percent.isNaN() || percent.isInfinite()) return if (usePersianDigits) "۰٪" else "0%"
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
            decimalSeparator = '.'
        }
        val df = DecimalFormat("#,##0.####", symbols)
        val formatted = "${df.format(percent)}%"
        return if (usePersianDigits) toPersianDigits(formatted) else formatted
    }

    /**
     * Safely parse Double from string
     * در صورتی که ورودی اعشاری با کاما باشد (مانند 0,600) ابتدا کاما به نقطه تبدیل می‌شود.
     */
    fun parseAmount(input: String): Double {
        if (input.isBlank()) return 0.0
        val trimmed = input.trim()
        val commaCount = trimmed.count { it == ',' || it == '،' }
        val clean = if (commaCount == 1 && (trimmed.startsWith("0,") || trimmed.startsWith("۰,") || trimmed.startsWith("0،") || trimmed.startsWith("۰،") || !trimmed.matches(Regex(".*\\d{1,3}(,\\d{3})+.*")))) {
            sanitizeDecimalInput(trimmed)
        } else {
            normalizeToEnglishDigits(trimmed)
        }
        return clean.toDoubleOrNull() ?: 0.0
    }

    /**
     * پارس دقیق مبلغ تومان به عدد صحیح [Long] از طریق [java.math.BigDecimal] (بدون خطای ممیز شناور Double)
     */
    fun parseToman(input: String): Long = com.example.data.util.MoneyMath.parseToman(input)

    /**
     * پارس دقیق مقدار اعشاری به [java.math.BigDecimal]
     */
    fun parseDecimal(input: String): java.math.BigDecimal = com.example.data.util.MoneyMath.parseDecimal(input)

    /**
     * Safely parse a positive finite Double, returning null if invalid or <= 0
     */
    fun parsePositiveFiniteDouble(input: String): Double? {
        val clean = normalizeToEnglishDigits(input)
        val d = clean.toDoubleOrNull() ?: return null
        return if (d.isFinite() && d > 0.0) d else null
    }

    data class JalaliDate(val year: Int, val month: Int, val day: Int)

    val persianMonthNames = arrayOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    fun getPersianMonthName(month: Int): String {
        return if (month in 1..12) persianMonthNames[month - 1] else ""
    }

    /**
     * Converts Gregorian Year, Month (1-12), Day (1-31) to Solar Hijri (Shamsi / Jalali) date.
     */
    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gDm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gDm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += ((days - 1) / 365)
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + (days / 31) else 7 + ((days - 186) / 30)
        val jd = 1 + if (days < 186) (days % 31) else ((days - 186) % 30)
        return JalaliDate(jy, jm, jd)
    }

    /**
     * Checks whether a Solar Hijri (Jalali) year is a leap year (consistent with gregorianToJalali).
     */
    fun isJalaliLeapYear(year: Int): Boolean {
        val mod = ((year + 1595) % 33 + 33) % 33
        return mod <= 28 && mod % 4 == 0
    }

    /**
     * Returns the exact number of days in a Solar Hijri (Jalali) month for a given year.
     */
    fun getJalaliMonthDays(year: Int, month: Int): Int {
        return when {
            month in 1..6 -> 31
            month in 7..11 -> 30
            month == 12 -> if (isJalaliLeapYear(year)) 30 else 29
            else -> 30
        }
    }

    /**
     * Converts epoch millis to JalaliDate, returning null if timestamp is invalid (<= 0).
     */
    fun timestampToJalali(timestamp: Long): JalaliDate? {
        if (timestamp <= 0L) return null
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = timestamp
        val gy = cal.get(java.util.Calendar.YEAR)
        val gm = cal.get(java.util.Calendar.MONTH) + 1
        val gd = cal.get(java.util.Calendar.DAY_OF_MONTH)
        return gregorianToJalali(gy, gm, gd)
    }

    /**
     * Safely parses a Shamsi date string (e.g. ۱۴۰۴/۰۶/۱۵ or 1404-06-15) into JalaliDate.
     */
    fun parseShamsiDateTriple(dateStr: String?): JalaliDate? {
        if (dateStr.isNullOrBlank()) return null
        val clean = normalizeToEnglishDigits(dateStr).trim().split(" ", "T").firstOrNull().orEmpty()
        val parts = clean.split("/", "-").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size < 3) return null
        val (y, m, d) = parts
        if (y !in 1300..1500 || m !in 1..12) return null
        val maxDay = getJalaliMonthDays(y, m)
        if (d !in 1..maxDay) return null
        return JalaliDate(y, m, d)
    }

    /**
     * Retrieves Persian day of week name (شنبه، یکشنبه، ...)
     */
    fun getPersianDayOfWeekName(calendarDayOfWeek: Int): String {
        return when (calendarDayOfWeek) {
            java.util.Calendar.SATURDAY -> "شنبه"
            java.util.Calendar.SUNDAY -> "یکشنبه"
            java.util.Calendar.MONDAY -> "دوشنبه"
            java.util.Calendar.TUESDAY -> "سه‌شنبه"
            java.util.Calendar.WEDNESDAY -> "چهارشنبه"
            java.util.Calendar.THURSDAY -> "پنج‌شنبه"
            java.util.Calendar.FRIDAY -> "جمعه"
            else -> ""
        }
    }

    /**
     * Formats timestamp into Shamsi date & time without year (e.g. شنبه 15 شهریور - 16:12)
     */
    fun formatPersianDateTime(timestamp: Long, includeTime: Boolean = true): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = timestamp
        val gy = calendar.get(java.util.Calendar.YEAR)
        val gm = calendar.get(java.util.Calendar.MONTH) + 1
        val gd = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
        val minute = calendar.get(java.util.Calendar.MINUTE)
        val dayOfWeek = calendar.get(java.util.Calendar.DAY_OF_WEEK)

        val jalali = gregorianToJalali(gy, gm, gd)
        val dayOfWeekName = getPersianDayOfWeekName(dayOfWeek)
        val monthName = getPersianMonthName(jalali.month)
        val dStr = jalali.day.toString()
        val hStr = if (hour < 10) "0$hour" else "$hour"
        val minStr = if (minute < 10) "0$minute" else "$minute"

        val formatted = if (includeTime) {
            "$dayOfWeekName $dStr $monthName - $hStr:$minStr"
        } else {
            "$dayOfWeekName $dStr $monthName"
        }
        return toPersianDigits(formatted)
    }

    /**
     * قالب‌بندی شفاف برچسب زمانی به شمسی:
     * اگر امروز باشد: ساعت و دقیقه فارسی (مثال: ۱۴:۳۰)
     * اگر روزهای قبل باشد: روز، ماه، سال شمسی و ساعت فارسی (مثال: ۱۸ شهریور ۱۴۰۵ - ۱۴:۳۰)
     */
    fun formatTimestampToPersianDateTime(timestamp: Long): String {
        if (timestamp <= 0L) return "نامشخص"
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = timestamp
        val gy = cal.get(java.util.Calendar.YEAR)
        val gm = cal.get(java.util.Calendar.MONTH) + 1
        val gd = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val minute = cal.get(java.util.Calendar.MINUTE)
        val timeStr = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
        val timePersian = toPersianDigits(timeStr)

        val isToday = android.text.format.DateUtils.isToday(timestamp)
        return if (isToday) {
            timePersian
        } else {
            val jDate = gregorianToJalali(gy, gm, gd)
            "${toPersianDigits(jDate.day.toString())} ${getPersianMonthName(jDate.month)} ${toPersianDigits(jDate.year.toString())} - $timePersian"
        }
    }

    /**
     * Converts Gregorian ISO/MySQL datetime string into Shamsi date & time (e.g. شنبه 15 شهریور - 16:12)
     */
    fun formatShamsiFromIso(dateStr: String?, includeTime: Boolean = true): String {
        if (dateStr.isNullOrBlank()) return ""
        return try {
            val cleanStr = dateStr.trim()
            val parts = cleanStr.split(" ", "T")
            val datePart = parts[0]
            val timePart = if (parts.size > 1) parts[1].take(5) else null

            val dateTokens = datePart.split("-", "/")
            if (dateTokens.size >= 3) {
                val gy = dateTokens[0].toIntOrNull() ?: return toPersianDigits(dateStr)
                val gm = dateTokens[1].toIntOrNull() ?: return toPersianDigits(dateStr)
                val gd = dateTokens[2].toIntOrNull() ?: return toPersianDigits(dateStr)
                val jalali = gregorianToJalali(gy, gm, gd)

                val cal = java.util.Calendar.getInstance().apply {
                    set(gy, gm - 1, gd)
                }
                val dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK)
                val dayOfWeekName = getPersianDayOfWeekName(dayOfWeek)
                val monthName = getPersianMonthName(jalali.month)
                val dStr = jalali.day.toString()

                val dateFormatted = "$dayOfWeekName $dStr $monthName"
                val result = if (includeTime && !timePart.isNullOrBlank()) {
                    "$dateFormatted - $timePart"
                } else {
                    dateFormatted
                }
                toPersianDigits(result)
            } else {
                toPersianDigits(dateStr)
            }
        } catch (e: Exception) {
            toPersianDigits(dateStr)
        }
    }

    /**
     * Parses an ISO date string, SQL datetime, timestamp, or Shamsi date into epoch milliseconds.
     */
    fun parseDateToEpochMillis(dateStr: String?): Long? {
        if (dateStr.isNullOrBlank()) return null
        val clean = normalizeToEnglishDigits(dateStr.trim())

        // 1. Numeric timestamp
        clean.toLongOrNull()?.let { num ->
            return when {
                num > 1_000_000_000_000L -> num
                num > 1_000_000L -> num * 1000L
                else -> null
            }
        }

        // 2. Standard ISO 8601 UTC formats
        val utcFormats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (fmt in utcFormats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.US)
                if (fmt.contains("'Z'")) {
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                }
                val d = sdf.parse(clean)
                if (d != null) return d.time
            } catch (_: Exception) {}
        }

        // 3. Fallback for 'Z' suffix
        if (clean.endsWith("Z", ignoreCase = true)) {
            try {
                val s = clean.substring(0, clean.length - 1)
                val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val d = sdf.parse(s.take(19))
                if (d != null) return d.time
            } catch (_: Exception) {}
        }

        // 4. Local or UTC datetime formats
        val localFormats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy/MM/dd HH:mm",
            "yyyy-MM-dd",
            "yyyy/MM/dd"
        )
        for (fmt in localFormats) {
            try {
                if (clean.contains("T")) {
                    val sdfUtc = SimpleDateFormat(fmt, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    val d = sdfUtc.parse(clean.take(fmt.length))
                    if (d != null) {
                        val diff = System.currentTimeMillis() - d.time
                        if (diff >= -300_000L) return d.time
                    }
                }
                val sdf = SimpleDateFormat(fmt, Locale.US)
                val d = sdf.parse(clean.take(fmt.length))
                if (d != null) return d.time
            } catch (_: Exception) {}
        }

        // 5. Manual token parsing (supports Shamsi if year 1300..1500)
        try {
            val parts = clean.split(" ", "T")
            val dateTokens = parts[0].split("-", "/")
            if (dateTokens.size >= 3) {
                val y = dateTokens[0].toIntOrNull()
                val m = dateTokens[1].toIntOrNull()
                val d = dateTokens[2].toIntOrNull()
                if (y != null && m != null && d != null) {
                    val cal = Calendar.getInstance()
                    if (y in 1300..1500) {
                        val gDate = jalaliToGregorian(y, m, d)
                        cal.time = gDate
                    } else {
                        cal.set(y, m - 1, d)
                    }
                    if (parts.size > 1) {
                        val timeParts = parts[1].split(":")
                        if (timeParts.size >= 2) {
                            cal.set(Calendar.HOUR_OF_DAY, timeParts[0].toIntOrNull() ?: 0)
                            cal.set(Calendar.MINUTE, timeParts[1].toIntOrNull() ?: 0)
                            val secStr = if (timeParts.size >= 3) timeParts[2].takeWhile { it.isDigit() } else ""
                            cal.set(Calendar.SECOND, secStr.toIntOrNull() ?: 0)
                        }
                    }
                    return cal.timeInMillis
                }
            }
        } catch (_: Exception) {}

        return null
    }

    /**
     * Formats community/chat dates:
     * - Within 24 hours: printed purely relative without date (e.g. "۱ دقیقه پیش", "۵ ساعت پیش")
     * - Beyond 24 hours: full Shamsi date & time (e.g. ۱۴۰۴/۰۶/۱۵ - ۱۴:۳۰)
     */
    fun formatChatRelativeTime(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) return ""
        val epochMillis = parseDateToEpochMillis(dateStr)
        if (epochMillis != null) {
            val now = System.currentTimeMillis()
            val diffSec = maxOf(0L, (now - epochMillis) / 1000)
            if (diffSec < 86400) {
                return when {
                    diffSec < 60 -> "۱ دقیقه پیش"
                    diffSec < 3600 -> {
                        val minutes = maxOf(1L, diffSec / 60)
                        "${toPersianDigits(minutes.toString())} دقیقه پیش"
                    }
                    else -> {
                        val hours = maxOf(1L, diffSec / 3600)
                        "${toPersianDigits(hours.toString())} ساعت پیش"
                    }
                }
            } else {
                val shamsi = formatShamsiFromIso(dateStr, includeTime = true)
                return shamsi.ifBlank { toPersianDigits(dateStr) }
            }
        }
        val shamsi = formatShamsiFromIso(dateStr, includeTime = true)
        return shamsi.ifBlank { toPersianDigits(dateStr) }
    }

    /**
     * Converts ISO datetime string or timestamp into formatted Shamsi date & time with month names
     * e.g. "۱۱ شهریور ۱۴۰۵ - ۱۶:۰۰"
     */
    fun formatNewsDateShamsi(timestamp: Long = 0L, dateStr: String? = null): String {
        if (!dateStr.isNullOrBlank()) {
            val cleanStr = dateStr.trim()
            val parts = cleanStr.split(" ", "T")
            val datePart = parts[0]
            val timePart = if (parts.size > 1) parts[1].take(5) else null

            val dateTokens = datePart.split("-", "/")
            if (dateTokens.size >= 3) {
                val gy = dateTokens[0].toIntOrNull()
                val gm = dateTokens[1].toIntOrNull()
                val gd = dateTokens[2].toIntOrNull()
                if (gy != null && gm != null && gd != null) {
                    val jalali = gregorianToJalali(gy, gm, gd)
                    val yStr = toPersianDigits(jalali.year.toString())
                    val dStr = toPersianDigits(jalali.day.toString())
                    val mName = getPersianMonthName(jalali.month)
                    val timeStr = if (!timePart.isNullOrBlank()) " - ${toPersianDigits(timePart)}" else ""
                    return "$dStr $mName $yStr$timeStr"
                }
            }
        }

        val tsMillis = when {
            timestamp > 1_000_000_000_000L -> timestamp
            timestamp > 1_000_000L -> timestamp * 1000L
            else -> 0L
        }
        if (tsMillis > 0L) {
            val calendar = java.util.Calendar.getInstance()
            calendar.timeInMillis = tsMillis
            val gy = calendar.get(java.util.Calendar.YEAR)
            val gm = calendar.get(java.util.Calendar.MONTH) + 1
            val gd = calendar.get(java.util.Calendar.DAY_OF_MONTH)
            val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
            val minute = calendar.get(java.util.Calendar.MINUTE)
            val jalali = gregorianToJalali(gy, gm, gd)

            val yStr = toPersianDigits(jalali.year.toString())
            val dStr = toPersianDigits(jalali.day.toString())
            val mName = getPersianMonthName(jalali.month)
            val hStr = toPersianDigits(if (hour < 10) "0$hour" else "$hour")
            val minStr = toPersianDigits(if (minute < 10) "0$minute" else "$minute")

            return "$dStr $mName $yStr - $hStr:$minStr"
        }

        return if (!dateStr.isNullOrBlank()) toPersianDigits(dateStr) else "لحظاتی پیش"
    }

    /**
     * Returns Shamsi date for N days ago formatted as YYYY/MM/DD and YYYYMMDD
     */
    fun getShamsiDateDaysAgo(daysAgo: Int): JalaliDate {
        val calendar = java.util.Calendar.getInstance()
        calendar.add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
        val gy = calendar.get(java.util.Calendar.YEAR)
        val gm = calendar.get(java.util.Calendar.MONTH) + 1
        val gd = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        return gregorianToJalali(gy, gm, gd)
    }

    fun formatShamsiDate(date: JalaliDate, separator: String = "/"): String {
        val yStr = date.year.toString()
        val mStr = if (date.month < 10) "0${date.month}" else "${date.month}"
        val dStr = if (date.day < 10) "0${date.day}" else "${date.day}"
        return "$yStr$separator$mStr$separator$dStr"
    }

    /**
     * Returns the name of the day of the week in Persian (e.g. شنبه, یک‌شنبه, ...)
     */
    fun getPersianDayOfWeekName(calendar: java.util.Calendar = java.util.Calendar.getInstance()): String {
        return when (calendar.get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.SATURDAY -> "شنبه"
            java.util.Calendar.SUNDAY -> "یک‌شنبه"
            java.util.Calendar.MONDAY -> "دوشنبه"
            java.util.Calendar.TUESDAY -> "سه‌شنبه"
            java.util.Calendar.WEDNESDAY -> "چهارشنبه"
            java.util.Calendar.THURSDAY -> "پنج‌شنبه"
            java.util.Calendar.FRIDAY -> "جمعه"
            else -> ""
        }
    }

    /**
     * Returns today's date formatted as day of week + day + month name without year (e.g. شنبه ۱۵ شهریور)
     */
    fun getTodayShamsiDayAndMonth(calendar: java.util.Calendar = java.util.Calendar.getInstance()): String {
        val gy = calendar.get(java.util.Calendar.YEAR)
        val gm = calendar.get(java.util.Calendar.MONTH) + 1
        val gd = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        val jalali = gregorianToJalali(gy, gm, gd)
        val dayOfWeek = getPersianDayOfWeekName(calendar)
        val mName = getPersianMonthName(jalali.month)
        return toPersianDigits("$dayOfWeek ${jalali.day} $mName")
    }

    /**
     * Formats time string to HH:mm without seconds (e.g. ۱۶:۱۲:۳۰ -> ۱۶:۱۲)
     */
    fun formatTimeWithoutSeconds(timeStr: String): String {
        if (timeStr.isEmpty()) return ""
        val clean = normalizeToEnglishDigits(timeStr)
        val parts = clean.split(":")
        return if (parts.size >= 2) {
            toPersianDigits("${parts[0]}:${parts[1]}")
        } else {
            toPersianDigits(timeStr)
        }
    }

    /**
     * Returns today's date in Solar Hijri (Shamsi) with Persian digits (e.g. ۱۴۰۳/۰۶/۱۶)
     */
    fun getTodayShamsiDate(separator: String = "/"): String {
        val jalali = getShamsiDateDaysAgo(0)
        return toPersianDigits(formatShamsiDate(jalali, separator))
    }

    /**
     * Returns today's date in human-readable Persian format (e.g. ۱۶ شهریور ۱۴۰۳)
     */
    fun getTodayShamsiDateReadable(): String {
        val jalali = getShamsiDateDaysAgo(0)
        val mName = getPersianMonthName(jalali.month)
        return toPersianDigits("${jalali.day} $mName ${jalali.year}")
    }

    /**
     * Converts Solar Hijri (Jalali) date to Gregorian date (exact 33-year cycle matching gregorianToJalali)
     */
    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): java.util.Date {
        val jyAdj = jy + 1595
        var days = -355668 + (365 * jyAdj) + ((jyAdj / 33) * 8) + (((jyAdj % 33) + 3) / 4) +
            jd + if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186

        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            gy += 100 * (--days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += ((days - 1) / 365)
            days = (days - 1) % 365
        }
        var gd = days + 1
        val isGregLeap = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
        val monthDays = intArrayOf(0, 31, if (isGregLeap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var gm = 1
        while (gm <= 12 && gd > monthDays[gm]) {
            gd -= monthDays[gm]
            gm++
        }

        val cal = java.util.Calendar.getInstance()
        cal.set(gy, gm - 1, gd, 12, 0, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.time
    }

    /**
     * Calculates approximate days elapsed from a Shamsi date string (e.g. 1403/06/01 or 14030601) to today
     */
    fun calculateDaysFromShamsiDate(dateStr: String): Int {
        val clean = normalizeToEnglishDigits(dateStr).replace("/", "").replace("-", "").trim()
        if (clean.length == 8) {
            val y = clean.substring(0, 4).toIntOrNull() ?: 1402
            val m = clean.substring(4, 6).toIntOrNull() ?: 1
            val d = clean.substring(6, 8).toIntOrNull() ?: 1
            val pastDate = jalaliToGregorian(y, m, d)
            val todayNoon = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 12)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val diffMs = todayNoon.timeInMillis - pastDate.time
            val days = kotlin.math.round(diffMs.toDouble() / 86_400_000.0).toInt()
            return days.coerceAtLeast(1)
        }
        return 365
    }

    /**
     * Returns today's date in Solar Hijri format (Alias for getTodayShamsiDate)
     */
    fun getCurrentShamsiDate(separator: String = "/"): String = getTodayShamsiDate(separator)

    /**
     * Returns Shamsi date for N days from today (e.g. 7 days, 30 days ahead)
     */
    fun getShamsiDateDaysFromNow(days: Int, separator: String = "/"): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.add(java.util.Calendar.DAY_OF_YEAR, days)
        val gy = calendar.get(java.util.Calendar.YEAR)
        val gm = calendar.get(java.util.Calendar.MONTH) + 1
        val gd = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        val jalali = gregorianToJalali(gy, gm, gd)
        return toPersianDigits(formatShamsiDate(jalali, separator))
    }

    /**
     * Returns timestamp in millis for N days from now at 10:00 AM
     */
    fun getTimestampDaysFromNow(days: Int): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.add(java.util.Calendar.DAY_OF_YEAR, days)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 10)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /**
     * Calculates days remaining until a Shamsi date string (e.g. 1403/08/15)
     * Returns > 0 for future dates, 0 for today, < 0 for overdue dates.
     */
    fun calculateDaysRemainingToShamsiDate(dateStr: String): Int {
        val clean = normalizeToEnglishDigits(dateStr).replace("/", "").replace("-", "").trim()
        if (clean.length == 8) {
            val y = clean.substring(0, 4).toIntOrNull() ?: 1403
            val m = clean.substring(4, 6).toIntOrNull() ?: 1
            val d = clean.substring(6, 8).toIntOrNull() ?: 1
            val targetDate = jalaliToGregorian(y, m, d)
            val todayNoon = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 12)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }

            val diffMs = targetDate.time - todayNoon.timeInMillis
            return kotlin.math.round(diffMs.toDouble() / 86_400_000.0).toInt()
        }
        return 0
    }

    /**
     * Converts a number to its Persian words representation (e.g. 26612500 -> بیست و شش میلیون و ششصد و دوازده هزار و پانصد)
     */
    fun numberToPersianWords(number: Long): String {
        if (number == 0L) return "صفر"
        if (number < 0) return "منفی " + numberToPersianWords(-number)

        val ones = arrayOf("", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه")
        val teens = arrayOf("ده", "یازده", "دوازده", "سیزده", "چهارده", "پانزده", "شانزده", "هفده", "هجده", "نوزده")
        val tens = arrayOf("", "", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود")
        val hundreds = arrayOf("", "یکصد", "دویست", "سیصد", "چهارصد", "پانصد", "ششصد", "هفتصد", "هشتصد", "نهصد")
        val thousands = arrayOf("", "هزار", "میلیون", "میلیارد", "تریلیون")

        fun convertThreeDigits(n: Int): String {
            val parts = mutableListOf<String>()
            val c = n / 100
            val r = n % 100
            if (c > 0) parts.add(hundreds[c])
            if (r in 10..19) {
                parts.add(teens[r - 10])
            } else {
                val t = r / 10
                val o = r % 10
                if (t > 0) parts.add(tens[t])
                if (o > 0) parts.add(ones[o])
            }
            return parts.joinToString(" و ")
        }

        var temp = number
        var scaleIdx = 0
        val groupParts = mutableListOf<String>()

        while (temp > 0) {
            val chunk = (temp % 1000).toInt()
            if (chunk > 0) {
                val chunkText = convertThreeDigits(chunk)
                val scaleText = thousands[scaleIdx]
                if (scaleText.isNotEmpty()) {
                    groupParts.add(0, "$chunkText $scaleText")
                } else {
                    groupParts.add(0, chunkText)
                }
            }
            temp /= 1000
            scaleIdx++
        }

        return groupParts.joinToString(" و ")
    }
}

/**
 * VisualTransformation that adds thousand separator commas (e.g. 100000000 -> 100,000,000)
 * while preserving cursor mapping accurately.
 */
class ThousandsSeparatorVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val originalText = text.text
        if (originalText.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        // Split integer and fractional part if any
        val hasDecimal = originalText.contains('.')
        val parts = originalText.split('.', limit = 2)
        val intPart = parts[0]
        val fracPart = if (parts.size > 1) parts[1] else null

        val isNegative = intPart.startsWith('-')
        val digitsOnly = if (isNegative) intPart.drop(1) else intPart

        // If not all digits in integer part, don't transform
        if (digitsOnly.isNotEmpty() && !digitsOnly.all { it.isDigit() }) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val formattedInt = StringBuilder()
        if (isNegative) formattedInt.append('-')

        val len = digitsOnly.length
        for (i in 0 until len) {
            formattedInt.append(digitsOnly[i])
            val remaining = len - 1 - i
            if (remaining > 0 && remaining % 3 == 0) {
                formattedInt.append(',')
            }
        }

        val formattedString = if (hasDecimal) {
            "$formattedInt.${fracPart ?: ""}"
        } else {
            formattedInt.toString()
        }

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                if (offset <= 0) return 0
                if (offset > originalText.length) return formattedString.length

                val prefixLen = if (isNegative) 1 else 0
                if (offset <= prefixLen) return offset

                val digitOffset = (offset - prefixLen).coerceAtMost(len)
                var commasBefore = 0
                for (i in 0 until digitOffset) {
                    val remaining = len - 1 - i
                    if (remaining > 0 && remaining % 3 == 0) {
                        commasBefore++
                    }
                }
                val transformedOffset = prefixLen + digitOffset + commasBefore
                if (offset > prefixLen + len) {
                    val extra = offset - (prefixLen + len)
                    return (transformedOffset + extra).coerceAtMost(formattedString.length)
                }
                return transformedOffset.coerceAtMost(formattedString.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                if (offset <= 0) return 0
                if (offset >= formattedString.length) return originalText.length

                var originalOffset = 0
                for (i in 0 until offset.coerceAtMost(formattedString.length)) {
                    if (formattedString[i] != ',') {
                        originalOffset++
                    }
                }
                return originalOffset.coerceIn(0, originalText.length)
            }
        }

        return TransformedText(AnnotatedString(formattedString), offsetMapping)
    }
}
