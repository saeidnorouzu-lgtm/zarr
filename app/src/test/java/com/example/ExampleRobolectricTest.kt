package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("زرنگر", appName)
  }

  @Test
  fun `verify decimal precision formatting`() {
    assertEquals("7.05%", com.example.ui.components.PersianFormatters.formatPercent(7.05))
    assertEquals("7%", com.example.ui.components.PersianFormatters.formatPercent(7.0))
    assertEquals("0.05%", com.example.ui.components.PersianFormatters.formatPercent(0.05))
    assertEquals("۷.۰۵٪", com.example.ui.components.PersianFormatters.formatPercent(7.05, usePersianDigits = true))
  }

  @Test
  fun `verify gold calculation formula logic`() {
    val price = 18981000.0
    val weight = 13.0
    val carat = 750
    val profitPercent = 1.0

    val rawGold = price * weight * (carat.toDouble() / 750.0)
    val profit = rawGold * (profitPercent / 100.0)
    val finalSell = rawGold + profit

    assertEquals(246753000.0, rawGold, 0.01)
    assertEquals(2467530.0, profit, 0.01)
    assertEquals(249220530.0, finalSell, 0.01)
  }

  @Test
  fun `verify empty customer name and phone check logic`() {
    fun isWithoutCustomer(name: String, phone: String): Boolean {
      return name.trim().isEmpty() && phone.trim().isEmpty()
    }

    // Both empty or whitespace -> triggers registration without customer confirmation
    assertEquals(true, isWithoutCustomer("", ""))
    assertEquals(true, isWithoutCustomer("   ", ""))
    assertEquals(true, isWithoutCustomer("", "   "))
    assertEquals(true, isWithoutCustomer("   ", "   "))

    // If either name or phone is provided -> does not trigger without customer confirmation
    assertEquals(false, isWithoutCustomer("علی رضایی", ""))
    assertEquals(false, isWithoutCustomer("", "09123456789"))
    assertEquals(false, isWithoutCustomer("علی رضایی", "09123456789"))
  }

  @Test
  fun `verify multi-installment serialization and balance calculation`() {
    val totalRemaining = 10_000_000L // 10 million Tomans
    val count = 3
    val amounts = com.example.data.util.MoneyMath.splitInstallmentsExact(totalRemaining, count)

    val installments = amounts.mapIndexed { idx, amt ->
      val i = idx + 1
      com.example.data.model.InvoiceInstallment(
        installmentNumber = i,
        amount = amt,
        dueDateShamsi = "1403/0${i + 7}/15"
      )
    }

    assertEquals(3, installments.size)
    assertEquals(totalRemaining, installments.sumOf { it.amount })

    // Test JSON serialization & deserialization
    val json = com.example.data.model.InvoiceInstallment.listToJson(installments)
    val parsed = com.example.data.model.InvoiceInstallment.listFromJson(json)

    assertEquals(3, parsed.size)
    assertEquals(1, parsed[0].installmentNumber)
    assertEquals(3_333_333L, parsed[0].amount)
    assertEquals("1403/08/15", parsed[0].dueDateShamsi)
    assertEquals(3_333_334L, parsed[2].amount)
    assertEquals(totalRemaining, parsed.sumOf { it.amount })
  }

  @Test
  fun `verify app database initialization and cheque dao operations`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = com.example.data.db.AppDatabase.getInstance(context)
    val dao = db.chequeDao()
    org.junit.Assert.assertNotNull(dao)

    val sampleCheque = com.example.data.db.ChequeEntity(
      type = com.example.data.db.ChequeEntity.TYPE_RECEIVABLE,
      chequeNumber = "1234567890123456",
      bankName = "بانک ملی",
      accountHolder = "خریدار تستی",
      amount = 50_000_000L,
      issueDateShamsi = "1403/08/10",
      dueDateShamsi = "1403/08/25",
      dueTimestamp = 1731600000000L,
      status = com.example.data.db.ChequeEntity.STATUS_IN_PROGRESS,
      hasAlarm = true,
      alarmDaysBefore = 1,
      description = "خرید سرویس طلا"
    )
    val id = dao.insertCheque(sampleCheque)
    org.junit.Assert.assertTrue(id > 0)

    val loaded = dao.getChequeById(id)
    org.junit.Assert.assertNotNull(loaded)
    assertEquals("1234567890123456", loaded?.chequeNumber)
    assertEquals(50_000_000L, loaded?.amount ?: 0L)

    dao.deleteChequeById(id)
    val afterDelete = dao.getChequeById(id)
    org.junit.Assert.assertNull(afterDelete)
  }
}
