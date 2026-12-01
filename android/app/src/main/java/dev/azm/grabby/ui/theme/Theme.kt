package dev.azm.grabby.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.azm.grabby.R

/**
 * "Darkroom" — the redesign's palette, transcribed from the canvas artboards.
 * Names follow role rather than value so a hex in the design maps to one place.
 */
object D {
    val Ground = Color(0xFF0C0C0E)
    val Card = Color(0xFF151517)
    val Field = Color(0xFF111113)
    val Sheet = Color(0xFF141416)
    val Option = Color(0xFF18181B)
    val Raised = Color(0xFF1F1F23)
    val Chip = Color(0xFF26262A)
    val Placeholder = Color(0xFF222222)

    val Line = Color(0xFF232327)
    val LineStrong = Color(0xFF26262A)
    val LineRaised = Color(0xFF2E2E33)
    val LineNav = Color(0xFF2A2A2F)
    val LineDashed = Color(0xFF34343A)
    val Track = Color(0xFF2C2C31)
    val Handle = Color(0xFF3A3A40)
    val Ring = Color(0xFF4A4A50)

    val Text = Color(0xFFF3F3EF)
    val Text2 = Color(0xFFC8C8CD)
    val Text3 = Color(0xFFA4A4AA)
    val Muted = Color(0xFF8E8E94)
    val Faint = Color(0xFF6A6A70)
    val Ink = Color(0xFF0C0C0E)          // text on the accent
    val NavGlass = Color(0xF0161619)     // rgba(22,22,25,0.94)

    val ErrorTile = Color(0x1FFF6B5A)
    val ErrorIcon = Color(0xFFFF7B6B)
    val ErrorText = Color(0xFFFF8A7D)
}

/** The four accents the Settings swatches offer. */
enum class Accent(val label: String, val color: Color) {
    LIME("Lime", Color(0xFFD4FF3F)),
    EMBER("Ember", Color(0xFFFF8A3D)),
    ICE("Ice", Color(0xFF5BE7FF)),
    LILAC("Lilac", Color(0xFFB9A6FF));

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: LIME
    }
}

/** Source badges: the two-letter tiles the design puts on every thumbnail. */
enum class Platform(val code: String, val label: String, val color: Color) {
    YOUTUBE("YT", "YouTube", Color(0xFFFF6A5E)),
    INSTAGRAM("IG", "Instagram", Color(0xFFFF8A5B)),
    TIKTOK("TT", "TikTok", Color(0xFF5EE6EB)),
    X("X", "X", Color(0xFFEDEDED));

    companion object {
        /** Maps yt-dlp's extractor key ("Youtube", "YoutubeTab", "Twitter"…). */
        fun from(extractor: String?): Platform? {
            val e = extractor?.lowercase() ?: return null
            return when {
                e.startsWith("youtube") -> YOUTUBE
                e.startsWith("instagram") -> INSTAGRAM
                e.startsWith("tiktok") -> TIKTOK
                e.startsWith("twitter") || e == "x" -> X
                else -> null
            }
        }

        fun of(code: String?) = entries.firstOrNull { it.code == code }
    }
}

val LocalAccent = staticCompositionLocalOf { Accent.LIME.color }

// Variable fonts: one file per family, weight picked through the wght axis.
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: Int) = FontFamily(
    weights.map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
)

val Grotesk = variable(R.font.space_grotesk, 500, 600, 700)
val Mono = variable(R.font.jetbrains_mono, 400, 500, 600, 700)
val InterFamily = variable(R.font.inter, 400, 500, 600, 700)

private val tight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun ts(
    family: FontFamily,
    size: Float,
    weight: Int,
    color: Color = D.Text,
    tracking: TextUnit = TextUnit.Unspecified,
    line: Float = size * 1.25f,
) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    fontWeight = FontWeight(weight),
    color = color,
    letterSpacing = tracking,
    lineHeight = line.sp,
    lineHeightStyle = tight,
)

/** Every text role the five screens use, named after where it appears. */
object T {
    val wordmark = ts(Grotesk, 25f, 700, tracking = (-0.04).em)
    val pageTitle = ts(Grotesk, 31f, 700, tracking = (-0.04).em, line = 34f)
    val section = ts(Grotesk, 18f, 600, tracking = (-0.02).em)
    val cardTitle = ts(Grotesk, 21f, 600, tracking = (-0.02).em, line = 24f)
    val grabTitle = ts(Grotesk, 25f, 600, tracking = (-0.03).em, line = 27.5f)
    val bigNumber = ts(Grotesk, 48f, 700, tracking = (-0.04).em, line = 48f)
    val percent = ts(Grotesk, 21f, 700, tracking = (-0.02).em)
    val percentSmall = ts(Grotesk, 15f, 700)
    val option = ts(Grotesk, 18f, 600, tracking = (-0.01).em)
    val cta = ts(Grotesk, 17f, 700, color = D.Ink, tracking = (-0.01).em)
    val stepper = ts(Grotesk, 18f, 700)

    val eyebrow = ts(Mono, 11f, 500, D.Text3, tracking = 0.1.em)
    val mono = ts(Mono, 11f, 400, D.Muted)
    val monoValue = ts(Mono, 12.5f, 400, D.Text2)
    val monoBadge = ts(Mono, 10f, 500, D.Text)
    val monoTag = ts(Mono, 10f, 600, D.Text2)
    val monoLink = ts(Mono, 12f, 500)

    val body = ts(InterFamily, 15f, 400)
    val item = ts(InterFamily, 14.5f, 600)
    val itemMedium = ts(InterFamily, 14.5f, 500)
    val label = ts(InterFamily, 14f, 600)
    val sub = ts(InterFamily, 12.5f, 400, D.Muted, line = 17f)
    val chip = ts(InterFamily, 13.5f, 600)
    val tile = ts(InterFamily, 12.5f, 600, Color.White, line = 15.5f)
}

@Composable
fun GrabbyTheme(accent: Color, content: @Composable () -> Unit) {
    // The redesign is dark-only; there is no light variant to fall back to.
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            onPrimary = D.Ink,
            background = D.Ground,
            onBackground = D.Text,
            surface = D.Card,
            onSurface = D.Text,
            error = D.ErrorIcon,
        ),
    ) {
        CompositionLocalProvider(LocalAccent provides accent, content = content)
    }
}
