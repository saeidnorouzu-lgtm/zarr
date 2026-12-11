package com.example.data.util

/**
 * استخراج حروف اول نام و نام خانوادگی برای آیکون پروفایل کاربر
 * در زبان فارسی و انگلیسی:
 * - اگر نام حداقل دو بخش داشته باشد (نام + نام خانوادگی): حرف اول نام و حرف اول نام خانوادگی
 *   مثال فارسی: "سعید نوروزی" -> "س ن"
 *   مثال انگلیسی: "Saeed Norouzi" -> "SN"
 * - اگر نام تک بخشی باشد: حرف اول آن نام
 * - در صورت خالی بودن: برگرداندن حرف اول نام پیش‌فرض
 */
object UserInitialsUtil {

    fun computeUserInitials(fullName: String?, defaultFallback: String = "کاربر مهمان"): String {
        val clean = fullName?.trim() ?: ""
        if (clean.isBlank() || clean == "کاربر مهمان" || clean == "کاربر") {
            return "ツ"
        }
        val target = clean
        val parts = target.split(Regex("\\s+")).filter { it.isNotBlank() }

        return when {
            parts.size >= 2 -> {
                val firstChar = parts.first().firstOrNull() ?: ' '
                val lastChar = parts.last().firstOrNull() ?: ' '
                if (isLatinLetter(firstChar)) {
                    "${firstChar.uppercaseChar()}${lastChar.uppercaseChar()}"
                } else {
                    "$firstChar $lastChar"
                }
            }
            parts.size == 1 -> {
                val word = parts[0]
                val firstChar = word.firstOrNull() ?: return "ツ"
                if (isLatinLetter(firstChar)) {
                    word.take(2).uppercase()
                } else {
                    firstChar.toString()
                }
            }
            else -> "ツ"
        }
    }

    private fun isLatinLetter(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')
}
