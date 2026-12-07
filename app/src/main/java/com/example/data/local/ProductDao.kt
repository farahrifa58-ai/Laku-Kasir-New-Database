package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Product
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY displayOrder ASC, id DESC")
    fun getAllProducts(): Flow<List<Product>>

    @Query("SELECT * FROM products ORDER BY displayOrder ASC, id DESC")
    suspend fun getAllProductsOnce(): List<Product>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getProductById(id: Long): Product?

    @Query("SELECT * FROM products WHERE syncId = :syncId LIMIT 1")
    suspend fun getProductBySyncId(syncId: String): Product?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): Product?

    @Query("SELECT COUNT(*) FROM products")
    suspend fun getProductCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(product: Product): Long

    @Update
    suspend fun update(product: Product)

    @Update
    suspend fun updateAll(products: List<Product>)

    @Query("SELECT MIN(displayOrder) FROM products")
    suspend fun getMinDisplayOrder(): Int?

    @Delete
    suspend fun delete(product: Product)

    @Query("DELETE FROM products WHERE syncId = :syncId")
    suspend fun deleteBySyncId(syncId: String)

    @Query("UPDATE products SET stock = :newStock, updatedAt = :updatedAt, isSynced = :isSynced WHERE id = :id")
    suspend fun updateStock(id: Long, newStock: Double, updatedAt: Long = System.currentTimeMillis(), isSynced: Boolean = false)

    @Query("UPDATE products SET isSynced = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)
}
