package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CashDrawerRevision(
    val timestamp: Long,
    val previousAmount: Double,
    val newAmount: Double,
    val note: String = ""
)

data class CashDrawerDayRecord(
    val dateKey: String,
    val activeAmount: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = 0L,
    val history: List<CashDrawerRevision> = emptyList()
)

data class CashDrawerSummary(
    val openingBalance: Double,
    val cashSalesTotal: Double,
    val cashExpensesTotal: Double,
    val expectedDrawerCash: Double,
    val qrisTotal: Double,
    val transferTotal: Double,
    val debitCreditTotal: Double,
    val kasbonTotal: Double,
    val nonCashSalesTotal: Double,
    val cashTxCount: Int,
    val nonCashTxCount: Int,
    val expenseCount: Int
)

object CashDrawerCalculator {
    private const val MAX_HISTORY_PER_DAY = 30

    fun dateKeyFor(timestamp: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun startOfDayMillis(timestamp: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfDayMillis(timestamp: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun recordOpeningChange(
        existing: CashDrawerDayRecord?,
        dateKey: String,
        newAmount: Double,
        note: String,
        timestamp: Long = System.currentTimeMillis()
    ): CashDrawerDayRecord {
        val sanitizedAmount = newAmount.coerceAtLeast(0.0)
        val cleanNote = note.trim()
        val sameDay = existing != null && existing.dateKey == dateKey
        val previousAmount = if (sameDay) existing!!.activeAmount else 0.0
        val existingHistory = if (sameDay) existing!!.history else emptyList()

        val revision = CashDrawerRevision(
            timestamp = timestamp,
            previousAmount = previousAmount,
            newAmount = sanitizedAmount,
            note = cleanNote
        )

        return CashDrawerDayRecord(
            dateKey = dateKey,
            activeAmount = sanitizedAmount,
            note = cleanNote,
            updatedAt = timestamp,
            history = (listOf(revision) + existingHistory).take(MAX_HISTORY_PER_DAY)
        )
    }

    fun computeSummary(
        openingBalance: Double,
        transactions: List<Transaction>,
        expenses: List<Expense>,
        startMillis: Long,
        endMillis: Long
    ): CashDrawerSummary {
        val safeOpening = openingBalance.coerceAtLeast(0.0)
        val dayTxs = transactions.filter { it.timestamp in startMillis..endMillis }
        val dayExpenses = expenses.filter { it.timestamp in startMillis..endMillis }

        var cashSales = 0.0
        var cashCount = 0
        var qris = 0.0
        var transfer = 0.0
        var debitCredit = 0.0
        var kasbon = 0.0
        var nonCashCount = 0

        for (tx in dayTxs) {
            when {
                tx.paymentMethod.equals("Tunai", ignoreCase = true) -> {
                    cashSales += tx.total
                    cashCount++
                }
                tx.paymentMethod.equals("QRIS", ignoreCase = true) -> {
                    qris += tx.total
                    nonCashCount++
                }
                tx.paymentMethod.equals("Transfer", ignoreCase = true) -> {
                    transfer += tx.total
                    nonCashCount++
                }
                tx.paymentMethod.equals("Debit/Kredit", ignoreCase = true) -> {
                    debitCredit += tx.total
                    nonCashCount++
                }
                tx.paymentMethod.equals("Kasbon", ignoreCase = true) -> {
                    kasbon += tx.total
                    nonCashCount++
                }
                else -> {
                    // Other unknown payment method stays non-cash unless explicitly Tunai
                    nonCashCount++
                }
            }
        }

        val nonCashTotal = dayTxs
            .filterNot { it.paymentMethod.equals("Tunai", ignoreCase = true) }
            .sumOf { it.total }

        val cashExpenses = dayExpenses.sumOf { it.amount }
        val expectedCash = safeOpening + cashSales - cashExpenses

        return CashDrawerSummary(
            openingBalance = safeOpening,
            cashSalesTotal = cashSales,
            cashExpensesTotal = cashExpenses,
            expectedDrawerCash = expectedCash,
            qrisTotal = qris,
            transferTotal = transfer,
            debitCreditTotal = debitCredit,
            kasbonTotal = kasbon,
            nonCashSalesTotal = nonCashTotal,
            cashTxCount = cashCount,
            nonCashTxCount = nonCashCount,
            expenseCount = dayExpenses.size
        )
    }
}
