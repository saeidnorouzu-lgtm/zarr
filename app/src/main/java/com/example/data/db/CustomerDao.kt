package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY id DESC")
    fun getAllCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%' ORDER BY name ASC")
    fun searchCustomers(query: String): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE phone = :phone LIMIT 1")
    suspend fun getCustomerByPhone(phone: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone IN (:phones)")
    suspend fun getCustomersByPhones(phones: List<String>): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE phone LIKE '% %' OR phone GLOB '*[^0-9]*'")
    suspend fun getCustomersWithNonNormalizedPhone(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE TRIM(name) = :name COLLATE NOCASE LIMIT 1")
    suspend fun findCustomerByNameExact(name: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomers(customers: List<CustomerEntity>): List<Long>

    @Query("SELECT * FROM customers ORDER BY id ASC")
    suspend fun getAllCustomersList(): List<CustomerEntity>

    @Query("SELECT COUNT(*) FROM customers")
    suspend fun getCustomersCount(): Int

    @Query("SELECT * FROM customers WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getCustomersPage(lastId: Long, limit: Int): List<CustomerEntity>

    @Query("SELECT id FROM customers")
    suspend fun getAllCustomerIds(): List<Long>

    @Query("DELETE FROM customers")
    suspend fun deleteAllCustomers()

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Delete
    suspend fun deleteCustomer(customer: CustomerEntity)
}
