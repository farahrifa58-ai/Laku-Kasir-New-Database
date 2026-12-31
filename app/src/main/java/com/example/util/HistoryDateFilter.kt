package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class HistoryDatePreset {
    ALL,
    TODAY,
    YESTERDAY,
    LAST_7_DAYS,
    CUSTOM
}

object HistoryDateFilter {

    fun utcDatePickerMillisToLocalDayRange(
        utcMillis: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val year = utcCal.get(Calendar.YEAR)
        val month = utcCal.get(Calendar.MONTH)
        val day = utcCal.get(Calendar.DAY_OF_MONTH)

        val startCal = Calendar.getInstance(zone).apply {
            set(year, month, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance(zone).apply {
            set(year, month, day, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun dateRangeForPreset(
        preset: HistoryDatePreset,
        customUtcDateMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long>? {
        return when (preset) {
            HistoryDatePreset.ALL -> null
            HistoryDatePreset.TODAY -> {
                val start = Calendar.getInstance(zone).apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val end = Calendar.getInstance(zone).apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }
                start.timeInMillis to end.timeInMillis
            }
            HistoryDatePreset.YESTERDAY -> {
                val cal = Calendar.getInstance(zone).apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_MONTH, -1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val startMs = cal.timeInMillis
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                startMs to cal.timeInMillis
            }
            HistoryDatePreset.LAST_7_DAYS -> {
                val start = Calendar.getInstance(zone).apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_MONTH, -6)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val end = Calendar.getInstance(zone).apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }
                start.timeInMillis to end.timeInMillis
            }
            HistoryDatePreset.CUSTOM -> {
                customUtcDateMillis?.let { utcDatePickerMillisToLocalDayRange(it, zone) }
            }
        }
    }

    fun matchesDateRange(timestamp: Long, range: Pair<Long, Long>?): Boolean {
        if (range == null) return true
        return timestamp in range.first..range.second
    }

    fun formatLocalDayLabel(utcMillis: Long, lang: String = "id"): String {
        val (startMs, _) = utcDatePickerMillisToLocalDayRange(utcMillis)
        val locale = if (lang == "en") Locale.ENGLISH else Locale("id", "ID")
        return SimpleDateFormat("dd MMM yyyy", locale).format(Date(startMs))
    }

    fun formatLocalTimestampDayLabel(localMillis: Long, lang: String = "id"): String {
        val locale = if (lang == "en") Locale.ENGLISH else Locale("id", "ID")
        return SimpleDateFormat("dd MMM yyyy", locale).format(Date(localMillis))
    }

    /**
     * Converts a local calendar timestamp to the UTC midnight millis expected by Material 3 DatePicker.
     */
    fun localDayToUtcDatePickerMillis(
        localMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): Long {
        val localCal = Calendar.getInstance(zone).apply { timeInMillis = localMillis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Returns true if [utcDateMillis] is null (auto today) or represents the same local calendar day as [nowMillis].
     */
    fun isSameLocalDayAsNow(
        utcDateMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (utcDateMillis == null) return true
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
        val nowCal = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        return utcCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
            utcCal.get(Calendar.MONTH) == nowCal.get(Calendar.MONTH) &&
            utcCal.get(Calendar.DAY_OF_MONTH) == nowCal.get(Calendar.DAY_OF_MONTH)
    }

    /**
     * Combines the chosen UTC calendar day from Material 3 DatePicker with the local time-of-day
     * from [nowMillis]. If [utcDateMillis] is null or represents today, returns [nowMillis] unchanged.
     */
    fun combineUtcDateWithCurrentTime(
        utcDateMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (utcDateMillis == null || isSameLocalDayAsNow(utcDateMillis, nowMillis, zone)) {
            return nowMillis
        }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
        val nowCal = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        return Calendar.getInstance(zone).apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, nowCal.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, nowCal.get(Calendar.MINUTE))
            set(Calendar.SECOND, nowCal.get(Calendar.SECOND))
            set(Calendar.MILLISECOND, nowCal.get(Calendar.MILLISECOND))
        }.timeInMillis
    }
}
