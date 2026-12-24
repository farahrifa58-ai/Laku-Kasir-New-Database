package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

data class DeletedTransaction(
    val transaction: Transaction,
    val deletedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val MAX_DELETED_HISTORY = 100

        /**
         * Prepends a deleted transaction (newest first), deduplicates by syncId,
         * trims beyond [maxItems], and returns `(updatedList, evictedRecords)`.
         */
        fun recordDeletion(
            existing: List<DeletedTransaction>,
            transaction: Transaction,
            deletedAt: Long = System.currentTimeMillis(),
            maxItems: Int = MAX_DELETED_HISTORY
        ): Pair<List<DeletedTransaction>, List<DeletedTransaction>> {
            val cleaned = if (transaction.syncId.isNotBlank()) {
                existing.filterNot { it.transaction.syncId == transaction.syncId }
            } else {
                existing
            }
            val combined = listOf(DeletedTransaction(transaction = transaction, deletedAt = deletedAt)) + cleaned
            val kept = combined.take(maxItems.coerceAtLeast(1))
            val evicted = if (combined.size > kept.size) combined.drop(kept.size) else emptyList()
            return kept to evicted
        }

        fun removeBySyncId(
            existing: List<DeletedTransaction>,
            syncId: String
        ): Pair<List<DeletedTransaction>, DeletedTransaction?> {
            if (syncId.isBlank()) return existing to null
            val target = existing.firstOrNull { it.transaction.syncId == syncId }
            if (target == null) return existing to null
            return existing.filterNot { it.transaction.syncId == syncId } to target
        }

        fun toJsonString(list: List<DeletedTransaction>): String {
            val arr = JSONArray()
            list.forEach { entry ->
                val tx = entry.transaction
                val obj = JSONObject().apply {
                    put("deletedAt", entry.deletedAt)
                    put("transactionCode", tx.transactionCode)
                    put("timestamp", tx.timestamp)
                    put("subtotal", tx.subtotal)
                    put("discount", tx.discount)
                    put("discountNote", tx.discountNote)
                    put("ppnRate", tx.ppnRate)
                    put("ppnAmount", tx.ppnAmount)
                    put("total", tx.total)
                    put("paymentMethod", tx.paymentMethod)
                    put("cashReceived", tx.cashReceived)
                    put("changeAmount", tx.changeAmount)
                    put("customerName", tx.customerName)
                    put("customerPhone", tx.customerPhone)
                    put("isPaid", tx.isPaid)
                    put("itemsJson", tx.itemsJson)
                    if (!tx.paymentProofUri.isNullOrBlank()) {
                        put("paymentProofUri", tx.paymentProofUri)
                    }
                    put("syncId", tx.syncId)
                    put("updatedAt", tx.updatedAt)
                }
                arr.put(obj)
            }
            return arr.toString()
        }

        fun fromJsonString(raw: String?): List<DeletedTransaction> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val syncId = obj.optString("syncId", "").trim()
                        val code = obj.optString("transactionCode", "").trim()
                        if (code.isEmpty() && syncId.isEmpty()) continue
                        val proofRaw = obj.optString("paymentProofUri", "").trim().ifBlank { null }
                        val tx = Transaction(
                            id = 0,
                            transactionCode = code.ifBlank { "LK-TX" },
                            timestamp = obj.optLong("timestamp", 0L),
                            subtotal = obj.optDouble("subtotal", 0.0),
                            discount = obj.optDouble("discount", 0.0),
                            discountNote = obj.optString("discountNote", ""),
                            ppnRate = obj.optDouble("ppnRate", 0.0),
                            ppnAmount = obj.optDouble("ppnAmount", 0.0),
                            total = obj.optDouble("total", 0.0),
                            paymentMethod = obj.optString("paymentMethod", "Tunai"),
                            cashReceived = obj.optDouble("cashReceived", 0.0),
                            changeAmount = obj.optDouble("changeAmount", 0.0),
                            customerName = obj.optString("customerName", ""),
                            customerPhone = obj.optString("customerPhone", ""),
                            isPaid = obj.optBoolean("isPaid", true),
                            itemsJson = obj.optString("itemsJson", "[]"),
                            paymentProofUri = proofRaw,
                            syncId = syncId,
                            updatedAt = obj.optLong("updatedAt", 0L),
                            isSynced = false
                        )
                        add(
                            DeletedTransaction(
                                transaction = tx,
                                deletedAt = obj.optLong("deletedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
