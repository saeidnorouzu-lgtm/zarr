package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun subscription_active_today() {
    // Current date: 2026-10-12
    val todayMs = 1791823782000L // 2026-10-12
    assertFalse(com.example.data.util.SubscriptionManager.isSubscriptionExpired(todayMs))
  }

  @Test
  fun subscription_expires_exactly_one_year_later() {
    // 2027-10-13 (1 year and 1 day later)
    val afterOneYearMs = 1823472000000L
    assertTrue(com.example.data.util.SubscriptionManager.isSubscriptionExpired(afterOneYearMs))
    assertEquals("لطفا برای تمدید سالانه اشتراک اقدام نمایید", com.example.data.util.SubscriptionManager.EXPIRED_MESSAGE)
  }
}
