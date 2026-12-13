package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.CashDrawerDayRecord
import com.example.data.model.CashDrawerSummary
import com.example.data.model.Expense
import com.example.data.model.StoreProfile
import com.example.data.model.Transaction
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DailyReportHelper {

    fun buildDailyReportText(
        storeProfile: StoreProfile,
        dateTimestamp: Long,
        dayTransactions: List<Transaction>,
        dayExpenses: List<Expense>,
        drawerRecord: CashDrawerDayRecord,
        drawerSummary: CashDrawerSummary
    ): String {
        val lang = storeProfile.language
        val dateText = SimpleDateFormat("dd MMM yyyy", LakuStrings.localeFor(lang)).format(Date(dateTimestamp))
        val revenue = dayTransactions.sumOf { it.total }
        val costSold = dayTransactions.sumOf { tx -> tx.items.sumOf { it.costPrice * it.quantity } }
        val grossProfit = maxOf(0.0, revenue - costSold)
        val totalOpExpense = dayExpenses.sumOf { it.amount }
        val netProfit = grossProfit - totalOpExpense

        return buildString {
            appendLine("📊 *${LakuStrings.get("daily_report_header", lang)}*")
            appendLine("${storeProfile.storeName} ($dateText)")
            if (storeProfile.ownerName.isNotBlank()) {
                appendLine("${LakuStrings.get("cashier_label", lang)}: ${storeProfile.ownerName}")
            }
            appendLine("────────────────────")
            appendLine("💰 *${LakuStrings.get("daily_report_sales_section", lang)}*")
            appendLine("• ${LakuStrings.get("revenue", lang)}: ${FormatUtils.formatRupiah(revenue)} (${dayTransactions.size}x)")
            appendLine("• ${LakuStrings.get("cost_sold", lang)}: ${FormatUtils.formatRupiah(costSold)}")
            appendLine("• ${LakuStrings.get("gross_profit", lang)}: ${FormatUtils.formatRupiah(grossProfit)}")
            appendLine("• ${LakuStrings.get("store_expense", lang)}: ${FormatUtils.formatRupiah(totalOpExpense)} (${dayExpenses.size}x)")
            appendLine("• *${LakuStrings.get("net_profit", lang)}: ${FormatUtils.formatRupiah(netProfit)}*")
            appendLine()
            appendLine("💵 *${LakuStrings.get("cash_drawer_dashboard_title", lang)}*")
            appendLine("• ${LakuStrings.get("cash_drawer_opening_short", lang)}: ${FormatUtils.formatRupiah(drawerSummary.openingBalance)}")
            if (drawerRecord.note.isNotBlank()) {
                appendLine("  (${drawerRecord.note})")
            }
            appendLine("• + ${LakuStrings.get("cash_drawer_cash_sales", lang)}: ${FormatUtils.formatRupiah(drawerSummary.cashSalesTotal)} (${drawerSummary.cashTxCount}x)")
            appendLine("• - ${LakuStrings.get("cash_drawer_cash_expenses", lang)}: ${FormatUtils.formatRupiah(drawerSummary.cashExpensesTotal)}")
            appendLine("• *= ${LakuStrings.get("cash_drawer_expected_full", lang)}: ${FormatUtils.formatRupiah(drawerSummary.expectedDrawerCash)}*")
            appendLine()
            appendLine("💳 *${LakuStrings.get("daily_report_non_cash_section", lang)}*")
            appendLine("• QRIS: ${FormatUtils.formatRupiah(drawerSummary.qrisTotal)}")
            appendLine("• ${LakuStrings.get("transfer", lang)}: ${FormatUtils.formatRupiah(drawerSummary.transferTotal)}")
            appendLine("• ${LakuStrings.get("debit_credit", lang)}: ${FormatUtils.formatRupiah(drawerSummary.debitCreditTotal)}")
            appendLine("• ${LakuStrings.get("debt", lang)}: ${FormatUtils.formatRupiah(drawerSummary.kasbonTotal)}")
            appendLine("• Total Non-Tunai: ${FormatUtils.formatRupiah(drawerSummary.nonCashSalesTotal)} (${drawerSummary.nonCashTxCount}x)")
            if (dayExpenses.isNotEmpty()) {
                appendLine()
                appendLine("🧾 *${LakuStrings.get("expense_records_title", lang)}*")
                dayExpenses.take(15).forEach { exp ->
                    appendLine("- ${exp.title}: ${FormatUtils.formatRupiah(exp.amount)}")
                }
                if (dayExpenses.size > 15) {
                    appendLine("  +${dayExpenses.size - 15} lainnya...")
                }
            }
            appendLine("────────────────────")
            append("Laku Kasir Pro v${storeProfile.appVersion}")
        }
    }

    fun generateDailyReportPdfBytes(
        storeProfile: StoreProfile,
        dateTimestamp: Long,
        dayTransactions: List<Transaction>,
        dayExpenses: List<Expense>,
        drawerRecord: CashDrawerDayRecord,
        drawerSummary: CashDrawerSummary
    ): PdfDocument {
        val lang = storeProfile.language
        val dateText = SimpleDateFormat("dd MMM yyyy", LakuStrings.localeFor(lang)).format(Date(dateTimestamp))
        val revenue = dayTransactions.sumOf { it.total }
        val costSold = dayTransactions.sumOf { tx -> tx.items.sumOf { it.costPrice * it.quantity } }
        val grossProfit = maxOf(0.0, revenue - costSold)
        val totalOpExpense = dayExpenses.sumOf { it.amount }
        val netProfit = grossProfit - totalOpExpense

        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#15803D")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14532D")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#15803D")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1.2f
        }

        var y = 44f
        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 40f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
        }

        fun drawRow(label: String, value: String, boldHighlight: Boolean = false) {
            ensureSpace(22f)
            val pLabel = if (boldHighlight) sectionPaint.apply { textSize = 12.5f } else labelPaint
            val pValue = if (boldHighlight) highlightPaint else valuePaint
            canvas.drawText(label, margin, y, pLabel)
            canvas.drawText(value, pageWidth - margin, y, pValue)
            y += 20f
        }

        canvas.drawText(LakuStrings.get("daily_report_header", lang), margin, y, titlePaint)
        y += 20f
        canvas.drawText("${storeProfile.storeName} • $dateText • ${LakuStrings.get("cashier_label", lang)}: ${storeProfile.ownerName}", margin, y, subtitlePaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 24f

        canvas.drawText(LakuStrings.get("daily_report_sales_section", lang), margin, y, sectionPaint)
        y += 20f
        drawRow("${LakuStrings.get("revenue", lang)} (${dayTransactions.size}x)", FormatUtils.formatRupiah(revenue))
        drawRow(LakuStrings.get("cost_sold", lang), FormatUtils.formatRupiah(costSold))
        drawRow(LakuStrings.get("gross_profit", lang), FormatUtils.formatRupiah(grossProfit))
        drawRow("${LakuStrings.get("store_expense", lang)} (${dayExpenses.size}x)", "- ${FormatUtils.formatRupiah(totalOpExpense)}")
        drawRow(LakuStrings.get("net_profit", lang), FormatUtils.formatRupiah(netProfit), boldHighlight = true)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 24f

        canvas.drawText(LakuStrings.get("cash_drawer_dashboard_title", lang), margin, y, sectionPaint)
        y += 20f
        val openingLabel = if (drawerRecord.note.isNotBlank()) {
            "${LakuStrings.get("cash_drawer_opening_short", lang)} (${drawerRecord.note})"
        } else {
            LakuStrings.get("cash_drawer_opening_short", lang)
        }
        drawRow(openingLabel, FormatUtils.formatRupiah(drawerSummary.openingBalance))
        drawRow("+ ${LakuStrings.get("cash_drawer_cash_sales", lang)} (${drawerSummary.cashTxCount}x)", FormatUtils.formatRupiah(drawerSummary.cashSalesTotal))
        drawRow("- ${LakuStrings.get("cash_drawer_cash_expenses", lang)}", FormatUtils.formatRupiah(drawerSummary.cashExpensesTotal))
        drawRow("= ${LakuStrings.get("cash_drawer_expected_full", lang)}", FormatUtils.formatRupiah(drawerSummary.expectedDrawerCash), boldHighlight = true)
        y += 6f
        canvas.drawText(LakuStrings.get("cash_drawer_not_expense_badge", lang), margin, y, subtitlePaint)
        y += 16f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 24f

        canvas.drawText(LakuStrings.get("daily_report_non_cash_section", lang), margin, y, sectionPaint)
        y += 20f
        drawRow("QRIS", FormatUtils.formatRupiah(drawerSummary.qrisTotal))
        drawRow(LakuStrings.get("transfer", lang), FormatUtils.formatRupiah(drawerSummary.transferTotal))
        drawRow(LakuStrings.get("debit_credit", lang), FormatUtils.formatRupiah(drawerSummary.debitCreditTotal))
        drawRow(LakuStrings.get("debt", lang), FormatUtils.formatRupiah(drawerSummary.kasbonTotal))
        drawRow("Total Non-Tunai (${drawerSummary.nonCashTxCount}x)", FormatUtils.formatRupiah(drawerSummary.nonCashSalesTotal), boldHighlight = true)

        if (dayExpenses.isNotEmpty()) {
            y += 8f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 24f
            canvas.drawText(LakuStrings.get("expense_records_title", lang), margin, y, sectionPaint)
            y += 20f
            dayExpenses.forEach { exp ->
                drawRow("${exp.title} (${exp.category})", FormatUtils.formatRupiah(exp.amount))
            }
        }

        if (drawerRecord.history.isNotEmpty()) {
            y += 8f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 24f
            canvas.drawText(LakuStrings.get("cash_drawer_history_title", lang), margin, y, sectionPaint)
            y += 20f
            val timeFmt = SimpleDateFormat("HH:mm", LakuStrings.localeFor(lang))
            drawerRecord.history.forEach { rev ->
                val notePart = if (rev.note.isNotBlank()) " • ${rev.note}" else ""
                drawRow(
                    "${timeFmt.format(Date(rev.timestamp))}$notePart",
                    "${FormatUtils.formatRupiah(rev.previousAmount)} → ${FormatUtils.formatRupiah(rev.newAmount)}"
                )
            }
        }

        doc.finishPage(page)
        return doc
    }

    fun downloadDailyReportPdf(
        context: Context,
        storeProfile: StoreProfile,
        dateTimestamp: Long,
        dayTransactions: List<Transaction>,
        dayExpenses: List<Expense>,
        drawerRecord: CashDrawerDayRecord,
        drawerSummary: CashDrawerSummary
    ): Boolean {
        return try {
            val doc = generateDailyReportPdfBytes(
                storeProfile, dateTimestamp, dayTransactions, dayExpenses, drawerRecord, drawerSummary
            )
            val dateKey = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(dateTimestamp))
            val filename = "Laporan_Harian_${dateKey}_${System.currentTimeMillis()}.pdf"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/LakuKasir")
                }
                val pdfUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (pdfUri != null) {
                    val out: OutputStream? = resolver.openOutputStream(pdfUri)
                    if (out != null) {
                        out.use {
                            doc.writeTo(it)
                            doc.close()
                            it.flush()
                        }
                        Toast.makeText(
                            context,
                            LakuStrings.get("daily_report_saved_toast", storeProfile.language),
                            Toast.LENGTH_LONG
                        ).show()
                        return true
                    }
                }
                doc.close()
                false
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val folder = File(downloadsDir, "LakuKasir").apply { mkdirs() }
                val file = File(folder, filename)
                FileOutputStream(file).use { fos ->
                    doc.writeTo(fos)
                    doc.close()
                    fos.flush()
                }
                Toast.makeText(
                    context,
                    LakuStrings.get("daily_report_saved_toast", storeProfile.language),
                    Toast.LENGTH_LONG
                ).show()
                true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "PDF Error: ${e.message}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shareDailyReportPdf(
        context: Context,
        storeProfile: StoreProfile,
        dateTimestamp: Long,
        dayTransactions: List<Transaction>,
        dayExpenses: List<Expense>,
        drawerRecord: CashDrawerDayRecord,
        drawerSummary: CashDrawerSummary
    ) {
        try {
            val doc = generateDailyReportPdfBytes(
                storeProfile, dateTimestamp, dayTransactions, dayExpenses, drawerRecord, drawerSummary
            )
            val dateKey = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(dateTimestamp))
            val cacheDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(cacheDir, "Laporan_Harian_$dateKey.pdf")
            FileOutputStream(file).use { fos ->
                doc.writeTo(fos)
                doc.close()
                fos.flush()
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val summaryText = buildDailyReportText(
                storeProfile, dateTimestamp, dayTransactions, dayExpenses, drawerRecord, drawerSummary
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, LakuStrings.get("daily_report_dialog_title", storeProfile.language))
            )
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Share Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
