package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val phone: String,
    val createdAt: Long = System.currentTimeMillis(),
    val totalPurchasesCount: Int = 0,
    val totalPurchasesAmount: Long = 0L,
    val bankAccountsJson: String = ""
)
