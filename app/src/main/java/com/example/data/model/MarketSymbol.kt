package com.example.data.model

enum class SymbolCategory(val title: String) {
    GOLD_AND_COIN("طلا و سکه"),
    CURRENCY("ارزهای بین‌المللی"),
    COMMODITY("کالاها"),
    CRYPTO("کریپتو")
}

data class MarketSymbolInfo(
    val key: String,
    val title: String,
    val category: SymbolCategory,
    val unit: String = "تومان",
    val defaultPrice: Double,
    val iconType: MarketIconType,
    val isHiddenUntilLive: Boolean = false
)

object MarketSymbols {
    val ALL_SYMBOLS = listOf(
        MarketSymbolInfo(
            key = "gold18",
            title = "طلای ۱۸ عیار",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان / گرم",
            defaultPrice = 23100000.0,
            iconType = MarketIconType.GOLD_BAR
        ),
        MarketSymbolInfo(
            key = "gold24",
            title = "طلای ۲۴ عیار",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان / گرم",
            defaultPrice = 26421700.0,
            iconType = MarketIconType.GOLD_BAR
        ),
        MarketSymbolInfo(
            key = "mesghal",
            title = "مثقال طلا",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان / مثقال",
            defaultPrice = 85840000.0,
            iconType = MarketIconType.GOLD_BAR
        ),
        MarketSymbolInfo(
            key = "coin",
            title = "سکه امامی",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان",
            defaultPrice = 68500000.0,
            iconType = MarketIconType.FULL_COIN
        ),
        MarketSymbolInfo(
            key = "bahar",
            title = "سکه بهار آزادی",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان",
            defaultPrice = 62200000.0,
            iconType = MarketIconType.FULL_COIN
        ),
        MarketSymbolInfo(
            key = "nim",
            title = "نیم سکه",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان",
            defaultPrice = 36400000.0,
            iconType = MarketIconType.HALF_COIN
        ),
        MarketSymbolInfo(
            key = "rob",
            title = "ربع سکه",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان",
            defaultPrice = 24350000.0,
            iconType = MarketIconType.QUARTER_COIN
        ),
        MarketSymbolInfo(
            key = "geram",
            title = "سکه گرمی",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "تومان",
            defaultPrice = 0.0,
            iconType = MarketIconType.QUARTER_COIN,
            isHiddenUntilLive = true
        ),
        MarketSymbolInfo(
            key = "ons",
            title = "انس طلا",
            category = SymbolCategory.GOLD_AND_COIN,
            unit = "دلار",
            defaultPrice = 2935.40,
            iconType = MarketIconType.GOLD_BAR
        ),
        MarketSymbolInfo(
            key = "dollar",
            title = "دلار",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 89500.0,
            iconType = MarketIconType.USD
        ),
        MarketSymbolInfo(
            key = "eur",
            title = "یورو",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 96200.0,
            iconType = MarketIconType.EUR
        ),
        MarketSymbolInfo(
            key = "aed",
            title = "درهم امارات",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 24400.0,
            iconType = MarketIconType.USD
        ),
        MarketSymbolInfo(
            key = "try",
            title = "لیر ترکیه",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 2480.0,
            iconType = MarketIconType.USD
        ),
        MarketSymbolInfo(
            key = "pond",
            title = "پوند انگلیس",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 0.0,
            iconType = MarketIconType.USD,
            isHiddenUntilLive = true
        ),
        MarketSymbolInfo(
            key = "yuan",
            title = "یوان چین",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 0.0,
            iconType = MarketIconType.USD,
            isHiddenUntilLive = true
        ),
        MarketSymbolInfo(
            key = "rubl",
            title = "روبل روسیه",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 0.0,
            iconType = MarketIconType.USD,
            isHiddenUntilLive = true
        ),
        MarketSymbolInfo(
            key = "dinar",
            title = "دینار عراق",
            category = SymbolCategory.CURRENCY,
            unit = "تومان",
            defaultPrice = 0.0,
            iconType = MarketIconType.USD,
            isHiddenUntilLive = true
        ),
        MarketSymbolInfo(
            key = "bourse",
            title = "بورس",
            category = SymbolCategory.COMMODITY,
            unit = "واحد شاخص",
            defaultPrice = 2145800.0,
            iconType = MarketIconType.GOLD_BAR
        ),
        MarketSymbolInfo(
            key = "silver_ons",
            title = "انس نقره",
            category = SymbolCategory.COMMODITY,
            unit = "دلار",
            defaultPrice = 32.85,
            iconType = MarketIconType.SILVER
        ),
        MarketSymbolInfo(
            key = "silver999",
            title = "نقره ۹۹۹",
            category = SymbolCategory.COMMODITY,
            unit = "تومان / گرم",
            defaultPrice = 96500.0,
            iconType = MarketIconType.SILVER
        ),
        MarketSymbolInfo(
            key = "oil",
            title = "نفت",
            category = SymbolCategory.COMMODITY,
            unit = "دلار / بشکه",
            defaultPrice = 74.20,
            iconType = MarketIconType.OIL
        ),
        MarketSymbolInfo(
            key = "bitcoin",
            title = "بیت کوین",
            category = SymbolCategory.CRYPTO,
            unit = "دلار",
            defaultPrice = 64229.25,
            iconType = MarketIconType.BITCOIN
        ),
        MarketSymbolInfo(
            key = "ethereum",
            title = "اتریوم",
            category = SymbolCategory.CRYPTO,
            unit = "دلار",
            defaultPrice = 3490.50,
            iconType = MarketIconType.ETHEREUM
        ),
        MarketSymbolInfo(
            key = "tether",
            title = "تتر",
            category = SymbolCategory.CRYPTO,
            unit = "تومان",
            defaultPrice = 89800.0,
            iconType = MarketIconType.TETHER
        ),
        MarketSymbolInfo(
            key = "xaut",
            title = "تتر گلد",
            category = SymbolCategory.CRYPTO,
            unit = "تتر",
            defaultPrice = 2936.10,
            iconType = MarketIconType.GOLD_BAR
        )
    )

    fun getSymbolInfo(key: String): MarketSymbolInfo {
        return ALL_SYMBOLS.find { it.key == key } ?: ALL_SYMBOLS[0]
    }

    fun findByKeyOrTitle(query: String): MarketSymbolInfo? {
        val clean = query.trim().lowercase()
        return ALL_SYMBOLS.find { it.key.equals(clean, ignoreCase = true) || it.title.contains(clean, ignoreCase = true) }
    }
}
