package `in`.jojocare.app.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

fun money(paise: Long): String {
    val sign = if (paise < 0) "-" else ""
    val abs = kotlin.math.abs(paise)
    return "$sign₹${group(abs / 100)}.${(abs % 100).toString().padStart(2, '0')}"
}

fun group(value: Long): String {
    val text = value.toString()
    if (text.length <= 3) return text
    val head = text.dropLast(3)
    val tail = text.takeLast(3)
    val parts = mutableListOf<String>()
    var rest = head
    while (rest.length > 2) {
        parts += rest.takeLast(2)
        rest = rest.dropLast(2)
    }
    if (rest.isNotEmpty()) parts += rest
    return parts.asReversed().joinToString(",") + ",$tail"
}

fun rupeesToPaise(raw: String): Long {
    val text = raw.trim().replace(",", "").replace("₹", "")
    if (text.isBlank()) return 0
    val parts = text.split(".")
    val rupees = parts[0].toLongOrNull() ?: return 0
    val paise = if (parts.size > 1) parts[1].padEnd(2, '0').take(2).toLongOrNull() ?: 0 else 0
    return rupees * 100 + paise
}

fun Long.clock(): String {
    val time = java.time.Instant.ofEpochMilli(this).atZone(java.time.ZoneId.of("Asia/Kolkata"))
    return "%02d:%02d".format(time.hour, time.minute)
}

fun Long.stamp(): String {
    val time = java.time.Instant.ofEpochMilli(this).atZone(java.time.ZoneId.of("Asia/Kolkata"))
    return "${time.dayOfMonth} ${time.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${clock()}"
}

fun minutes(value: Int): String = if (value <= 0) "0m" else "${value / 60}h ${value % 60}m"

fun unitLabel(unit: String) = when (unit) {
    "MONTH" -> "month"
    "VISIT" -> "visit"
    "DAY" -> "day"
    else -> unit.lowercase()
}

fun carePrice(paise: Long, unit: String): String {
    val abs = kotlin.math.abs(paise)
    val amount = if (abs % 100L == 0L) "₹${group(abs / 100)}" else money(paise)
    val suffix = when (unit) {
        "MONTH" -> "/month"
        "VISIT" -> "/visit"
        "DAY" -> "/day"
        else -> "/${unitLabel(unit)}"
    }
    return amount + suffix
}

fun metersBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val radius = 6_371_000.0
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dp = Math.toRadians(lat2 - lat1)
    val dl = Math.toRadians(lon2 - lon1)
    val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
    return radius * 2 * atan2(sqrt(a), sqrt(1 - a))
}
