package dev.azm.grabby.ui.components

import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import dev.azm.grabby.R
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.LocalAccent
import dev.azm.grabby.ui.theme.Platform
import dev.azm.grabby.ui.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The design's film grain: its own 220px tile, drawn at 35% over everything. */
@Composable
fun GrainOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val brush = remember(density) {
        val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.grain)
        // The CSS tiles it at 220 px; scale the shader so a tile is 220dp here too.
        val shader = BitmapShader(bitmap, android.graphics.Shader.TileMode.REPEAT,
            android.graphics.Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(density, density) })
        }
        ShaderBrush(shader)
    }
    Box(modifier.fillMaxSize().drawBehind { drawRect(brush, alpha = 0.35f) })
}

/** The "live" dot: opacity 1→0.35 and scale 1→0.8 over 1.6s, as in the CSS. */
@Composable
fun PulseDot(color: Color, size: Dp = 7.dp, animate: Boolean = true) {
    val t = rememberInfiniteTransition(label = "pulse")
    val phase by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "phase",
    )
    val p = if (animate) phase else 0f
    Box(
        Modifier.size(size).scale(1f - 0.2f * p)
            .graphicsLayer { alpha = 1f - 0.65f * p }
            .clip(CircleShape).background(color)
    )
}

/**
 * The redesign's progress bar: 2px ticks every 5px, filled ticks in the accent
 * over a track of grey ticks.
 */
@Composable
fun SegmentedBar(fraction: Float, height: Dp, fill: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val tick = 2.dp.toPx()
        val step = 5.dp.toPx()
        val cut = size.width * fraction.coerceIn(0f, 1f)
        var x = 0f
        while (x < size.width) {
            drawRect(if (x < cut) fill else D.Track, Offset(x, 0f), GSize(tick, size.height))
            x += step
        }
    }
}

/** Two-letter source tile ("IG", "YT"…). */
@Composable
fun PlatformBadge(platform: Platform?, size: Dp = 20.dp) {
    if (platform == null) return
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(platform.color),
        contentAlignment = Alignment.Center,
    ) {
        Text(platform.code, style = T.monoTag.copy(color = D.Ink, fontSize = (size.value * 0.45f).sp))
    }
}

/** Uppercase mono label used above every group. */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = D.Text3) {
    Text(text.uppercase(), style = T.eyebrow.copy(color = color), modifier = modifier)
}

/** Square 44dp icon button — the redesign's minimum touch target. */
@Composable
fun IconBox(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    radius: Dp = 14.dp,
    background: Color = D.Card,
    border: Color? = D.LineStrong,
    tint: Color = D.Text,
) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(radius)).background(background)
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(radius)) else Modifier)
            .clickable(role = Role.Button, onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** The Claw in its accent square, as the Home header and lockup draw it. */
@Composable
fun ClawMark(size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * (34f / 120f))).background(LocalAccent.current),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Ic.Claw, null, tint = D.Ink, modifier = Modifier.fillMaxSize())
    }
}

/** Thumbnail from the source site, on the design's #222 placeholder. */
@Composable
fun RemoteThumb(url: String?, modifier: Modifier = Modifier) {
    Box(modifier.background(D.Placeholder)) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private val localThumbs = LruCache<String, ImageBitmap>(48)

/**
 * A frame from the downloaded file itself, for items with no cover image on
 * record (downloads from before the redesign).
 */
@Composable
fun LocalThumb(uri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState(localThumbs.get(uri), uri) {
        if (value != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !uri.startsWith("content://")) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.loadThumbnail(Uri.parse(uri), Size(360, 360), null)
                    .asImageBitmap().also { localThumbs.put(uri, it) }
            }.getOrNull()
        }
    }
    Box(modifier.background(D.Placeholder)) {
        bitmap?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Decorative waveform for audio tiles; the design draws fixed bar heights too. */
@Composable
fun Waveform(heights: List<Int>, playedUntil: Int, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        heights.forEachIndexed { i, h ->
            Box(
                Modifier.weight(1f).height(h.dp).clip(RoundedCornerShape(2.dp))
                    .background(color.copy(alpha = if (i < playedUntil) 1f else 0.35f))
            )
        }
    }
}

val WAVE_SMALL = listOf(10, 18, 26, 14, 32, 22, 38, 16, 28, 34, 12, 24, 36, 20, 30, 14, 26, 38, 18, 28, 12, 22, 32, 16)
val WAVE_LARGE = listOf(14, 26, 18, 34, 22, 40, 28, 46, 20, 36, 30, 50, 24, 42, 32, 18, 38, 26, 44, 16, 30, 22, 36, 14, 28, 20, 32, 12)

/** Throughput over the last 16 seconds: dashed baseline, tinted area, end dot. */
@Composable
fun Sparkline(samples: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(148.dp, 66.dp)) {
        val w = size.width
        val base = size.height * (62.5f / 66f)
        drawLine(
            D.Track, Offset(0f, base), Offset(w, base), strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
        )
        val points = samples.takeLast(16)
        if (points.size < 2) return@Canvas
        val peak = (points.maxOrNull() ?: 0f).coerceAtLeast(0.5f)
        val step = w / 15f
        val start = 16 - points.size
        val xy = points.mapIndexed { i, v ->
            Offset((start + i) * step, base - (v / peak) * size.height * (54f / 66f))
        }
        val line = Path().apply { xy.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val area = Path().apply {
            addPath(line); lineTo(xy.last().x, base); lineTo(xy.first().x, base); close()
        }
        drawPath(area, color.copy(alpha = 0.12f))
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color.copy(alpha = 0.2f), 6.dp.toPx(), xy.last())
        drawCircle(color, 3.dp.toPx(), xy.last())
    }
}

/** 52×32 switch: accent track with an ink knob when on. */
@Composable
fun GSwitch(checked: Boolean) {
    val accent = LocalAccent.current
    Box(
        Modifier.size(52.dp, 32.dp).clip(CircleShape)
            .background(if (checked) accent else D.LineDashed).padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.size(26.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                .background(if (checked) D.Ink else D.Text2)
        )
    }
}

/** Dashed rounded outline for the manual link field. */
fun Modifier.dashedBorder(color: Color, radius: Dp) = drawBehind {
    val r = radius.toPx()
    val inset = 0.5.dp.toPx()
    drawRoundRect(
        color, Offset(inset, inset), GSize(size.width - 2 * inset, size.height - 2 * inset),
        CornerRadius(r, r),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

@Composable
fun Spinner(size: Dp = 18.dp, color: Color = LocalAccent.current) {
    CircularProgressIndicator(Modifier.size(size), color = color, strokeWidth = 2.dp, trackColor = D.Track)
}

/** Dark picker dialog used by every Settings row and the Save-to "Change". */
@Composable
fun ChoiceDialog(
    title: String,
    options: List<String>,
    current: String,
    mono: Boolean = false,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = LocalAccent.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(D.Card)
                .border(1.dp, D.Line, RoundedCornerShape(24.dp)).padding(vertical = 18.dp),
        ) {
            Text(title, style = T.section, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            Spacer(Modifier.height(8.dp))
            options.forEach { option ->
                val on = option == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .clickable(role = Role.RadioButton) { onPick(option) }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        option,
                        style = if (mono) T.monoValue.copy(color = D.Text, fontSize = 13.sp) else T.itemMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (on) accent else D.Ring, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(accent)) }
                }
            }
            Text(
                "Cancel",
                style = T.label.copy(color = accent),
                modifier = Modifier.align(Alignment.End).padding(end = 12.dp, top = 6.dp)
                    .clip(RoundedCornerShape(12.dp)).clickable { onDismiss() }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }
}

/** Confirmation that a download landed, with a jump to the Library. */
@Composable
fun SavedToast(text: String, onView: () -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(18.dp)).background(D.Raised)
            .border(1.dp, D.LineRaised, RoundedCornerShape(18.dp))
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Ic.Check, null, tint = accent, modifier = Modifier.size(16.dp))
        Text(text, style = T.label.copy(fontSize = 13.5.sp), modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "View", style = T.monoLink.copy(color = accent),
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onView() }
                .padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Ic.Home),
    DOWNLOADS("Downloads", Ic.Downloads),
    LIBRARY("Library", Ic.Library),
    SETTINGS("Settings", Ic.Settings),
}

/**
 * The floating pill bar: the current tab is an accent pill with its label, the
 * rest are bare icons, and Downloads carries the active count.
 */
@Composable
fun FloatingNav(current: Tab, badge: Int, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).height(66.dp)
            .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(24.dp)).background(D.NavGlass)
            .border(1.dp, D.LineNav, RoundedCornerShape(24.dp))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Tab.entries.forEach { tab ->
            if (tab == current) {
                Row(
                    Modifier.height(48.dp).clip(RoundedCornerShape(17.dp)).background(accent)
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .padding(horizontal = if (tab == Tab.DOWNLOADS) 16.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(tab.icon, null, tint = D.Ink, modifier = Modifier.size(20.dp))
                    Text(tab.label, style = T.label.copy(color = D.Ink))
                }
            } else {
                Box(
                    Modifier.size(60.dp, 48.dp).clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Tab, onClickLabel = tab.label) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(tab.icon, tab.label, tint = D.Text3, modifier = Modifier.size(22.dp))
                    if (tab == Tab.DOWNLOADS && badge > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 7.dp)
                                .defaultMinSize(16.dp, 16.dp).clip(RoundedCornerShape(8.dp))
                                .background(accent).padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$badge", style = T.monoBadge.copy(color = D.Ink, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

/** Duration chip in a thumbnail corner. */
@Composable
fun DurationBadge(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(
        text, style = T.monoBadge,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xB808080A))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
