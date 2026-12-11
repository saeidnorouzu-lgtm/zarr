package com.example.data.model

data class NewsItem(
    val id: String,
    val title: String,
    val content: String,
    val aiTranslation: String = "",
    val aiAnalysis: String = "",
    val keywords: List<String> = emptyList(),
    val category: String = "uncategorized",
    val platform: String = "web",
    val source: String = "",
    val timestamp: Long = 0L,
    val date: String = "",
    val url: String = "",
    val images: List<String> = emptyList(),
    val aiScore: Double? = null
) {
    val categoryTitle: String
        get() = when (category.lowercase()) {
            "commodities" -> "طلا و فلزات"
            "crypto" -> "رمزارز"
            "forex" -> "ارز و فارکس"
            "markets" -> "بازارهای مالی"
            "economy" -> "اقتصاد کلان"
            "iran" -> "ایران"
            "world" -> "جهان"
            "technology" -> "فناوری و AI"
            else -> "عمومی"
        }

    val sourceFormatted: String
        get() {
            var s = source
            if (s.startsWith("tg_")) s = s.removePrefix("tg_")
            if (s.startsWith("x_")) s = "@" + s.removePrefix("x_")
            return when (s) {
                "investing_commodities" -> "Investing (کالا و طلا)"
                "investing_crypto" -> "Investing (کریپتو)"
                "investing_economy" -> "Investing (اقتصاد)"
                "ft_markets" -> "فایننشال تایمز"
                "ecoiran_webtv" -> "اکوایران"
                "eghtesadonline" -> "اقتصاد آنلاین"
                "eghtesadnews_com" -> "اقتصاد نیوز"
                "presstv" -> "پرس تی‌وی"
                "bbcpersian" -> "بی‌بی‌سی"
                "fxstreetforex", "@fxstreetnews" -> "اف‌ایکس استریت"
                "@drpezeshkian" -> "مسعود پزشکیان"
                "@araghchi" -> "عباس عراقچی"
                "@mb_ghalibaf" -> "محمدباقر قالیباف"
                "@drsaeedjalili" -> "سعید جلیلی"
                "@elonmusk" -> "ایلان ماسک"
                "@cz_binance" -> "چانگ‌پنگ ژائو (CZ)"
                "@s_m_marandi" -> "سید محمد مرندی"
                "@iran_gov" -> "پایگاه اطلاع‌رسانی دولت"
                "@federalreserve" -> "فدرال رزرو"
                "@secgov" -> "کمیسیون بورس آمریکا (SEC)"
                "@ustreasury" -> "خزانه‌داری آمریکا"
                "@ecb" -> "بانک مرکزی اروپا (ECB)"
                "@glassnode" -> "گلس‌نود (Glassnode)"
                "@bitcoin" -> "بیت‌کوین (Bitcoin)"
                "@china_v7" -> "اخبار چین"
                else -> s.ifEmpty { "منبع بازار" }
            }
        }
}

data class NewsApiResponse(
    val status: String,
    val totalItems: Int,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
    val data: List<NewsItem>,
    val errorMessage: String? = null
)
