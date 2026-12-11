package com.example.data.model

enum class GoldType(val title: String, val defaultCarat: Int) {
    GOLD_18K("طلای ۱۸ عیار", 750),
    GOLD_24K("طلای ۲۴ عیار", 999),
    GOLD_NO_WAGE("طلای بدون اجرت", 750),
    GOLD_MELTED("طلای آبشده", 750),
    GOLD_INGOT("شمش طلا", 999),
    COIN("انواع سکه", 900)
}

enum class CoinType(
    val title: String,
    val defaultWeight: Double,
    val defaultPrice: Long,
    val carat: Int = 900,
    val symbolKey: String = ""
) {
    EMAMI("سکه امامی (طرح جدید)", 8.133, 68_500_000L, 900, "coin"),
    BAHAR_AZADI("سکه بهار آزادی (طرح قدیم)", 8.133, 62_200_000L, 900, "bahar"),
    HALF_COIN("نیم سکه بهار آزادی", 4.066, 36_400_000L, 900, "nim"),
    QUARTER_COIN("ربع سکه بهار آزادی", 2.033, 24_350_000L, 900, "rob"),
    GRAM_COIN("سکه گرمی بانک مرکزی", 1.016, 8_500_000L, 900, "geram"),
    PARSIAN("سکه پارسیان (عیار ۷۵۰)", 1.0, 23_100_000L, 750, "gold18");

    companion object {
        /**
         * نگاشت قطعی کلید/شناسه ذخیره شده به نوع سکه (پشتیبانی از نام enum، کلید کیف پول و کلید نماد بازار)
         */
        fun fromKey(rawKey: String?): CoinType? {
            val clean = rawKey?.trim()?.uppercase().orEmpty()
            if (clean.isEmpty() || clean == "COIN") return null
            return when (clean) {
                "EMAMI", "COIN_EMAMI", "FULL_COIN" -> EMAMI
                "BAHAR_AZADI", "COIN_BAHAR", "BAHAR", "BAHAR_COIN" -> BAHAR_AZADI
                "HALF_COIN", "COIN_NIM", "NIM", "HALF" -> HALF_COIN
                "QUARTER_COIN", "COIN_ROB", "ROB", "QUARTER" -> QUARTER_COIN
                "GRAM_COIN", "COIN_GERAM", "COIN_GERAMI", "GERAM", "GERAMI", "GERAMI_COIN", "COIN_GRAM" -> GRAM_COIN
                "PARSIAN", "COIN_PARSIAN" -> PARSIAN
                else -> runCatching { valueOf(clean) }.getOrNull()
            }
        }

        /**
         * مرجع واحد تشخیص نوع سکه: ابتدا کلید/شناسه ثابت (coinTypeKey / goldTypeKey)
         * و تنها در نبود شناسه، تطبیق متنی با ترتیب دقیق و ایمن.
         */
        fun resolve(
            coinTypeKey: String? = null,
            goldTypeKey: String? = null,
            title: String? = null,
            carat: Int = 0
        ): CoinType? {
            fromKey(coinTypeKey)?.let { return it }
            fromKey(goldTypeKey)?.let { return it }
            val t = title?.trim().orEmpty()
            if (t.isNotEmpty()) {
                return when {
                    t.contains("پارسیان") -> PARSIAN
                    t.contains("نیم") -> HALF_COIN
                    t.contains("ربع") -> QUARTER_COIN
                    t.contains("گرمی") || t.contains("گرامی") -> GRAM_COIN
                    t.contains("امامی") || t.contains("طرح جدید") -> EMAMI
                    t.contains("بهار") || t.contains("آزادی") || t.contains("طرح قدیم") -> BAHAR_AZADI
                    t.contains("تمام") -> EMAMI
                    else -> if (carat == 750) PARSIAN else null
                }
            }
            return if (carat == 750) PARSIAN else null
        }

        fun findMarketItem(coinType: CoinType, marketItems: List<MarketItem>): MarketItem? {
            return when (coinType) {
                PARSIAN -> marketItems.firstOrNull {
                    it.id == "gold18" || it.id == "gold_18k" || it.symbolKey == "gold18" || it.symbolKey == "gold_18k"
                }
                EMAMI -> marketItems.firstOrNull {
                    it.id == "coin" || it.id == "full_coin" || it.symbolKey == "coin" || it.symbolKey == "full_coin"
                }
                BAHAR_AZADI -> marketItems.firstOrNull {
                    it.id == "bahar" || it.id == "bahar_coin" || it.symbolKey == "bahar" || it.symbolKey == "bahar_coin"
                }
                HALF_COIN -> marketItems.firstOrNull {
                    it.id == "nim" || it.id == "half_coin" || it.symbolKey == "nim" || it.symbolKey == "half_coin"
                }
                QUARTER_COIN -> marketItems.firstOrNull {
                    it.id == "rob" || it.id == "quarter_coin" || it.symbolKey == "rob" || it.symbolKey == "quarter_coin"
                }
                GRAM_COIN -> marketItems.firstOrNull {
                    it.id == "geram" || it.id == "gerami" || it.id == "gerami_coin" || it.id == "gram_coin" || it.id == "coin_gram" ||
                        it.symbolKey == "geram" || it.symbolKey == "gerami" || it.symbolKey == "gerami_coin" || it.symbolKey == "gram_coin" || it.symbolKey == "coin_gram" ||
                        it.title.contains("گرمی")
                }
            }
        }

        fun resolveMarketPrice(
            coinType: CoinType,
            marketItems: List<MarketItem>,
            fallback18kPrice: Long = 0L,
            useDefaultFallback: Boolean = true
        ): Long {
            val live = findMarketItem(coinType, marketItems)
                ?.price
                ?.takeIf { it > 0.0 }
                ?.let { com.example.data.util.MoneyMath.tomanFromDoubleOrZero(it) }
                ?.takeIf { it > 0L }
            if (live != null) return live
            if (coinType == PARSIAN && fallback18kPrice > 0L) return fallback18kPrice
            if (!useDefaultFallback) return 0L
            val fromSymbols = MarketSymbols.ALL_SYMBOLS
                .firstOrNull { it.key == coinType.symbolKey }
                ?.defaultPrice
                ?.takeIf { it > 0.0 }
                ?.let { com.example.data.util.MoneyMath.tomanFromDoubleOrZero(it) }
                ?.takeIf { it > 0L }
            return fromSymbols ?: coinType.defaultPrice
        }
    }
}

data class GoldCalculationInput(
    val goldPricePerGram: Double = 23100000.0, // قیمت هر گرم طلا (تومان)
    val weight: Double = 13.0,                  // وزن (گرم)
    val goldType: GoldType = GoldType.GOLD_18K, // نوع طلا
    val carat: Int = 750,                       // عیار (750, 900, 999)
    val wagePercent: Double = 8.0,              // اجرت ساخت (%)
    val profitPercent: Double = 7.0,            // سود فروشنده (%)
    val taxPercent: Double = 10.0,              // ارزش افزوده / مالیات (%)
    val wageFixedAmount: Double = 0.0           // مبلغ ثابت اجرت (اختیاری)
)

data class GoldCalculationResult(
    val finalSellPrice: Long,                   // پرداختی بابت خرید (قیمت نهایی خرید مشتری - تومان صحیح)
    val finalBuyPrice: Long,                    // دریافتی بابت فروش (قیمت فروش طلا توسط مشتری - تومان صحیح)
    val rawGoldValue: Long,                     // قیمت طلا (وزن × قیمت هر گرم - تومان صحیح)
    val wageAmount: Long,                       // اجرت ساخت (قیمت طلا × %اجرت - تومان صحیح)
    val profitAmount: Long,                     // سود فروشنده ((قیمت طلا + اجرت) × %سود - تومان صحیح)
    val taxAmount: Long,                        // ارزش افزوده ((سود + اجرت) × %مالیات - تومان صحیح)
    val rawGoldPricePerGram: Long = 0L,
    val weight: Double = 0.0,
    val wagePercent: Double = 0.0,
    val profitPercent: Double = 0.0,
    val taxPercent: Double = 0.0,
    val grossWeight: Double = 0.0,
    val stoneDeductionWeight: Double = 0.0,
    val accessoriesPrice: Long = 0L,
    val discountAmount: Long = 0L
)

enum class PriceStatus(val title: String) {
    VALID("معتبر (زنده)"),
    STALE("قدیمی (کش)"),
    SAMPLE("نرخ پیش‌فرض / نمونه"),
    UNAVAILABLE("ناموجود")
}

data class MarketItem(
    val id: String,
    val title: String,
    val price: Double,
    val priceFormatted: String,
    val changePercent: Double,
    val sparklinePoints: List<Float>,
    val iconType: MarketIconType,
    val currency: String = "تومان",
    val symbolKey: String = "",
    val status: PriceStatus = PriceStatus.SAMPLE,
    val sourceTimestamp: Long = 0L,
    val fetchTimestamp: Long = 0L,
    val changeAmount: Double = 0.0
) {
    val effectiveChangeAmount: Double
        get() = if (changeAmount != 0.0) {
            changeAmount
        } else if (changePercent != 0.0 && price > 0) {
            val openPrice = price / (1.0 + (changePercent / 100.0))
            price - openPrice
        } else {
            0.0
        }
}

enum class MarketIconType {
    QUARTER_COIN,
    HALF_COIN,
    FULL_COIN,
    BITCOIN,
    GOLD_BAR,
    USD,
    EUR,
    OIL,
    SILVER,
    ETHEREUM,
    TETHER
}

enum class NavigationTab {
    HOME,
    MARKET,
    CALCULATOR,
    WALLET,
    SETTINGS,
    INVOICES,
    CUSTOMERS,
    INVENTORY
}
