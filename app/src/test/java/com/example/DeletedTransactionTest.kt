package com.example

import com.example.data.model.DeletedTransaction
import com.example.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeletedTransactionTest {

    private fun sampleTx(code: String, syncId: String, total: Double = 15000.0): Transaction {
        return Transaction(
            id = 1,
            transactionCode = code,
            timestamp = 1_797_000_000_000L,
            subtotal = total,
            total = total,
            paymentMethod = "Tunai",
            cashReceived = total,
            customerName = "Budi",
            isPaid = true,
            itemsJson = "[]",
            syncId = syncId
        )
    }

    @Test
    fun recordDeletionPrependsNewestDeduplicatesAndEvictsOldest() {
        val tx1 = sampleTx("LK-001", "sync-1")
        val tx2 = sampleTx("LK-002", "sync-2")
        val tx3 = sampleTx("LK-003", "sync-3")

        val (after1, evicted1) = DeletedTransaction.recordDeletion(emptyList(), tx1, deletedAt = 100L, maxItems = 2)
        assertEquals(1, after1.size)
        assertTrue(evicted1.isEmpty())

        val (after2, evicted2) = DeletedTransaction.recordDeletion(after1, tx2, deletedAt = 200L, maxItems = 2)
        assertEquals(listOf("sync-2", "sync-1"), after2.map { it.transaction.syncId })
        assertTrue(evicted2.isEmpty())

        // Re-deleting sync-1 deduplicates and moves it to the top without evicting sync-2
        val (afterDedup, evictedDedup) = DeletedTransaction.recordDeletion(after2, tx1, deletedAt = 250L, maxItems = 2)
        assertEquals(listOf("sync-1", "sync-2"), afterDedup.map { it.transaction.syncId })
        assertEquals(250L, afterDedup.first().deletedAt)
        assertTrue(evictedDedup.isEmpty())

        // Adding a 3rd item with maxItems = 2 evicts the oldest (sync-2)
        val (after3, evicted3) = DeletedTransaction.recordDeletion(afterDedup, tx3, deletedAt = 300L, maxItems = 2)
        assertEquals(listOf("sync-3", "sync-1"), after3.map { it.transaction.syncId })
        assertEquals(listOf("sync-2"), evicted3.map { it.transaction.syncId })
    }

    @Test
    fun removeBySyncIdRemovesOnlyMatchingRecord() {
        val tx1 = sampleTx("LK-001", "sync-1")
        val tx2 = sampleTx("LK-002", "sync-2")
        val (list1, _) = DeletedTransaction.recordDeletion(emptyList(), tx1, deletedAt = 100L)
        val (list2, _) = DeletedTransaction.recordDeletion(list1, tx2, deletedAt = 200L)

        val (afterMissing, removedMissing) = DeletedTransaction.removeBySyncId(list2, "sync-unknown")
        assertNull(removedMissing)
        assertEquals(2, afterMissing.size)

        val (afterRemove, removed) = DeletedTransaction.removeBySyncId(list2, "sync-1")
        assertNotNull(removed)
        assertEquals("LK-001", removed?.transaction?.transactionCode)
        assertEquals(listOf("sync-2"), afterRemove.map { it.transaction.syncId })
    }
}
