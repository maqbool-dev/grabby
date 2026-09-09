package dev.azm.grabby.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The design's own SVG paths, kept verbatim so the icons match the mockup
 * exactly rather than being approximated with Material equivalents.
 * Colour comes from the `tint` at draw time.
 */
private fun stroked(vararg d: String, width: Float = 1.9f): ImageVector =
    ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        d.forEach {
            addPath(
                pathData = addPathNodes(it),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun filled(vararg d: String): ImageVector =
    ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        d.forEach { addPath(pathData = addPathNodes(it), fill = SolidColor(Color.Black)) }
    }.build()

object GIcon {
    val Logo = stroked("M12 4v11", "m7 11 5 5 5-5", "M5 20h14", width = 2.2f)
    val Download = stroked("M12 3v12", "m7 11 5 5 5-5", "M4 21h16")
    val Search = stroked("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14", "m20 20-3.2-3.2")
    val Link = stroked(
        "M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71",
        "M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71",
        width = 1.8f,
    )
    val Check = stroked("M20 6 9 17l-5-5", width = 2.2f)
    val ChevronRight = stroked("m9 18 6-6-6-6", width = 2f)
    val ChevronLeft = stroked("m15 18-6-6 6-6", width = 2f)
    val ChevronDown = stroked("m6 9 6 6 6-6", width = 2f)
    val Close = stroked("M18 6 6 18", "m6 6 12 12", width = 2f)
    val Clock = stroked("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "M12 7v5l3 2", width = 1.8f)
    val Pause = stroked("M9 5v14", "M15 5v14", width = 2f)
    val Home = stroked("m3 10 9-7 9 7v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Library = stroked(
        "M4.5 3h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4A1.5 1.5 0 0 1 3 8.5v-4A1.5 1.5 0 0 1 4.5 3z",
        "M15.5 3h4A1.5 1.5 0 0 1 21 4.5v4A1.5 1.5 0 0 1 19.5 10h-4A1.5 1.5 0 0 1 14 8.5v-4A1.5 1.5 0 0 1 15.5 3z",
        "M4.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4A1.5 1.5 0 0 1 8.5 21h-4A1.5 1.5 0 0 1 3 19.5v-4A1.5 1.5 0 0 1 4.5 14z",
        "M15.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 1 1.5-1.5z",
    )
    val Settings = stroked(
        "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6",
        "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06A1.65 1.65 0 0 0 4.6 15a1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06A1.65 1.65 0 0 0 9 4.6a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06A1.65 1.65 0 0 0 19.4 9c.2.61.77 1 1.42 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1Z",
    )
    val CheckCircle = stroked("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "m8.5 12 2.5 2.5 4.5-5", width = 2f)
    val Retry = stroked("M21 12a9 9 0 1 1-3-6.7", "M21 4v5h-5", width = 2f)
    val Trash = stroked("M4 7h16", "M10 11v6", "M14 11v6", "M6 7l1 13h10l1-13", "M9 7V4h6v3", width = 1.8f)
    val MoreVertical = stroked("M12 4.6a.4.4 0 1 0 0 .8a.4.4 0 1 0 0-.8", "M12 11.6a.4.4 0 1 0 0 .8a.4.4 0 1 0 0-.8", "M12 18.6a.4.4 0 1 0 0 .8a.4.4 0 1 0 0-.8", width = 2f)
    val MusicNote = stroked("M9 18V5l12-2v13", "M6 15a3 3 0 1 0 0 6a3 3 0 1 0 0-6", "M18 13a3 3 0 1 0 0 6a3 3 0 1 0 0-6", width = 1.5f)
    val SkipBack = stroked("M11 5 4 12l7 7z", "M20 5v14", width = 1.8f)
    val SkipForward = stroked("m13 5 7 7-7 7z", "M4 5v14", width = 1.8f)

    val PlayTriangle = filled("m10 8 6 4-6 4z")
    val PlayLarge = filled("m8 5 11 7-11 7z")
}
