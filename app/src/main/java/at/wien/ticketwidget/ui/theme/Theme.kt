package at.wien.ticketwidget.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import at.wien.ticketwidget.data.TicketType

val WienerLinienRed = Color(0xFFE30613)
val WienerLinienRedDark = Color(0xFF8A000A)
val KlimaTicketGreen = Color(0xFF008744)
val KlimaTicketGreenDark = Color(0xFF004422)
val KlimaTicketLime = Color(0xFFA8E620)
val VorTeal = Color(0xFF007685)
val VorTealDark = Color(0xFF003640)

fun cardGradientColors(type: TicketType): List<Color> = when (type) {
    TicketType.WIENER_LINIEN_JAHRESKARTE -> listOf(
        Color(0xFFE30613),
        Color(0xFFC40410),
        Color(0xFF8A000A),
    )

    TicketType.KLIMATICKET_OE -> listOf(
        Color(0xFF008744),
        Color(0xFF006A35),
        Color(0xFF004422),
    )

    TicketType.KLIMATICKET_METROPOL -> listOf(
        Color(0xFF007685),
        Color(0xFF005662),
        Color(0xFF003640),
    )
}

private val FallbackLightColors = lightColorScheme(
    primary = WienerLinienRed,
    secondary = KlimaTicketGreen,
    tertiary = VorTeal,
)

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFFFFB3AE),
    secondary = Color(0xFF6FE09F),
    tertiary = Color(0xFF7CE8F5),
)

@Composable
fun WienTicketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) FallbackDarkColors else FallbackLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
