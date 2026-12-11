package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PublishedWithChanges
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.GoldItemEntity
import com.example.data.util.GoldBarcodeUtil
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors

private val AmberWarn = Color(0xFFF59E0B)
private val ModernBlue = Color(0xFF06B6D4)
private val RubyRed = Color(0xFFEF4444)

/**
 * دیالوگ تخصصی تعیین تکلیف کالای مرجوعی
 * شامل ۳ سناریوی صنف طلا:
 * ۱. ارجاع به سازنده (مرجوعی به بنکدار / کارگاه)
 * ۲. ارسال به تعمیرات (کارگاه طلاسازی جهت رفع عیب و پرداخت)
 * ۳. ذوب و تبدیل به طلای آبشده (Melt & Convert to Abshodeh)
 */
@Composable
fun ProcessReturnedGoldItemDialog(
    returnedItem: GoldItemEntity,
    manufacturers: List<String> = listOf("تهران", "اصفهان", "یزد", "تبریز", "مشهد", "کارگاه تابان", "طلاسازی آریا", "متفرقه"),
    onDismiss: () -> Unit,
    onReturnToManufacturer: (
        manufacturer: String,
        reason: String,
        grossWeight: Double,
        stoneWeight: Double
    ) -> Unit,
    onSendToWorkshop: (
        workshopName: String,
        repairDescription: String,
        grossWeight: Double,
        stoneWeight: Double
    ) -> Unit,
    onMeltToAbshodeh: (
        grossWeight: Double,
        stoneWeight: Double,
        carat: Int,
        notes: String,
        newBarcode: String,
        meltingFee: Long,
        assayNumber: String
    ) -> Unit
) {
    val colors = LocalAppColors.current

    // حالت انتخاب شده: ۰: ارجاع به سازنده، ۱: ارسال به تعمیرات، ۲: ذوب و تبدیل به آبشده
    var selectedActionTab by remember { mutableIntStateOf(0) }

    // استخراج نام سازنده اولیه در صورت وجود
    val initialManufacturer = remember(returnedItem.notes) {
        if (returnedItem.notes.contains("سازنده:")) {
            returnedItem.notes.substringAfter("سازنده:").substringBefore("|").trim()
        } else ""
    }

    // فیلدهای مشترک وزن‌کشی (دقیقاً مطابق UI ثبت ورود کالا به انبار؛ برای سکه‌های بانکی بر مبنای وزن استاندارد ضربدر تعداد پیش‌فرض می‌شود)
    val defaultResolvedWeight = remember(returnedItem) { resolveMeltGrossWeight(returnedItem) }
    val defaultResolvedCarat = remember(returnedItem) { resolveDefaultMeltCarat(returnedItem) }
    var grossWeightInput by remember {
        mutableStateOf(
            if (defaultResolvedWeight > 0.0) String.format(java.util.Locale.US, "%.3f", defaultResolvedWeight).trimEnd('0').trimEnd('.')
            else ""
        )
    }
    var stoneWeightInput by remember { mutableStateOf(if (returnedItem.stoneWeight > 0) returnedItem.stoneWeight.toString() else "0") }
    val parsedGrossWeight = PersianFormatters.parseAmount(grossWeightInput)
    val parsedStoneWeight = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNetWeight = (parsedGrossWeight - parsedStoneWeight).coerceAtLeast(0.0)
    val isValidWeight = parsedGrossWeight > 0.0 && calculatedNetWeight > 0.0001

    // فیلدهای ارجاع به سازنده
    var selectedManufacturer by remember { mutableStateOf(initialManufacturer) }
    var returnReasonInput by remember { mutableStateOf("ایراد ساخت / مرجوعی مشتری به علت شکستگی یا عدم تطابق") }

    // فیلدهای ارسال به تعمیرات
    var workshopNameInput by remember { mutableStateOf(if (initialManufacturer.isNotBlank()) "کارگاه $initialManufacturer" else "کارگاه طلاسازی") }
    var repairDescriptionInput by remember { mutableStateOf("رفع عیب قفل / جوشکاری / پرداخت و آبکاری مجدد") }

    // فیلدهای ذوب و تبدیل به آبشده
    var caratInput by remember { mutableStateOf(defaultResolvedCarat.toString()) }
    val normalizedCaratDigits = PersianFormatters.normalizeToEnglishDigits(caratInput).trim()
    val parsedCarat = normalizedCaratDigits.toIntOrNull()
    val isValidCaratForMelt = parsedCarat != null && parsedCarat in 100..999 && normalizedCaratDigits.length == 3
    var meltNotesInput by remember { mutableStateOf("حاصل از ذوب قطعه مرجوعی") }
    var assayNumberInput by remember { mutableStateOf("") }
    var meltingFeeInput by remember { mutableStateOf("") }
    var barcodeSeed by remember { mutableIntStateOf(0) }
    val targetFamilyId = remember(returnedItem) {
        if (returnedItem.parentId > 0L) returnedItem.parentId else returnedItem.id.coerceAtLeast(1L)
    }
    val generatedAbshodehBarcode = remember(returnedItem.id, returnedItem.parentId, barcodeSeed) {
        GoldBarcodeUtil.generateStructuredBarcode(
            category = "آبشده",
            title = "طلای آبشده",
            parentId = targetFamilyId,
            partNumber = 1 + barcodeSeed
        )
    }
    var customAbshodehBarcode by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 700.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, RubyRed.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // سربرگ دیالوگ
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(RubyRed.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PublishedWithChanges,
                                        contentDescription = null,
                                        tint = RubyRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "تعیین تکلیف کالای مرجوعی",
                                        color = colors.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "«${returnedItem.title}» - بارکد: ${returnedItem.barcode}",
                                        color = GoldPrimary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // اطلاعات مرجوعی ثبت‌شده
                        if (returnedItem.notes.isNotBlank()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                                border = BorderStroke(1.dp, RubyRed.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("سوابق علت مرجوعی:", fontSize = 10.5.sp, color = RubyRed, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = returnedItem.notes,
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // تب‌های انتخاب مسیر تعیین تکلیف
                        TabRow(
                            selectedTabIndex = selectedActionTab,
                            containerColor = colors.cardElevated,
                            contentColor = GoldPrimary,
                            indicator = { tabPositions ->
                                TabRowDefaults.SecondaryIndicator(
                                    Modifier.tabIndicatorOffset(tabPositions[selectedActionTab]),
                                    color = when (selectedActionTab) {
                                        0 -> RubyRed
                                        1 -> ModernBlue
                                        else -> GoldPrimary
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                        ) {
                            Tab(
                                selected = selectedActionTab == 0,
                                onClick = { selectedActionTab = 0 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text("ارجاع به سازنده", fontSize = 11.sp, fontWeight = if (selectedActionTab == 0) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            )
                            Tab(
                                selected = selectedActionTab == 1,
                                onClick = { selectedActionTab = 1 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text("تعمیرات", fontSize = 11.sp, fontWeight = if (selectedActionTab == 1) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            )
                            Tab(
                                selected = selectedActionTab == 2,
                                onClick = { selectedActionTab = 2 },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text("ذوب به آبشده", fontSize = 11.sp, fontWeight = if (selectedActionTab == 2) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // فرم عملیاتی
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // بخش وزن‌کشی دقیق مرجوعی (با UI هماهنگ با ثبت ورود کالا)
                            Text(
                                text = "وزن‌کشی دقیق قطعه مرجوعی:",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SelectAllInventoryTextField(
                                    value = grossWeightInput,
                                    onValueChange = { grossWeightInput = it },
                                    label = "وزن ناخالص مرجوعی (گرم) *",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1.3f)
                                )

                                SelectAllInventoryTextField(
                                    value = stoneWeightInput,
                                    onValueChange = { stoneWeightInput = it },
                                    label = "کسر سنگ/نگین (گرم)",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1.1f)
                                )
                            }

                            // نمایش زنده وزن خالص محاسبه‌شده
                            CalculatedNetWeightBanner(calculatedNetWeight = calculatedNetWeight)
                            if (parsedGrossWeight > 0.0 && calculatedNetWeight <= 0.0001) {
                                Text(
                                    text = "⛔ کسر سنگ نمی‌تواند برابر یا بیشتر از وزن ناخالص باشد (وزن خالص باید بزرگ‌تر از صفر باشد).",
                                    fontSize = 11.sp,
                                    color = RubyRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // محتوای خاص هر سناریو
                            when (selectedActionTab) {
                                0 -> {
                                    // سناریو ۱: ارجاع به سازنده
                                    Text(
                                        text = "💡 این قطعه مسترد به سازنده/بنکدار شده و از موجودی انبار خارج می‌گردد.",
                                        fontSize = 11.sp,
                                        color = RubyRed,
                                        lineHeight = 16.sp
                                    )

                                    ManufacturerSelectSpinner(
                                        selectedManufacturer = selectedManufacturer,
                                        onManufacturerSelected = { selectedManufacturer = it },
                                        manufacturers = manufacturers
                                    )

                                    SelectAllInventoryTextField(
                                        value = returnReasonInput,
                                        onValueChange = { returnReasonInput = it },
                                        label = "علت و توضیحات ارجاع به سازنده",
                                        singleLine = false,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                1 -> {
                                    // سناریو ۲: ارسال به تعمیرات
                                    Text(
                                        text = "💡 موقعیت کالا به «کارگاه» تغییر یافته و وضعیت آن در دست تعمیر قرار می‌گیرد تا پس از رفع ایراد، مجدداً قابل عرضه در ویترین باشد.",
                                        fontSize = 11.sp,
                                        color = ModernBlue,
                                        lineHeight = 16.sp
                                    )

                                    SelectAllInventoryTextField(
                                        value = workshopNameInput,
                                        onValueChange = { workshopNameInput = it },
                                        label = "نام کارگاه / استادکار تعمیرات",
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    SelectAllInventoryTextField(
                                        value = repairDescriptionInput,
                                        onValueChange = { repairDescriptionInput = it },
                                        label = "دستور کار تعمیرات (شرح عیب، پرداخت، جوش...)",
                                        singleLine = false,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                2 -> {
                                    // سناریو ۳: ذوب و تبدیل به طلای آبشده
                                    Text(
                                        text = "🔥 قطعه مرجوعی ذوب گردیده و به عنوان «طلای آبشده» با عیار و بارکد مستقل در انبار/گاوصندوق ثبت می‌گردد.",
                                        fontSize = 11.sp,
                                        color = GoldPrimary,
                                        lineHeight = 16.sp
                                    )

                                    if (isStandardBankCoinItem(returnedItem)) {
                                        Text(
                                            text = "🪙 سکه بانکی (عیار پیش‌فرض ۹۰۰ / ۲۱.۶): وزن استاندارد سکه به صورت خودکار محاسبه شده و در صورت نیاز وزن دقیق ترازو را ویرایش کنید.",
                                            fontSize = 10.5.sp,
                                            color = ModernBlue,
                                            lineHeight = 15.sp
                                        )
                                    }

                                    SelectAllInventoryTextField(
                                        value = caratInput,
                                        onValueChange = { caratInput = it },
                                        label = "عیار آبشده حاصله (مثلاً ۷۵۰ یا ۹۰۰ برای سکه)",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (!isValidCaratForMelt) {
                                        Text(
                                            text = "⛔ عیار آبشده باید دقیقاً ۳ رقم معتبر (مثلاً ۷۵۰ یا ۹۰۰) باشد.",
                                            fontSize = 11.sp,
                                            color = RubyRed,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SelectAllInventoryTextField(
                                            value = assayNumberInput,
                                            onValueChange = { assayNumberInput = it },
                                            label = "شماره انگ / آزمایشگاه",
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        SelectAllInventoryTextField(
                                            value = meltingFeeInput,
                                            onValueChange = { raw ->
                                                meltingFeeInput = PersianFormatters.normalizeToEnglishDigits(raw)
                                                    .filter { it in '0'..'9' }
                                            },
                                            label = "هزینه ذوب و ری‌گیری (تومان)",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.weight(1.1f)
                                        )
                                    }

                                    // بارکد خودکار تولیدشده آبشده
                                    SelectAllInventoryTextField(
                                        value = if (customAbshodehBarcode.isNotBlank()) customAbshodehBarcode else generatedAbshodehBarcode,
                                        onValueChange = { raw ->
                                            val englishRaw = PersianFormatters.normalizeToEnglishDigits(raw)
                                            val filtered = englishRaw.filter { ch ->
                                                (ch in '0'..'9') || (ch in 'a'..'z') || (ch in 'A'..'Z')
                                            }.take(12)
                                            customAbshodehBarcode = filtered
                                        },
                                        label = "کد بارکد طلای آبشده جدید",
                                        placeholder = "خودکار تولید می‌شود",
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.QrCode,
                                                contentDescription = "بارکد آبشده",
                                                tint = GoldPrimary
                                            )
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = {
                                                barcodeSeed++
                                                customAbshodehBarcode = ""
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = "تولید مجدد",
                                                    tint = GoldPrimary
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    SelectAllInventoryTextField(
                                        value = meltNotesInput,
                                        onValueChange = { meltNotesInput = it },
                                        label = "یادداشت تکمیلی (اختیاری)",
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // دکمه‌های تایید و انصراف
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 12.5.sp)
                            }

                            Button(
                                onClick = {
                                    if (isValidWeight && (selectedActionTab != 2 || isValidCaratForMelt)) {
                                        when (selectedActionTab) {
                                            0 -> {
                                                onReturnToManufacturer(
                                                    selectedManufacturer,
                                                    returnReasonInput,
                                                    parsedGrossWeight,
                                                    parsedStoneWeight
                                                )
                                            }
                                            1 -> {
                                                onSendToWorkshop(
                                                    workshopNameInput,
                                                    repairDescriptionInput,
                                                    parsedGrossWeight,
                                                    parsedStoneWeight
                                                )
                                            }
                                            2 -> {
                                                val finalAbshodehBarcode = if (customAbshodehBarcode.isNotBlank()) customAbshodehBarcode.uppercase() else generatedAbshodehBarcode
                                                val validatedCarat = parsedCarat ?: 750
                                                val parsedMeltingFee = PersianFormatters.parseToman(meltingFeeInput).coerceAtLeast(0L)
                                                onMeltToAbshodeh(
                                                    parsedGrossWeight,
                                                    parsedStoneWeight,
                                                    validatedCarat,
                                                    meltNotesInput,
                                                    finalAbshodehBarcode,
                                                    parsedMeltingFee,
                                                    assayNumberInput.trim()
                                                )
                                            }
                                        }
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier.weight(1.6f),
                                enabled = isValidWeight && (selectedActionTab != 2 || isValidCaratForMelt),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when (selectedActionTab) {
                                        0 -> RubyRed
                                        1 -> ModernBlue
                                        else -> GoldPrimary
                                    }
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = when (selectedActionTab) {
                                        0 -> "ثبت ارجاع به سازنده"
                                        1 -> "ارسال به تعمیرات کارگاه"
                                        else -> "ذوب و ثبت به عنوان آبشده"
                                    },
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
