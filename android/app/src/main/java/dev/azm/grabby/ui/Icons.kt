package dev.azm.grabby.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The redesign's own icon paths, kept verbatim from the canvas so nothing is
 * approximated with a stock set. Colour comes from `tint` at draw time.
 */
private sealed interface Part
private data class S(val d: String) : Part          // stroked
private data class F(val d: String) : Part          // filled

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r},$y h${w - 2 * r} a$r,$r 0 0 1 $r,$r v${h - 2 * r} a$r,$r 0 0 1 ${-r},$r " +
        "h${-(w - 2 * r)} a$r,$r 0 0 1 ${-r},${-r} v${-(h - 2 * r)} a$r,$r 0 0 1 $r,${-r} z"

private fun icon(width: Float, vararg parts: Part): ImageVector =
    ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        parts.forEach { part ->
            when (part) {
                is S -> addPath(
                    pathData = addPathNodes(part.d),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
                is F -> addPath(pathData = addPathNodes(part.d), fill = SolidColor(Color.Black))
            }
        }
    }.build()

object Ic {
    val Search = icon(2f, S(circle(11f, 11f, 7f)), S("M20 20l-3.5-3.5"))
    val Close = icon(2.2f, S("M6 6l12 12M18 6L6 18"))
    val Grab = icon(2.4f, S("M12 4v11"), S("M7 10.5l5 5 5-5"), S("M5 20h14"))
    val Music = icon(2f, S("M9 18V5l11-2v13"), S(circle(6.5f, 18f, 2.5f)), S(circle(17.5f, 16f, 2.5f)))
    val Link = icon(
        2f,
        S("M10 14a4.5 4.5 0 0 0 6.36 0l3.18-3.18a4.5 4.5 0 0 0-6.36-6.36L12 5.64"),
        S("M14 10a4.5 4.5 0 0 0-6.36 0l-3.18 3.18a4.5 4.5 0 0 0 6.36 6.36L12 18.36"),
    )
    val Paste = icon(
        2f,
        S("M9 3.5h6v3H9z"),
        S("M8 5H6.5A1.5 1.5 0 0 0 5 6.5v13A1.5 1.5 0 0 0 6.5 21h11a1.5 1.5 0 0 0 1.5-1.5v-13A1.5 1.5 0 0 0 17.5 5H16"),
    )
    val Pause = icon(2.4f, S("M9 5.5v13M15 5.5v13"))
    val Play = icon(0f, F("M8 5.5v13l11-6.5z"))
    val Home = icon(2f, S("M3.5 10.5L12 3.5l8.5 7V19a2 2 0 0 1-2 2H15v-6H9v6H5.5a2 2 0 0 1-2-2z"))
    val Downloads = icon(2f, S("M12 3v12"), S("M7 10l5 5 5-5"), S("M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"))
    val Library = icon(
        2f,
        S(rect(3.5f, 3.5f, 7f, 7f, 2f)), S(rect(13.5f, 3.5f, 7f, 7f, 2f)),
        S(rect(3.5f, 13.5f, 7f, 7f, 2f)), S(rect(13.5f, 13.5f, 7f, 7f, 2f)),
    )
    val Settings = icon(
        2f,
        S("M4 7h9"), S("M17.5 7H20"), S(circle(15.2f, 7f, 2.2f)),
        S("M4 17h2.5"), S("M11 17h9"), S(circle(8.8f, 17f, 2.2f)),
    )
    val External = icon(
        2f,
        S("M14 4h6v6"), S("M20 4l-9 9"),
        S("M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4"),
    )
    val Folder = icon(2f, S("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"))
    val Video = icon(2f, S(rect(3f, 5f, 18f, 14f, 3f)), F("M10 9.5v5l4.5-2.5z"))
    val Minus = icon(2.4f, S("M6 12h12"))
    val Plus = icon(2.4f, S("M6 12h12M12 6v12"))
    val Alert = icon(2f, S(circle(12f, 12f, 9f)), S("M12 7.5v5.5"), S("M12 16.5v.01"))
    val Retry = icon(2.2f, S("M20 12a8 8 0 1 1-2.34-5.66"), S("M20 4v5h-5"))
    val Chevron = icon(2.2f, S("M9 6l6 6-6 6"))
    val Check = icon(2.4f, S("M20 6 9 17l-5-5"))

    /** The Claw, from Logo.dc.html: a 120-unit box with the mark dropped 13.5. */
    val Claw: ImageVector = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 120f, viewportHeight = 120f,
    ).apply {
        addGroup(translationY = 13.5f)
        listOf("M60 16V38", "M45 38H75", "M47 38L30 53L37 77", "M73 38L90 53L83 77").forEach {
            addPath(
                pathData = addPathNodes(it),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        addPath(
            pathData = addPathNodes("M48 55H72L60 72Z"),
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 6f,
            strokeLineJoin = StrokeJoin.Round,
        )
        clearGroup()
    }.build()
}
