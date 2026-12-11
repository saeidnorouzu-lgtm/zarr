package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.db.CalculationEntity
import com.example.data.util.MoneyMath
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WalletFileBackupHelper {

    private const val TAG = "WalletFileBackup"

    /**
     * تبدیل لیست دارایی‌ها به رشته استاندارد JSON برای فایل پشتیبان
     */
    fun createBackupJson(assets: List<CalculationEntity>): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("appName", "ZarAfzar")
        root.put("createdAt", System.currentTimeMillis())
        root.put("dateFormatted", PersianFormatters.formatPersianDate(System.currentTimeMillis()))
        root.put("count", assets.size)

        val itemsArray = JSONArray()
        for (item in assets) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("goldType", item.goldType)
                put("goldPricePerGram", item.goldPricePerGram)
                put("weight", item.weight)
                put("carat", item.carat)
                put("wagePercent", item.wagePercent)
                put("profitPercent", item.profitPercent)
                put("taxPercent", item.taxPercent)
                put("finalSellPrice", item.finalSellPrice)
                put("finalBuyPrice", item.finalBuyPrice)
                put("profitAmount", item.profitAmount)
                put("wageAmount", item.wageAmount)
                put("rawGoldValue", item.rawGoldValue)
                put("taxAmount", item.taxAmount)
                put("timestamp", item.timestamp)
                put("note", item.note)
                put("wageFixed", item.wageFixed)
                put("goldTypeKey", item.goldTypeKey)
                put("coinTypeKey", item.coinTypeKey)
            }
            itemsArray.put(obj)
        }
        root.put("items", itemsArray)
        return root.toString(2)
    }

    /**
     * ایجاد فایل پشتیبان در حافظه موقت برنامه
     */
    fun generateBackupFile(context: Context, assets: List<CalculationEntity>): File? {
        return try {
            val jsonContent = createBackupJson(assets)
            val backupDir = File(context.cacheDir, "backups")
            if (!backupDir.exists()) backupDir.mkdirs()

            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(backupDir, "ZarAfzar_Wallet_Backup_$timeStamp.json")

            FileOutputStream(file).use { fos ->
                fos.write(jsonContent.toByteArray(Charsets.UTF_8))
            }
            file
        } catch (e: Exception) {
            Log.e(TAG, "Error generating backup file", e)
            null
        }
    }

    /**
     * اشتراک‌گذاری یا ذخیره فایل پشتیبان با سایر برنامه‌ها (تلگرام، واتساپ، درایو، مدیریت فایل و...)
     */
    fun shareBackupFile(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "فایل پشتیبان کیف پول زرافزار")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "فایل پشتیبان اطلاعات و دارایی‌های کیف پول اپلیکیشن زرافزار.\nتاریخ: ${PersianFormatters.formatPersianDate(System.currentTimeMillis())}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "ذخیره یا ارسال فایل پشتیبان")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.e(TAG, "Error sharing backup file", e)
            Toast.makeText(context, "خطا در اشتراک‌گذاری فایل پشتیبان: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * خواندن و پارس کردن محتوای فایل JSON از Uri انتخاب شده توسط کاربر
     */
    fun parseBackupFromUri(context: Context, uri: Uri): List<CalculationEntity>? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line).append('\n')
            }
            reader.close()
            inputStream.close()
            parseBackupFromJson(sb.toString())
        } catch (e: Exception) {
            Log.e(TAG, "Error reading backup from URI", e)
            null
        }
    }

    /**
     * پارس کردن رشته JSON به لیست CalculationEntity
     */
    fun parseBackupFromJson(jsonString: String): List<CalculationEntity>? {
        return try {
            val root = JSONObject(jsonString)
            val itemsArray = if (root.has("items")) {
                root.getJSONArray("items")
            } else if (root.has("assets")) {
                root.getJSONArray("assets")
            } else {
                null
            } ?: return null

            val resultList = mutableListOf<CalculationEntity>()

            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.getJSONObject(i)
                val goldType = obj.optString("goldType", "طلای ۱۸ عیار")
                val goldPricePerGram = MoneyMath.jsonToToman(obj, "goldPricePerGram", 0L, strict = true, required = true)
                val weight = MoneyMath.jsonToFiniteDouble(obj, "weight", 1.0, strict = true, required = true)
                val carat = obj.optInt("carat", 750)
                val wagePercent = MoneyMath.jsonToFiniteDouble(obj, "wagePercent", 0.0, strict = true)
                val profitPercent = MoneyMath.jsonToFiniteDouble(obj, "profitPercent", 0.0, strict = true)
                val taxPercent = MoneyMath.jsonToFiniteDouble(obj, "taxPercent", 0.0, strict = true)
                val finalSellPrice = MoneyMath.jsonToToman(obj, "finalSellPrice", 0L, strict = true, required = true)
                val finalBuyPrice = MoneyMath.jsonToToman(obj, "finalBuyPrice", finalSellPrice, strict = true)
                val profitAmount = MoneyMath.jsonToToman(obj, "profitAmount", 0L, strict = true)
                val wageAmount = MoneyMath.jsonToToman(obj, "wageAmount", 0L, strict = true)
                val rawGoldValue = MoneyMath.jsonToToman(obj, "rawGoldValue", 0L, strict = true)
                val taxAmount = MoneyMath.jsonToToman(obj, "taxAmount", 0L, strict = true)
                val timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                val note = obj.optString("note", "")
                val wageFixed = MoneyMath.jsonToToman(obj, "wageFixed", 0L, strict = true)
                val goldTypeKey = obj.optString("goldTypeKey", "")
                val coinTypeKey = obj.optString("coinTypeKey", "")
                if (goldPricePerGram < 0L || !weight.isFinite() || weight < 0.0 || finalSellPrice < 0L || finalBuyPrice < 0L) {
                    throw IllegalArgumentException("مقادیر مالی دارایی کیف پول نمی‌توانند منفی باشند.")
                }

                resultList.add(
                    CalculationEntity(
                        id = 0, // id صفر تا به صورت خودکار در دیتابیس autoGenerate شود
                        goldType = goldType,
                        goldPricePerGram = goldPricePerGram,
                        weight = weight,
                        carat = carat,
                        wagePercent = wagePercent,
                        profitPercent = profitPercent,
                        taxPercent = taxPercent,
                        finalSellPrice = finalSellPrice,
                        finalBuyPrice = finalBuyPrice,
                        profitAmount = profitAmount,
                        wageAmount = wageAmount,
                        rawGoldValue = rawGoldValue,
                        taxAmount = taxAmount,
                        timestamp = timestamp,
                        note = note,
                        wageFixed = wageFixed,
                        goldTypeKey = goldTypeKey,
                        coinTypeKey = coinTypeKey
                    )
                )
            }

            resultList
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing backup JSON", e)
            null
        }
    }
}
