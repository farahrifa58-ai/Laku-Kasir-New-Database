package com.example

import com.example.data.remote.CloudProduct
import com.example.ui.LakuKasirViewModel
import com.example.util.CashSoundNotifier
import com.example.util.CashSoundPreset
import com.example.util.HistoryDateFilter
import com.example.util.HistoryDatePreset
import com.example.util.TransactionAlertCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class HistoryDateAndSoundTest {

    @Test
    fun utcDatePickerMillisMapsToExactLocalCalendarDayInWib() {
        val jakartaZone = TimeZone.getTimeZone("Asia/Jakarta") // UTC+7
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 13, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val (startMs, endMs) = HistoryDateFilter.utcDatePickerMillisToLocalDayRange(
            utcMillis = utcCal.timeInMillis,
            zone = jakartaZone
        )

        val checkStart = Calendar.getInstance(jakartaZone).apply { timeInMillis = startMs }
        val checkEnd = Calendar.getInstance(jakartaZone).apply { timeInMillis = endMs }

        assertEquals(2026, checkStart.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, checkStart.get(Calendar.MONTH))
        assertEquals(13, checkStart.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, checkStart.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, checkStart.get(Calendar.MINUTE))

        assertEquals(2026, checkEnd.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, checkEnd.get(Calendar.MONTH))
        assertEquals(13, checkEnd.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, checkEnd.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, checkEnd.get(Calendar.MINUTE))
        assertEquals(59, checkEnd.get(Calendar.SECOND))
    }

    @Test
    fun dateRangePresetsFilterTransactionsCorrectly() {
        val jakartaZone = TimeZone.getTimeZone("Asia/Jakarta")
        val nowCal = Calendar.getInstance(jakartaZone).apply {
            set(2026, Calendar.DECEMBER, 13, 17, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = nowCal.timeInMillis
        val yesterdayTx = nowMs - (24 * 60 * 60 * 1000L)
        val fiveDaysAgoTx = nowMs - (5 * 24 * 60 * 60 * 1000L)
        val tenDaysAgoTx = nowMs - (10 * 24 * 60 * 60 * 1000L)

        assertNull(HistoryDateFilter.dateRangeForPreset(HistoryDatePreset.ALL, null, nowMs, jakartaZone))

        val todayRange = HistoryDateFilter.dateRangeForPreset(HistoryDatePreset.TODAY, null, nowMs, jakartaZone)
        assertNotNull(todayRange)
        assertTrue(HistoryDateFilter.matchesDateRange(nowMs, todayRange))
        assertFalse(HistoryDateFilter.matchesDateRange(yesterdayTx, todayRange))

        val yesterdayRange = HistoryDateFilter.dateRangeForPreset(HistoryDatePreset.YESTERDAY, null, nowMs, jakartaZone)
        assertFalse(HistoryDateFilter.matchesDateRange(nowMs, yesterdayRange))
        assertTrue(HistoryDateFilter.matchesDateRange(yesterdayTx, yesterdayRange))

        val weekRange = HistoryDateFilter.dateRangeForPreset(HistoryDatePreset.LAST_7_DAYS, null, nowMs, jakartaZone)
        assertTrue(HistoryDateFilter.matchesDateRange(nowMs, weekRange))
        assertTrue(HistoryDateFilter.matchesDateRange(fiveDaysAgoTx, weekRange))
        assertFalse(HistoryDateFilter.matchesDateRange(tenDaysAgoTx, weekRange))
    }

    @Test
    fun cashSoundNotifierSynthesizesAllPresetsWithoutClipping() {
        val sampleArrays = CashSoundPreset.entries.map { preset ->
            val samples = CashSoundNotifier.generateChaChingPcmSamples(
                sampleRate = CashSoundNotifier.SAMPLE_RATE_HZ,
                preset = preset
            )
            assertTrue("Samples for $preset should not be short", samples.size >= 10_000)

            var peak = 0
            for (s in samples) {
                val v = abs(s.toInt())
                if (v > peak) peak = v
            }
            assertTrue("Chime peak for $preset should be audible (> 5000)", peak > 5000)
            assertTrue("Chime peak for $preset should not clip", peak <= Short.MAX_VALUE.toInt())
            preset to samples
        }.toMap()

        assertFalse(
            "Nada Uang and Mesin Kasir must differ",
            sampleArrays[CashSoundPreset.NADA_UANG]!!.contentEquals(sampleArrays[CashSoundPreset.MESIN_KASIR]!!)
        )
        assertFalse(
            "Mesin Kasir and Bunyi Uang must differ",
            sampleArrays[CashSoundPreset.MESIN_KASIR]!!.contentEquals(sampleArrays[CashSoundPreset.BUNYI_UANG]!!)
        )
        assertEquals(CashSoundPreset.MESIN_KASIR, CashSoundPreset.fromKey("unknown_key"))
        assertEquals(CashSoundPreset.NADA_UANG, CashSoundPreset.fromKey("nada_uang"))
        assertEquals(CashSoundPreset.BUNYI_UANG, CashSoundPreset.fromKey("bunyi_uang"))
    }

    @Test
    fun incomingTransactionNotificationGuardSkipsInitialHistoryAndOldItems() {
        val now = 1_797_000_000_000L

        // Blocked before initial server sync completes
        assertFalse(
            LakuKasirViewModel.shouldNotifyIncomingTransaction(
                hasCompletedInitialSync = false,
                existingExists = false,
                isPendingDelete = false,
                txTimestamp = now - 1_000L,
                nowMillis = now
            )
        )

        // Blocked if already present locally
        assertFalse(
            LakuKasirViewModel.shouldNotifyIncomingTransaction(
                hasCompletedInitialSync = true,
                existingExists = true,
                isPendingDelete = false,
                txTimestamp = now - 1_000L,
                nowMillis = now
            )
        )

        // Blocked if older than 15 minutes
        assertFalse(
            LakuKasirViewModel.shouldNotifyIncomingTransaction(
                hasCompletedInitialSync = true,
                existingExists = false,
                isPendingDelete = false,
                txTimestamp = now - (20 * 60 * 1000L),
                nowMillis = now
            )
        )

        // Allowed for fresh live incoming transaction after initial sync
        assertTrue(
            LakuKasirViewModel.shouldNotifyIncomingTransaction(
                hasCompletedInitialSync = true,
                existingExists = false,
                isPendingDelete = false,
                txTimestamp = now - 2_000L,
                nowMillis = now
            )
        )
    }

    @Test
    fun transactionAlertCoordinatorPreventsDoubleNotificationAndStoresDisplayOrder() {
        TransactionAlertCoordinator.clearSessionClaims()

        assertFalse(TransactionAlertCoordinator.tryClaimTransactionAlert(""))
        assertTrue(TransactionAlertCoordinator.tryClaimTransactionAlert("tx_sync_001"))
        // Second claim from background/foreground race must fail cleanly
        assertFalse(TransactionAlertCoordinator.tryClaimTransactionAlert("tx_sync_001"))

        TransactionAlertCoordinator.markHandled("tx_sync_002")
        assertFalse(TransactionAlertCoordinator.tryClaimTransactionAlert("tx_sync_002"))

        val legacyProduct = CloudProduct(syncId = "p1", name = "Es Teh")
        assertNull(legacyProduct.displayOrder)

        val orderedProduct = CloudProduct(syncId = "p2", name = "Kopi", displayOrder = 2)
        assertEquals(2, orderedProduct.displayOrder)
    }

    @Test
    fun backdatedTransactionDatePreservesTimeAndMatchesSelectedDay() {
        val jakartaZone = TimeZone.getTimeZone("Asia/Jakarta") // UTC+7
        val nowCal = Calendar.getInstance(jakartaZone).apply {
            set(2026, Calendar.DECEMBER, 30, 14, 25, 30)
            set(Calendar.MILLISECOND, 123)
        }
        val nowMs = nowCal.timeInMillis

        // Null date keeps exact current timestamp
        assertEquals(nowMs, HistoryDateFilter.combineUtcDateWithCurrentTime(null, nowMs, jakartaZone))
        assertTrue(HistoryDateFilter.isSameLocalDayAsNow(null, nowMs, jakartaZone))

        // Today in UTC picker format keeps exact current timestamp
        val todayUtc = HistoryDateFilter.localDayToUtcDatePickerMillis(nowMs, jakartaZone)
        assertTrue(HistoryDateFilter.isSameLocalDayAsNow(todayUtc, nowMs, jakartaZone))
        assertEquals(nowMs, HistoryDateFilter.combineUtcDateWithCurrentTime(todayUtc, nowMs, jakartaZone))

        // Picking 28 Dec 2026 produces 28 Dec 2026 14:25:30.123 WIB
        val missedUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 28, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertFalse(HistoryDateFilter.isSameLocalDayAsNow(missedUtc, nowMs, jakartaZone))

        val combined = HistoryDateFilter.combineUtcDateWithCurrentTime(missedUtc, nowMs, jakartaZone)
        val resultCal = Calendar.getInstance(jakartaZone).apply { timeInMillis = combined }
        assertEquals(2026, resultCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, resultCal.get(Calendar.MONTH))
        assertEquals(28, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(14, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(25, resultCal.get(Calendar.MINUTE))
        assertEquals(30, resultCal.get(Calendar.SECOND))
    }
}
