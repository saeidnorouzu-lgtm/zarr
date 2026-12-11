package com.example.data.alert

import androidx.compose.ui.graphics.Color

data class ProminentPersonality(
    val username: String,
    val displayName: String,
    val roleTitle: String,
    val imageUrl: String,
    val backupImageUrl: String,
    val fallbackInitials: String,
    val ringGradient: List<Color>,
    val searchKeywords: List<String> = emptyList()
)

object PersonalityCatalog {
    val ALL_PERSONALITIES = listOf(
        ProminentPersonality(
            username = "elonmusk",
            displayName = "Elon Musk",
            roleTitle = "ایلان ماسک",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/elon%20musk.jpg",
            backupImageUrl = "https://unavatar.io/x/elonmusk",
            fallbackInitials = "EM",
            ringGradient = listOf(Color(0xFF00C6FF), Color(0xFF0072FF)),
            searchKeywords = listOf("elonmusk", "elon musk", "ایلان ماسک", "ماسک", "elon")
        ),
        ProminentPersonality(
            username = "cz_binance",
            displayName = "CZ Binance",
            roleTitle = "چانگ‌پنگ ژائو",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/cz%20binance.jpg",
            backupImageUrl = "https://unavatar.io/x/cz_binance",
            fallbackInitials = "CZ",
            ringGradient = listOf(Color(0xFFF7931A), Color(0xFFFFD700)),
            searchKeywords = listOf("cz_binance", "cz", "binance", "چانگ‌پنگ ژائو", "چانگ پنگ ژائو", "بایننس", "سی زی")
        ),
        ProminentPersonality(
            username = "drpezeshkian",
            displayName = "دکتر پزشکیان",
            roleTitle = "مسعود پزشکیان",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/pezeshkian.jpg",
            backupImageUrl = "https://unavatar.io/x/drpezeshkian",
            fallbackInitials = "پزشکیان",
            ringGradient = listOf(Color(0xFF00B09B), Color(0xFF96C93D)),
            searchKeywords = listOf("drpezeshkian", "pezeshkian", "پزشکیان", "مسعود پزشکیان")
        ),
        ProminentPersonality(
            username = "DrSaeedJalili",
            displayName = "سعید جلیلی",
            roleTitle = "دکتر سعید جلیلی",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/jalili.jpg",
            backupImageUrl = "https://unavatar.io/x/DrSaeedJalili",
            fallbackInitials = "جلیلی",
            ringGradient = listOf(Color(0xFF4CA1AF), Color(0xFF2C3E50)),
            searchKeywords = listOf("drsaeedjalili", "jalili", "سعید جلیلی", "جلیلی")
        ),
        ProminentPersonality(
            username = "araghchi",
            displayName = "عباس عراقچی",
            roleTitle = "سید عباس عراقچی",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/aragchi.jpg",
            backupImageUrl = "https://unavatar.io/x/araghchi",
            fallbackInitials = "عراقچی",
            ringGradient = listOf(Color(0xFFDECBA4), Color(0xFF3E5151)),
            searchKeywords = listOf("araghchi", "aragchi", "عراقچی", "سید عباس عراقچی", "عباس عراقچی")
        ),
        ProminentPersonality(
            username = "mb_ghalibaf",
            displayName = "قالیباف",
            roleTitle = "محمدباقر قالیباف",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/galibaf.jpg",
            backupImageUrl = "https://unavatar.io/x/mb_ghalibaf",
            fallbackInitials = "قالیباف",
            ringGradient = listOf(Color(0xFFC33764), Color(0xFF1D2671)),
            searchKeywords = listOf("mb_ghalibaf", "ghalibaf", "قالیباف", "محمدباقر قالیباف", "محمد باقر قالیباف")
        ),
        ProminentPersonality(
            username = "s_m_marandi",
            displayName = "سید محمد مرندی",
            roleTitle = "تحلیل‌گر و کارشناس ارشد",
            imageUrl = "https://zarafzar.s3.ir-thr-at1.arvanstorage.ir/avatar/s_m_marandi.jpg",
            backupImageUrl = "https://unavatar.io/x/s_m_marandi",
            fallbackInitials = "مرندی",
            ringGradient = listOf(Color(0xFF38EF7D), Color(0xFF11998E)),
            searchKeywords = listOf("s_m_marandi", "marandi", "مرندی", "سید محمد مرندی", "محمد مرندی")
        ),
        ProminentPersonality(
            username = "Iran_GOV",
            displayName = "اطلاع‌رسانی دولت",
            roleTitle = "پایگاه رسمی دولت ایران",
            imageUrl = "https://unavatar.io/x/Iran_GOV",
            backupImageUrl = "https://unavatar.io/x/Iran_GOV",
            fallbackInitials = "دولت",
            ringGradient = listOf(Color(0xFFFFB75E), Color(0xFFED8F03)),
            searchKeywords = listOf("iran_gov", "اطلاع‌رسانی دولت", "پاد", "سخنگوی دولت", "دولت ایران")
        )
    )

    fun findByUsername(username: String): ProminentPersonality? {
        val clean = username.trim().removePrefix("@").removePrefix("x_")
        return ALL_PERSONALITIES.firstOrNull { it.username.equals(clean, ignoreCase = true) }
    }
}
