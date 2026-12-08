package `in`.jojocare.backend

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object ShiftTime {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    fun endMillis(date: LocalDate, start: String, end: String): Long {
        val startDt = date.atTime(LocalTime.parse(start))
        var endDt = date.atTime(LocalTime.parse(end))
        if (!endDt.isAfter(startDt)) endDt = endDt.plusDays(1)
        return endDt.atZone(zone).toInstant().toEpochMilli()
    }

    fun startMillis(date: LocalDate, start: String): Long =
        date.atTime(LocalTime.parse(start)).atZone(zone).toInstant().toEpochMilli()

    fun scheduledMinutes(date: LocalDate, start: String, end: String): Int =
        ((endMillis(date, start, end) - startMillis(date, start)) / 60_000L).toInt().coerceAtLeast(1)

    fun lateMinutes(checkIn: Long, date: LocalDate, shiftStart: String, grace: Int): Int {
        val diff = ((checkIn - startMillis(date, shiftStart)) / 60_000L).toInt()
        return (diff - grace).coerceAtLeast(0)
    }

    fun earlyMinutes(checkOut: Long, date: LocalDate, shiftStart: String, shiftEnd: String, grace: Int): Int {
        val diff = ((endMillis(date, shiftStart, shiftEnd) - checkOut) / 60_000L).toInt()
        return (diff - grace).coerceAtLeast(0)
    }
}
