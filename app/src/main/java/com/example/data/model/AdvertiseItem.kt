package com.example.data.model

/**
 * مدل داده تبلیغات دریافتی از سرور
 */
data class AdvertiseItem(
    val id: Int,
    val title: String,
    val imageUrl: String,
    val targetUrl: String,
    val currentViews: Int = 0,
    val maxViews: Int = 0,
    val viewToken: String = ""
)
