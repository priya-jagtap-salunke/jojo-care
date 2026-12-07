package in.jojocare.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import in.jojocare.app.AppGraph

val LocalApp = staticCompositionLocalOf<AppGraph> { error("JOJO CARE is not ready") }

private val Colors = lightColorScheme(
    primary = Color(0xFF7A3044),
    onPrimary = Color(0xFFFFF8F6),
    primaryContainer = Color(0xFFF3D5D0),
    onPrimaryContainer = Color(0xFF3F1020),
    secondary = Color(0xFF3E6B5A),
    onSecondary = Color(0xFFF4FBF7),
    secondaryContainer = Color(0xFFD5E8DF),
    onSecondaryContainer = Color(0xFF143328),
    background = Color(0xFFF8F3EE),
    onBackground = Color(0xFF2C2422),
    surface = Color(0xFFFFFCF9),
    onSurface = Color(0xFF2C2422),
    surfaceVariant = Color(0xFFF0E6DE),
    onSurfaceVariant = Color(0xFF5C534E),
    outline = Color(0xFFD9CBC3),
    error = Color(0xFF9E2B2B),
)

private val Type = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 34.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 26.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun JojoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = Type,
        shapes = Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
        content = content,
    )
}

fun statusColor(status: String): Color = when (status) {
    "ACTIVE", "APPROVED", "COMPLETE", "PAID", "VERIFIED", "CONFIRMED" -> Color(0xFF2E7D57)
    "PENDING", "REQUESTED", "PROFILES_SHARED", "INTERVIEW", "PARTIAL", "INCOMPLETE", "REPLACEMENT_REQUESTED", "DRAFT" -> Color(0xFF9A6A2F)
    "CANCELLED", "REJECTED", "INACTIVE", "ARCHIVED", "REFUND_DUE" -> Color(0xFF9E3B3B)
    else -> Color(0xFF5C534E)
}
