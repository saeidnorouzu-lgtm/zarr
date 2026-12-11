package com.example.data.model

data class EconomicEvent(
    val eventId: Int,
    val category: String = "",
    val countryId: Int = 0,
    val currency: String = "",
    val description: String = "",
    val eventMetaTitle: String = "",
    val eventTranslated: String = "",
    val importance: String = "", // "high", "medium", "low"
    val longName: String = "",
    val shortName: String = "",
    val pageLink: String = "",
    val source: String = "",
    val sourceUrl: String = "",
    val eventType: String = "", // "pmi", "report", "speech", etc.
    val eventCycleSuffix: String = "" // "YoY", "MoM", "QoQ", "WoW"
)

data class EconomicOccurrence(
    val occurrenceId: Long = 0,
    val eventId: Int = 0,
    val occurrenceTime: String = "", // "2026-08-31T14:30:00Z"
    val actual: Double? = null,
    val forecast: Double? = null,
    val previous: Double? = null,
    val previousRevisedFrom: Double? = null,
    val unit: String = "", // "%", "K", "M", "B"
    val precision: Int = 1,
    val preliminary: Boolean = false,
    val actualToForecast: String = "neutral", // "positive", "negative", "neutral"
    val revisedToPrevious: String = "neutral",
    val referencePeriod: String = "" // "Jul", "Aug", "Q1", "Q2"
)

data class EconomicCalendarItem(
    val occurrenceId: Long,
    val eventId: Int,
    val title: String,
    val longName: String,
    val currency: String,
    val countryFlag: String,
    val countryNameFa: String,
    val importance: String, // "high", "medium", "low"
    val category: String,
    val categoryFa: String,
    val description: String,
    val occurrenceTimeUtc: String,
    val timeIran: String, // "18:00"
    val dateShamsi: String, // "1405/06/10"
    val dayOfWeekFa: String, // "دوشنبه"
    val actual: Double?,
    val forecast: Double?,
    val previous: Double?,
    val previousRevisedFrom: Double?,
    val unit: String,
    val precision: Int,
    val actualToForecast: String,
    val referencePeriod: String,
    val source: String,
    val sourceUrl: String,
    val isReleased: Boolean,
    val impactOnGoldSummary: String
)
