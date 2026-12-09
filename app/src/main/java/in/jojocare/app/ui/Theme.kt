@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package `in`.jojocare.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.jojocare.app.AppGraph
import `in`.jojocare.app.R

val LocalApp = staticCompositionLocalOf<AppGraph> { error("JOJO CARE is not ready") }

private val Colors = lightColorScheme(
    primary = Color(0xFFA4044E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF8D3E0),
    onPrimaryContainer = Color(0xFF4A0624),
    secondary = Color(0xFF9C4E45),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6E4DC),
    onSecondaryContainer = Color(0xFF3D2118),
    background = Color(0xFFFFF7F2),
    onBackground = Color(0xFF24181C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF24181C),
    surfaceVariant = Color(0xFFF6EEE8),
    onSurfaceVariant = Color(0xFF6A5A58),
    outline = Color(0xFFE6D6D0),
    error = Color(0xFF9E2B2B),
)

private fun satoshi(weight: Int): Font = Font(
    R.font.satoshi,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private val Satoshi = FontFamily(
    satoshi(400),
    satoshi(500),
    satoshi(600),
    satoshi(700),
    satoshi(800),
)

private fun style(weight: FontWeight, size: Int, line: Int, tracking: Float = 0f) = TextStyle(
    fontFamily = Satoshi,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

private val Type = Typography(
    displayLarge = style(FontWeight.ExtraBold, 48, 52, -0.8f),
    displayMedium = style(FontWeight.ExtraBold, 40, 44, -0.6f),
    displaySmall = style(FontWeight.ExtraBold, 34, 40, -0.4f),
    headlineLarge = style(FontWeight.ExtraBold, 32, 38, -0.4f),
    headlineMedium = style(FontWeight.ExtraBold, 26, 32, -0.3f),
    headlineSmall = style(FontWeight.Bold, 22, 28, -0.2f),
    titleLarge = style(FontWeight.Bold, 20, 26),
    titleMedium = style(FontWeight.Bold, 16, 22),
    titleSmall = style(FontWeight.SemiBold, 14, 20),
    bodyLarge = style(FontWeight.Normal, 16, 24),
    bodyMedium = style(FontWeight.Normal, 14, 20),
    bodySmall = style(FontWeight.Normal, 12, 16),
    labelLarge = style(FontWeight.Medium, 14, 18),
    labelMedium = style(FontWeight.Medium, 12, 16),
    labelSmall = style(FontWeight.Medium, 11, 14),
)

@Composable
fun JojoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = Type,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp),
        ),
        content = content,
    )
}

fun friendlyStatus(status: String): String = when (status) {
    "REQUESTED" -> "Request sent"
    "PROFILES_SHARED" -> "Profiles ready"
    "INTERVIEW" -> "Ready to talk"
    "CONFIRMED" -> "Confirmed"
    "ACTIVE" -> "Care started"
    "REPLACEMENT_REQUESTED" -> "Replacement asked"
    "COMPLETED" -> "Completed"
    "CANCELLED" -> "Cancelled"
    "UNPAID" -> "Unpaid"
    "PARTIAL" -> "Part paid"
    "PAID" -> "Paid"
    "REFUND_DUE" -> "Refund due"
    "VERIFIED" -> "Verified"
    "PENDING" -> "Pending"
    "COMPLETE" -> "Complete"
    "INCOMPLETE" -> "Incomplete"
    "APPROVED" -> "Approved"
    "REJECTED" -> "Rejected"
    "OPEN" -> "Open"
    "CLOSED" -> "Closed"
    "NONE" -> "No invoice yet"
    "SHORTLISTED" -> "Shortlisted"
    "DRAFT" -> "Draft"
    else -> status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

fun friendlyLeave(type: String): String = when (type) {
    "PAID" -> "Paid leave"
    "UNPAID" -> "Unpaid leave"
    "SICK" -> "Sick leave"
    else -> friendlyStatus(type)
}

fun friendlyPay(kind: String): String = when (kind) {
    "ADVANCE" -> "Advance"
    "BONUS" -> "Bonus"
    "DEDUCTION" -> "Deduction"
    "MONTHLY" -> "Monthly pay"
    "HOURLY" -> "Hourly pay"
    "DAILY" -> "Daily pay"
    else -> friendlyStatus(kind)
}

fun friendlyMethod(method: String): String = when (method) {
    "CASH" -> "Cash"
    "UPI" -> "UPI"
    "BANK" -> "Bank transfer"
    "CARD" -> "Card"
    else -> friendlyStatus(method)
}

val PriceGreen = Color(0xFF2E7D57)

fun statusColor(status: String): Color = when (status) {
    "ACTIVE", "APPROVED", "COMPLETE", "PAID", "VERIFIED", "CONFIRMED" -> PriceGreen
    "PENDING", "REQUESTED", "PROFILES_SHARED", "INTERVIEW", "PARTIAL", "INCOMPLETE", "REPLACEMENT_REQUESTED", "DRAFT" -> Color(0xFF9A6A2F)
    "CANCELLED", "REJECTED", "INACTIVE", "ARCHIVED", "REFUND_DUE" -> Color(0xFF9E3B3B)
    else -> Color(0xFF5C534E)
}
