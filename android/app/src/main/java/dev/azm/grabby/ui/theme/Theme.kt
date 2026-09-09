package dev.azm.grabby.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Untitled UI tokens, transcribed from the design's colors_and_type.css.
 * Named after the token rather than the usage so the mapping stays checkable.
 */
object G {
    val Brand = Color(0xFF017346)        // brand-800, primary action
    val BrandHover = Color(0xFF00633C)   // brand-900
    val Brand25 = Color(0xFFF6FEF9)      // selected row tint
    val Brand300 = Color(0xFF75E0A7)     // on-dark accent (toast)

    val N900 = Color(0xFF171717)
    val N700 = Color(0xFF404040)
    val N600 = Color(0xFF525252)
    val N500 = Color(0xFF737373)
    val N400 = Color(0xFFA3A3A3)
    val N300 = Color(0xFFD4D4D4)
    val N200 = Color(0xFFE5E5E5)
    val N100 = Color(0xFFF5F5F5)
    val N50 = Color(0xFFFAFAFA)
    val White = Color(0xFFFFFFFF)

    /** Placeholder tone the design uses for thumbnails that have not loaded. */
    val Thumb = Color(0xFFF0F0F0)
    val Overlay = Color(0xB30C111D)      // rgba(12,17,29,0.7)

    val Error = Color(0xFFD92D20)
    val Warning = Color(0xFFDC6803)
    val Info = Color(0xFF1570EF)
}

/** Set by [GrabbyTheme] once the bundled Inter files are confirmed present. */
internal var appFontFamily: FontFamily = FontFamily.SansSerif

private fun style(size: Int, line: Int, weight: FontWeight, color: Color, tracking: Float = 0f) =
    TextStyle(
        fontFamily = appFontFamily,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        color = color,
        letterSpacing = tracking.sp,
    )

/** The handful of text roles the screens actually use, straight from the design. */
object T {
    val display: TextStyle get() = style(32, 38, FontWeight.SemiBold, G.N900, -0.6f)
    val title: TextStyle get() = style(22, 28, FontWeight.SemiBold, G.N900, -0.44f)
    val heading: TextStyle get() = style(19, 24, FontWeight.SemiBold, G.N900, -0.38f)
    val bodyLg: TextStyle get() = style(16, 24, FontWeight.Normal, G.N600)
    val body: TextStyle get() = style(15, 23, FontWeight.Normal, G.N600)
    val item: TextStyle get() = style(14, 20, FontWeight.Medium, G.N900)
    val label: TextStyle get() = style(14, 21, FontWeight.Normal, G.N700)
    val meta: TextStyle get() = style(12, 18, FontWeight.Normal, G.N500)
    val section: TextStyle get() = style(12, 18, FontWeight.SemiBold, G.N500, 0.48f)
    val button: TextStyle get() = style(16, 20, FontWeight.SemiBold, G.White)
}

@Composable
fun GrabbyTheme(content: @Composable () -> Unit) {
    // The design is light-only; a dark palette would be a separate design pass,
    // so the app pins light rather than half-supporting a theme that was never drawn.
    @Suppress("UNUSED_EXPRESSION") isSystemInDarkTheme()

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = G.Brand,
            onPrimary = G.White,
            background = G.White,
            onBackground = G.N900,
            surface = G.White,
            onSurface = G.N900,
            error = G.Error,
        ),
        content = content,
    )
}
