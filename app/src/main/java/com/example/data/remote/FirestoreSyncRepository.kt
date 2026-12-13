package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.Expense
import com.example.data.model.Product
import com.example.data.model.StoreProfile
import com.example.data.model.Transaction
import com.example.data.model.TransactionItem
import com.example.util.ImageUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID

sealed class SyncState {
    data object Idle : SyncState()
    data object Syncing : SyncState()
    data class Synced(val timestamp: Long) : SyncState()
    data class OfflineOrError(val message: String) : SyncState()
}

data class CloudSnapshotResult<T>(
    val items: List<T>,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean
)

@Keep
@IgnoreExtraProperties
data class CloudStoreSettings(
    val userId: String = "",
    val storeName: String = "Laku Kasir Store",
    val ownerName: String = "Rafline",
    val address: String = "",
    val phone: String = "",
    val operatingHours: String = "08:00 - 21:00",
    val receiptNotes: String = "",
    val storeIconKey: String = "default_logo",
    val storeIconBgColor: Long = 0xFF16A34A,
    val showStoreNameOnReceipt: Boolean = true,
    val showStoreLogoOnReceipt: Boolean = true,
    val showCashierNameOnReceipt: Boolean = true,
    val showStoreAddressOnReceipt: Boolean = true,
    val showStorePhoneOnReceipt: Boolean = true,
    val showCustomerNameOnReceipt: Boolean = true,
    val showOperatingHoursOnReceipt: Boolean = true,
    val receiptPrefix: String = "LK",
    val ppnMode: String = "manual",
    val defaultPpnRate: Double = 11.0,
    val discountMode: String = "manual",
    val defaultDiscountValue: Double = 0.0,
    val paperSize: String = "58mm",
    val themeMode: String = "light",
    val language: String = "id",
    val currencyCode: String = "IDR",
    val ownerPinHash: String = "",
    val kasirShowDashboard: Boolean = false,
    val kasirShowExpenses: Boolean = false,
    val catalogSeeded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudProduct(
    val userId: String = "",
    val syncId: String = "",
    val name: String = "",
    val category: String = "Lainnya",
    val unit: String = "pcs",
    val barcode: String = "",
    val costPrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stock: Double = 0.0,
    val unlimitedStock: Boolean = false,
    val minStockAlert: Double = 5.0,
    val supplierName: String = "",
    val supplierPhone: String = "",
    val imageKey: String = "",
    val displayOrder: Int? = null,
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
    val userId: String = "",
    val syncId: String = "",
    val transactionCode: String = "",
    val txTimestamp: Long = 0L,
    val subtotal: Double = 0.0,
    val discount: Double = 0.0,
    val discountNote: String = "",
    val ppnRate: Double = 0.0,
    val ppnAmount: Double = 0.0,
    val total: Double = 0.0,
    val paymentMethod: String = "Tunai",
    val cashReceived: Double = 0.0,
    val changeAmount: Double = 0.0,
    val customerName: String = "",
    val customerPhone: String = "",
    val paid: Boolean = true,
    val items: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExpense(
    val userId: String = "",
    val syncId: String = "",
    val title: String = "",
    val category: String = "Lainnya",
    val amount: Double = 0.0,
    val expenseTimestamp: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Pengguna harus login Google sebelum menyinkronkan data.")
    }

    private fun sanitizeSyncId(raw: String?): String {
        val cleaned = raw?.trim()?.replace(Regex("[^a-zA-Z0-9_\\-]"), "_") ?: ""
        return cleaned.takeIf { it.isNotBlank() }?.take(128) ?: UUID.randomUUID().toString()
    }

    private suspend fun <T> Task<T>.awaitWithTimeout(timeoutMs: Long = 10_000L): T {
        return try {
            withTimeout(timeoutMs) { await() }
        } catch (timeout: TimeoutCancellationException) {
            throw IOException("Waktu koneksi cloud habis, data disimpan lokal untuk backup otomatis.", timeout)
        }
    }

    fun observeStoreSettings(expectedUid: String): Flow<CloudSnapshotResult<CloudStoreSettings>?> = flow {
        val uid = requireUserId()
        if (uid != expectedUid) {
            emit(null)
            return@flow
        }
        val path = "users/$uid/settings/store"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("store")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        val settings = snapshot.toObject(
                            CloudStoreSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        if (settings == null) null
                        else CloudSnapshotResult(
                            items = listOf(settings),
                            isFromCache = snapshot.metadata.isFromCache,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites()
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeProducts(expectedUid: String): Flow<CloudSnapshotResult<CloudProduct>> = flow {
        val uid = requireUserId()
        if (uid != expectedUid) {
            emit(CloudSnapshotResult(emptyList(), isFromCache = true, hasPendingWrites = false))
            return@flow
        }
        val path = "users/$uid/products"
        emitAll(
            db.collection("users").document(uid).collection("products")
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            CloudProduct::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { item ->
                            if (item.syncId.isBlank()) item.copy(syncId = doc.id) else item
                        }
                    }
                    CloudSnapshotResult(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTransactions(expectedUid: String): Flow<CloudSnapshotResult<CloudTransaction>> = flow {
        val uid = requireUserId()
        if (uid != expectedUid) {
            emit(CloudSnapshotResult(emptyList(), isFromCache = true, hasPendingWrites = false))
            return@flow
        }
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            CloudTransaction::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { item ->
                            if (item.syncId.isBlank()) item.copy(syncId = doc.id) else item
                        }
                    }
                    CloudSnapshotResult(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeExpenses(expectedUid: String): Flow<CloudSnapshotResult<CloudExpense>> = flow {
        val uid = requireUserId()
        if (uid != expectedUid) {
            emit(CloudSnapshotResult(emptyList(), isFromCache = true, hasPendingWrites = false))
            return@flow
        }
        val path = "users/$uid/expenses"
        emitAll(
            db.collection("users").document(uid).collection("expenses")
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            CloudExpense::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { item ->
                            if (item.syncId.isBlank()) item.copy(syncId = doc.id) else item
                        }
                    }
                    CloudSnapshotResult(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getStoreSettingsOnce(): Result<CloudStoreSettings?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/store"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("settings").document("store")
            docPath = docRef.path
            val snap = docRef.get().awaitWithTimeout()
            val obj = if (snap.exists()) {
                snap.toObject(CloudStoreSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(obj)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertStoreSettings(profile: StoreProfile, catalogSeeded: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/store"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("settings").document("store")
            docPath = docRef.path

            val safeStoreName = profile.storeName.trim().ifBlank { "Laku Kasir Store" }.take(100)
            val safePpnMode = if (profile.ppnMode == "auto") "auto" else "manual"
            val safeDiscountMode = if (profile.discountMode == "percent") "percent" else "manual"
            val safePaperSize = if (profile.paperSize == "80mm") "80mm" else "58mm"
            val safeThemeMode = when (profile.themeMode) {
                "dark", "system", "light" -> profile.themeMode
                else -> "light"
            }

            val updatePayload = mapOf<String, Any>(
                "storeName" to safeStoreName,
                "ownerName" to profile.ownerName.trim().take(100),
                "address" to profile.address.trim().take(300),
                "phone" to profile.phone.trim().take(40),
                "operatingHours" to profile.operatingHours.trim().take(100),
                "receiptNotes" to profile.receiptNotes.trim().take(500),
                "storeIconKey" to profile.storeIconKey.ifBlank { "default_logo" }.take(60),
                "storeIconBgColor" to profile.storeIconBgColor,
                "showStoreNameOnReceipt" to profile.showStoreNameOnReceipt,
                "showStoreLogoOnReceipt" to profile.showStoreLogoOnReceipt,
                "showCashierNameOnReceipt" to profile.showCashierNameOnReceipt,
                "showStoreAddressOnReceipt" to profile.showStoreAddressOnReceipt,
                "showStorePhoneOnReceipt" to profile.showStorePhoneOnReceipt,
                "showCustomerNameOnReceipt" to profile.showCustomerNameOnReceipt,
                "showOperatingHoursOnReceipt" to profile.showOperatingHoursOnReceipt,
                "receiptPrefix" to profile.receiptPrefix.trim().ifBlank { "LK" }.take(15),
                "ppnMode" to safePpnMode,
                "defaultPpnRate" to profile.defaultPpnRate.coerceIn(0.0, 100.0),
                "discountMode" to safeDiscountMode,
                "defaultDiscountValue" to profile.defaultDiscountValue.coerceAtLeast(0.0),
                "paperSize" to safePaperSize,
                "themeMode" to safeThemeMode,
                "language" to profile.language.ifBlank { "id" }.take(10),
                "currencyCode" to profile.currencyCode.ifBlank { "IDR" }.take(10),
                "ownerPinHash" to profile.ownerPinHash.take(128),
                "kasirShowDashboard" to profile.kasirShowDashboard,
                "kasirShowExpenses" to profile.kasirShowExpenses,
                "catalogSeeded" to catalogSeeded,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val existing = docRef.get().awaitWithTimeout()
            if (existing.exists()) {
                docRef.update(updatePayload).awaitWithTimeout()
            } else {
                val createPayload = updatePayload.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).awaitWithTimeout()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertProduct(product: Product): Result<Unit> {
        val syncId = sanitizeSyncId(product.syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$syncId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("products").document(syncId)
            docPath = docRef.path

            val cloudImageKey = ImageUtils.encodeProductImageForCloudSync(product.imageUri)

            val updatePayload = mutableMapOf<String, Any>(
                "name" to product.name.trim().ifBlank { "Produk" }.take(150),
                "category" to product.category.trim().ifBlank { "Lainnya" }.take(80),
                "unit" to product.unit.trim().ifBlank { "pcs" }.take(30),
                "barcode" to product.barcode.trim().take(100),
                "costPrice" to product.costPrice.coerceAtLeast(0.0),
                "sellingPrice" to product.sellingPrice.coerceAtLeast(0.0),
                "stock" to if (product.isUnlimitedStock) 0.0 else product.stock.coerceAtLeast(0.0),
                "unlimitedStock" to product.isUnlimitedStock,
                "minStockAlert" to product.minStockAlert.coerceAtLeast(0.0),
                "supplierName" to product.supplierName.trim().take(120),
                "supplierPhone" to product.supplierPhone.trim().take(40),
                "imageKey" to cloudImageKey,
                "displayOrder" to product.displayOrder,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val existing = docRef.get().awaitWithTimeout()
            if (existing.exists()) {
                docRef.update(updatePayload).awaitWithTimeout()
            } else {
                val createPayload = updatePayload.toMutableMap().apply {
                    put("userId", uid)
                    put("syncId", syncId)
                    put("clientCreatedAt", product.createdAt.coerceAtLeast(0L))
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).awaitWithTimeout()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProductOrder(syncId: String, displayOrder: Int): Result<Unit> {
        val safeId = sanitizeSyncId(syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("products").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "displayOrder" to displayOrder,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWithTimeout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun decrementProductStock(syncId: String, quantityDelta: Double): Result<Unit> {
        val safeId = sanitizeSyncId(syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("products").document(safeId)
            docPath = docRef.path
            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (snapshot.exists()) {
                    val isUnlimited = snapshot.getBoolean("unlimitedStock") ?: false
                    if (!isUnlimited) {
                        val currentStock = (snapshot.get("stock") as? Number)?.toDouble() ?: 0.0
                        val newStock = maxOf(0.0, currentStock - quantityDelta)
                        tx.update(
                            docRef,
                            mapOf(
                                "stock" to newStock,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                null
            }.awaitWithTimeout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(syncId: String): Result<Unit> {
        val safeId = sanitizeSyncId(syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("products").document(safeId)
            docPath = docRef.path
            docRef.delete().awaitWithTimeout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createTransaction(transaction: Transaction): Result<Unit> {
        val syncId = sanitizeSyncId(transaction.syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$syncId"
        return try {
            val uid = requireUserId()
            val itemsList = transaction.items.take(200).map { item ->
                mapOf<String, Any>(
                    "productId" to item.productId,
                    "productName" to item.productName,
                    "category" to item.category,
                    "unit" to item.unit,
                    "costPrice" to item.costPrice.coerceAtLeast(0.0),
                    "sellingPrice" to item.sellingPrice.coerceAtLeast(0.0),
                    "quantity" to item.quantity.coerceAtLeast(0.0),
                    "subtotal" to item.subtotal.coerceAtLeast(0.0)
                )
            }
            if (itemsList.isEmpty()) {
                return Result.failure(IllegalArgumentException("Transaksi tidak memiliki item untuk disinkronkan."))
            }

            val docRef = db.collection("users").document(uid).collection("transactions").document(syncId)
            docPath = docRef.path
            val existing = docRef.get().awaitWithTimeout()
            if (existing.exists()) {
                // Only 'paid' can be updated safely per firestore.rules
                docRef.update(
                    mapOf(
                        "paid" to transaction.isPaid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWithTimeout()
            } else {
                val payload = mapOf<String, Any>(
                    "userId" to uid,
                    "syncId" to syncId,
                    "transactionCode" to transaction.transactionCode.trim().ifBlank { "LK-TX" }.take(64),
                    "txTimestamp" to transaction.timestamp.coerceAtLeast(0L),
                    "subtotal" to transaction.subtotal.coerceAtLeast(0.0),
                    "discount" to transaction.discount.coerceAtLeast(0.0),
                    "discountNote" to transaction.discountNote.take(150),
                    "ppnRate" to transaction.ppnRate.coerceIn(0.0, 100.0),
                    "ppnAmount" to transaction.ppnAmount.coerceAtLeast(0.0),
                    "total" to transaction.total.coerceAtLeast(0.0),
                    "paymentMethod" to transaction.paymentMethod.trim().ifBlank { "Tunai" }.take(40),
                    "cashReceived" to transaction.cashReceived.coerceAtLeast(0.0),
                    "changeAmount" to transaction.changeAmount.coerceAtLeast(0.0),
                    "customerName" to transaction.customerName.trim().take(120),
                    "customerPhone" to transaction.customerPhone.trim().take(40),
                    "paid" to transaction.isPaid,
                    "items" to itemsList,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).awaitWithTimeout()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markTransactionPaid(syncId: String, isPaid: Boolean): Result<Unit> {
        val safeId = sanitizeSyncId(syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("transactions").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "paid" to isPaid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWithTimeout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(syncId: String): Result<Unit> {
        val safeId = sanitizeSyncId(syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("transactions").document(safeId)
            docPath = docRef.path
            docRef.delete().awaitWithTimeout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertExpense(expense: Expense): Result<Unit> {
        val syncId = sanitizeSyncId(expense.syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$syncId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("expenses").document(syncId)
            docPath = docRef.path

            val updatePayload = mapOf<String, Any>(
                "title" to expense.title.trim().ifBlank { "Pengeluaran" }.take(150),
                "category" to expense.category.trim().ifBlank { "Lainnya" }.take(80),
                "amount" to expense.amount.coerceAtLeast(0.0),
                "expenseTimestamp" to expense.timestamp.coerceAtLeast(0L),
                "note" to expense.note.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val existing = docRef.get().awaitWithTimeout()
            if (existing.exists()) {
                docRef.update(updatePayload).awaitWithTimeout()
            } else {
                val createPayload = updatePayload.toMutableMap().apply {
                    put("userId", uid)
                    put("syncId", syncId)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).awaitWithTimeout()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(syncId: String): Result<Unit> {
        val safeId = sanitizeSyncId(syncId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("expenses").document(safeId)
            docPath = docRef.path
            docRef.delete().awaitWithTimeout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        fun itemsMapsToJsonString(items: List<Map<String, Any>>): String {
            val parsed = items.map { map ->
                TransactionItem(
                    productId = (map["productId"] as? Number)?.toLong() ?: 0L,
                    productName = map["productName"] as? String ?: "",
                    category = map["category"] as? String ?: "",
                    unit = map["unit"] as? String ?: "pcs",
                    costPrice = (map["costPrice"] as? Number)?.toDouble() ?: 0.0,
                    sellingPrice = (map["sellingPrice"] as? Number)?.toDouble() ?: 0.0,
                    quantity = (map["quantity"] as? Number)?.toDouble() ?: 1.0,
                    subtotal = (map["subtotal"] as? Number)?.toDouble() ?: 0.0
                )
            }
            return TransactionItem.listToJsonString(parsed)
        }
    }
}
