package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.util.InstallSource
import com.example.data.util.StoreDetectionManager

/**
 * هدایت پویا به صفحه ثبت نظر و امتیاز بر اساس مارکت نصب (کافه‌بازار / مایکت / سایر)
 */
fun openStoreRatingPage(context: Context, packageName: String = StoreDetectionManager.PACKAGE_NAME) {
    val source = StoreDetectionManager.getInstallSource(context)

    when (source) {
        InstallSource.MYKET -> {
            openMyketRating(context, packageName)
        }
        InstallSource.BAZAAR -> {
            openBazaarRating(context, packageName)
        }
        InstallSource.OTHER -> {
            // در صورتی که منبع نصب نامشخص بود، بررسی وجود مایکت یا بازار
            if (isPackageInstalled(context, "ir.mservices.market")) {
                openMyketRating(context, packageName)
            } else {
                openBazaarRating(context, packageName)
            }
        }
    }
}

private fun openBazaarRating(context: Context, packageName: String) {
    try {
        val intent = Intent(Intent.ACTION_EDIT).apply {
            data = Uri.parse("bazaar://details?id=$packageName")
            setPackage("com.farsitel.bazaar")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cafebazaar.ir/app/$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "امکان باز کردن صفحه نظر فراهم نشد", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun openMyketRating(context: Context, packageName: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("myket://comment?id=$packageName")
            setPackage("ir.mservices.market")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "امکان باز کردن صفحه نظر مایکت فراهم نشد", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: Exception) {
        false
    }
}

// برای حفظ سازگاری قبلی
fun openBazaarRatingPage(context: Context, packageName: String = StoreDetectionManager.PACKAGE_NAME) {
    openStoreRatingPage(context, packageName)
}
