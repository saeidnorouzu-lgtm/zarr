package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.util.ProductImageStorage
import com.example.ui.components.UnifiedBackupRestoreModalDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * تست‌های Compose UI برای UnifiedBackupRestoreModalDialog:
 * ۱) نمایش هشدار واضح فارسی برای فایل پشتیبان ZIP ناقص (تعداد تصاویر گم‌شده از manifest) پیش از تأیید Restore
 * ۲) قفل ماندن رابط کاربری تا پایان واقعی Job بازیابی + استخراج و اعتبارسنجی مجدد فایل در تلاش مجدد پس از شکست
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarBackupDialogHardeningUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var vm: GoldCalculatorViewModel

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        clearAppStorage()
        db = AppDatabase.getInstance(app)
        withContext(Dispatchers.IO) { db.clearAllTables() }
        vm = GoldCalculatorViewModel(app)
    }

    @After
    fun tearDown() = runBlocking {
        if (::vm.isInitialized) {
            vm.onBeforeRestoreDbCommitForTest = null
            vm.onAfterRestoreCommitForTest = null
        }
        if (::db.isInitialized) {
            runCatching { withContext(Dispatchers.IO) { db.clearAllTables() } }
        }
        clearAppStorage()
    }

    private fun clearAppStorage() {
        runCatching { ProductImageStorage.getImagesDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getThumbsDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getStagingRootDir(app).deleteRecursively() }
        runCatching { File(app.cacheDir, "backups").deleteRecursively() }
    }

    private fun saveTestWebp(seed: Int): String {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.setPixel(0, 0, Color.rgb((seed * 29) and 0xFF, (seed * 53) and 0xFF, (seed * 97) and 0xFF))
        bmp.setPixel(63, 63, Color.rgb((seed * 71) and 0xFF, (seed * 41) and 0xFF, (seed * 19) and 0xFF))
        val baos = ByteArrayOutputStream()
        bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        return ProductImageStorage.saveWebpBytesContentAddressed(app, baos.toByteArray())!!
    }

    private fun makeItem(title: String, barcode: String, imageUri: String): GoldItemEntity =
        GoldItemEntity(
            barcode = barcode,
            title = title,
            goldType = "انگشتر",
            weight = 3.5,
            carat = 750,
            netWeight = 3.5,
            wagePercent = 7.0,
            profitPercent = 7.0,
            status = GoldItemEntity.STATUS_AVAILABLE,
            imageUri = imageUri,
            quantity = 1,
            location = GoldItemEntity.LOCATION_SHOWCASE,
            isActive = true
        )

    @Test
    fun composeUi_incompleteZipBackup_displaysPersianWarningWithMissingCountBeforeRestore() {
        val zipFile = File(app.cacheDir, "ui_incomplete_warning.zip")
        val inspected = runBlocking {
            val okRef = saveTestWebp(901)
            db.inventoryDao().insertItem(makeItem("انگشتر سالم", "UI-OK-1", okRef))
            db.inventoryDao().insertItem(makeItem("گردنبند گم‌شده ۱", "UI-MISS-1", "${ProductImageStorage.IMAGES_DIR_NAME}/img_ui_missing_1.webp"))
            db.inventoryDao().insertItem(makeItem("النگو گم‌شده ۲", "UI-MISS-2", "${ProductImageStorage.IMAGES_DIR_NAME}/img_ui_missing_2.webp"))
            vm.exportZipBackupToFile(outputFile = zipFile, allowIncompleteBackup = true)
            withContext(Dispatchers.IO) { db.clearAllTables() }
            clearAppStorage()
            ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        }

        try {
            composeTestRule.setContent {
                MyApplicationTheme {
                    UnifiedBackupRestoreModalDialog(
                        viewModel = vm,
                        allInvoices = emptyList(),
                        allCustomers = emptyList(),
                        onDismiss = {},
                        initialInspectedBackup = inspected,
                        initialSelectedBackupUri = Uri.fromFile(zipFile)
                    )
                }
            }

            composeTestRule
                .onNodeWithTag("restore_incomplete_zip_warning")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("هشدار بکاپ ناقص", substring = true)
                .assertTextContains("۲", substring = true)
        } finally {
            inspected.cleanupStaging()
            zipFile.delete()
        }
    }

    @Test
    fun composeUi_restoreUiStaysLockedUntilJobEnds_andRetriesByReInspectingDeletedStaging() {
        val zipFile = File(app.cacheDir, "ui_retry_reinspect.zip")
        val savedRef: String
        val inspected = runBlocking {
            savedRef = saveTestWebp(902)
            db.inventoryDao().insertItem(makeItem("پلاک تست UI", "UI-RETRY-1", savedRef))
            vm.exportZipBackupToFile(outputFile = zipFile, allowIncompleteBackup = false)
            withContext(Dispatchers.IO) { db.clearAllTables() }
            clearAppStorage()
            ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        }

        val dismissed = AtomicBoolean(false)
        val enteredAttempt1 = CountDownLatch(1)
        val releaseAttempt1 = CountDownLatch(1)

        // تلاش اول عمداً پس از رسیدن به فاز Commit متوقف و با خطا روبه‌رو می‌شود (که Staging را حذف می‌کند)
        vm.onBeforeRestoreDbCommitForTest = {
            enteredAttempt1.countDown()
            releaseAttempt1.await(15, TimeUnit.SECONDS)
            throw RuntimeException("Simulated failure on first restore attempt")
        }

        try {
            composeTestRule.setContent {
                MyApplicationTheme {
                    UnifiedBackupRestoreModalDialog(
                        viewModel = vm,
                        allInvoices = emptyList(),
                        allCustomers = emptyList(),
                        onDismiss = { dismissed.set(true) },
                        initialInspectedBackup = inspected,
                        initialSelectedBackupUri = Uri.fromFile(zipFile)
                    )
                }
            }

            // شروع تلاش اول بازیابی
            composeTestRule
                .onNodeWithTag("backup_confirm_restore_button")
                .performScrollTo()
                .assertIsEnabled()
                .performClick()

            // انتظار تا ورود واقعی به کوروتین بازیابی
            assertTrue("Restore must reach DB commit hook", enteredAttempt1.await(15, TimeUnit.SECONDS))
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()

            // تا پیش از پایان واقعی Job، دکمه تأیید باید قفل باشد و اسلات بازیابی فعال باشد
            assertTrue("Restore slot must still be active while Job is running", ProductImageStorage.isRestoreInProgress())
            composeTestRule
                .onNodeWithTag("backup_confirm_restore_button")
                .assertIsNotEnabled()

            // آزاد کردن تلاش اول تا با خطا خاتمه یابد و Staging را حذف کند
            releaseAttempt1.countDown()

            // انتظار تا پایان واقعی Job و آزاد شدن دکمه
            val deadline1 = System.currentTimeMillis() + 15_000L
            while (ProductImageStorage.isRestoreInProgress() && System.currentTimeMillis() < deadline1) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            composeTestRule.waitUntil(timeoutMillis = 15_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule
                    .onAllNodes(hasTestTag("backup_confirm_restore_button") and isEnabled())
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithTag("backup_confirm_restore_button").assertIsEnabled()

            assertFalse("Dialog must not dismiss on failed restore", dismissed.get())
            assertFalse("Staging must have been deleted after failed restore", inspected.hasIntactStaging())

            // حذف خطای شبیه‌سازی‌شده و کلیک مجدد روی دکمه بازیابی (تلاش مجدد بدون انتخاب مجدد فایل)
            vm.onBeforeRestoreDbCommitForTest = null
            composeTestRule
                .onNodeWithTag("backup_confirm_restore_button")
                .performScrollTo()
                .performClick()

            // انتظار برای استخراج مجدد خودکار از URI، تکمیل بازیابی و بسته شدن دیالوگ
            val deadline2 = System.currentTimeMillis() + 20_000L
            while (!dismissed.get() && System.currentTimeMillis() < deadline2) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(25)
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertTrue("Retry after automatic staging re-inspection MUST succeed and dismiss dialog", dismissed.get())
            assertFalse("Restore slot must be released after retry completion", ProductImageStorage.isRestoreInProgress())
            val restoredItems = runBlocking { db.inventoryDao().getAllInventoryList() }
            assertEquals(1, restoredItems.size)
            assertEquals("UI-RETRY-1", restoredItems.first().barcode)
            assertTrue(
                "Restored image file must exist after retry",
                ProductImageStorage.resolveOriginalFile(app, savedRef)!!.exists()
            )
        } finally {
            vm.onBeforeRestoreDbCommitForTest = null
            inspected.cleanupStaging()
            zipFile.delete()
        }
    }
}
