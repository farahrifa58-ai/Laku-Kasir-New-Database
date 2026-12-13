package com.example

import com.example.data.model.CashDrawerCalculator
import com.example.data.model.Expense
import com.example.data.model.StoreProfile
import com.example.data.model.Transaction
import com.example.util.DailyReportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CashDrawerTest {

    @Test
    fun `computeSummary calculates physical drawer cash excluding non-cash methods`() {
        val dayStart = CashDrawerCalculator.startOfDayMillis(1_700_000_000_000L)
        val dayEnd = CashDrawerCalculator.endOfDayMillis(1_700_000_000_000L)
        val inDay = dayStart + 3_600_000L
        val yesterday = dayStart - 3_600_000L

        val txs = listOf(
            Transaction(transactionCode = "T1", timestamp = inDay, subtotal = 50_000.0, total = 50_000.0, paymentMethod = "Tunai"),
            Transaction(transactionCode = "T2", timestamp = inDay + 1000, subtotal = 25_000.0, total = 25_000.0, paymentMethod = "Tunai"),
            Transaction(transactionCode = "T3", timestamp = inDay + 2000, subtotal = 40_000.0, total = 40_000.0, paymentMethod = "QRIS"),
            Transaction(transactionCode = "T4", timestamp = inDay + 3000, subtotal = 60_000.0, total = 60_000.0, paymentMethod = "Transfer"),
            Transaction(transactionCode = "T5", timestamp = inDay + 4000, subtotal = 30_000.0, total = 30_000.0, paymentMethod = "Debit/Kredit"),
            Transaction(transactionCode = "T6", timestamp = inDay + 5000, subtotal = 15_000.0, total = 15_000.0, paymentMethod = "Kasbon", isPaid = false),
            Transaction(transactionCode = "OLD", timestamp = yesterday, subtotal = 99_000.0, total = 99_000.0, paymentMethod = "Tunai")
        )

        val expenses = listOf(
            Expense(title = "Beli Es Batu", category = "Operasional & Plastik", amount = 20_000.0, timestamp = inDay + 6000),
            Expense(title = "Kresek", category = "Operasional & Plastik", amount = 10_000.0, timestamp = inDay + 7000),
            Expense(title = "Kemarin", category = "Lainnya", amount = 50_000.0, timestamp = yesterday)
        )

        val summary = CashDrawerCalculator.computeSummary(
            openingBalance = 100_000.0,
            transactions = txs,
            expenses = expenses,
            startMillis = dayStart,
            endMillis = dayEnd
        )

        assertEquals(100_000.0, summary.openingBalance, 0.01)
        assertEquals(75_000.0, summary.cashSalesTotal, 0.01)
        assertEquals(30_000.0, summary.cashExpensesTotal, 0.01)
        // Expected drawer cash = 100,000 + 75,000 - 30,000 = 145,000
        assertEquals(145_000.0, summary.expectedDrawerCash, 0.01)

        // Non-cash recorded separately and does not inflate drawer cash
        assertEquals(40_000.0, summary.qrisTotal, 0.01)
        assertEquals(60_000.0, summary.transferTotal, 0.01)
        assertEquals(30_000.0, summary.debitCreditTotal, 0.01)
        assertEquals(15_000.0, summary.kasbonTotal, 0.01)
        assertEquals(145_000.0, summary.nonCashSalesTotal, 0.01)
        assertEquals(2, summary.cashTxCount)
        assertEquals(4, summary.nonCashTxCount)
        assertEquals(2, summary.expenseCount)
    }

    @Test
    fun `recordOpeningChange updates active balance and keeps same-day revision history`() {
        val dateKey = "2026-12-12"
        val first = CashDrawerCalculator.recordOpeningChange(
            existing = null,
            dateKey = dateKey,
            newAmount = 100_000.0,
            note = "Modal kembalian pagi",
            timestamp = 1_000L
        )
        assertEquals(100_000.0, first.activeAmount, 0.01)
        assertEquals(1, first.history.size)
        assertEquals(0.0, first.history.first().previousAmount, 0.01)
        assertEquals(100_000.0, first.history.first().newAmount, 0.01)

        val second = CashDrawerCalculator.recordOpeningChange(
            existing = first,
            dateKey = dateKey,
            newAmount = 150_000.0,
            note = "Tambah pecahan 5rb",
            timestamp = 2_000L
        )
        assertEquals(150_000.0, second.activeAmount, 0.01)
        assertEquals(2, second.history.size)
        assertEquals(100_000.0, second.history[0].previousAmount, 0.01)
        assertEquals(150_000.0, second.history[0].newAmount, 0.01)
        assertEquals("Tambah pecahan 5rb", second.history[0].note)
    }

    @Test
    fun `buildDailyReportText includes cash drawer reconciliation and non-cash breakdown`() {
        val now = 1_700_000_000_000L
        val dayStart = CashDrawerCalculator.startOfDayMillis(now)
        val dayEnd = CashDrawerCalculator.endOfDayMillis(now)
        val txs = listOf(
            Transaction(transactionCode = "LK-1", timestamp = now, subtotal = 50_000.0, total = 50_000.0, paymentMethod = "Tunai"),
            Transaction(transactionCode = "LK-2", timestamp = now, subtotal = 20_000.0, total = 20_000.0, paymentMethod = "QRIS")
        )
        val expenses = listOf(
            Expense(title = "Es Batu", category = "Operasional & Plastik", amount = 10_000.0, timestamp = now)
        )
        val record = CashDrawerCalculator.recordOpeningChange(null, "2026-12-12", 100_000.0, "Modal pagi", now)
        val summary = CashDrawerCalculator.computeSummary(record.activeAmount, txs, expenses, dayStart, dayEnd)

        val reportText = DailyReportHelper.buildDailyReportText(
            storeProfile = StoreProfile(storeName = "Es Teh Beda", ownerName = "Rafline", language = "id"),
            dateTimestamp = now,
            dayTransactions = txs,
            dayExpenses = expenses,
            drawerRecord = record,
            drawerSummary = summary
        )

        assertTrue(reportText.contains("Saldo Awal Laci"))
        assertTrue(reportText.contains("Penjualan Tunai"))
        assertTrue(reportText.contains("Pengeluaran Tunai"))
        assertTrue(reportText.contains("Total Uang Tunai di Laci Seharusnya"))
        assertTrue(reportText.contains("QRIS"))
        assertTrue(reportText.contains("Modal pagi"))
    }
}
