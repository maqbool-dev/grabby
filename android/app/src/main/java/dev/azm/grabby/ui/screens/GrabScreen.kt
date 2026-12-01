package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.data.MediaLibrary
import dev.azm.grabby.data.Prefs
import dev.azm.grabby.model.AudioFormat
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.model.VideoTier
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.LocalAccent
import dev.azm.grabby.ui.theme.Platform
import dev.azm.grabby.ui.theme.T

/** One row of the format sheet. */
private data class Option(
    val id: String,
    val label: String,
    val tag: String,
    val sub: String,
    val bytes: Long,
)

@Composable
fun GrabScreen(
    info: MediaInfo,
    initialMode: Mode,
    prefs: Prefs,
    onClose: () -> Unit,
    onOpenOriginal: () -> Unit,
    onDownload: (mode: Mode, quality: String, label: String, audio: AudioFormat, mp3Kbps: Int) -> Unit,
) {
    val accent = LocalAccent.current
    val platform = Platform.from(info.source)
    var mode by remember { mutableStateOf(if (info.hasVideo) initialMode else Mode.AUDIO) }
    var changingFolder by remember { mutableStateOf(false) }

    val mp3Kbps = Regex("""MP3 · (\d+)""").find(prefs.audioChoice)?.groupValues?.get(1)?.toIntOrNull() ?: 320
    val videoOptions = remember(info, prefs.preferMp4) { videoOptions(info, prefs.preferMp4) }
    val audioOptions = remember(info, mp3Kbps) { audioOptions(info, mp3Kbps) }

    val bestShort = remember(info, prefs.preferMp4) { reachable(info, prefs.preferMp4).firstOrNull()?.shortSide }
    var pickedVideo by remember { mutableStateOf(defaultVideo(videoOptions, prefs.videoQuality, bestShort)) }
    var pickedAudio by remember { mutableStateOf(defaultAudio(audioOptions, prefs.audioChoice)) }

    val options = if (mode == Mode.VIDEO) videoOptions else audioOptions
    val picked = if (mode == Mode.VIDEO) pickedVideo else pickedAudio
    val chosen = options.firstOrNull { it.id == picked } ?: options.firstOrNull()
    val folder = if (mode == Mode.VIDEO) prefs.videoFolder else prefs.audioFolder

    BoxWithConstraints(Modifier.fillMaxSize().background(D.Ground)) {
        val screenHeight = maxHeight
        // Ambient colour pulled from the clip's own frame.
        AsyncImage(
            model = info.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.4f) }),
            modifier = Modifier.offset((-80).dp, (-80).dp).size(550.dp, 520.dp)
                .blur(56.dp).graphicsLayer { alpha = 0.30f },
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x400C0C0E), 0.38f to Color(0xD90C0C0E), 0.52f to D.Ground,
                )
            )
        )

        Column(Modifier.statusBarsPadding()) {
            // Top bar
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassButton(Ic.Close, "Close", onClose)
                Eyebrow("New grab", color = D.Text2)
                GlassButton(Ic.External, "Open original post", onOpenOriginal)
            }

            // Media preview
            Row(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(112.dp, 150.dp).shadow(20.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp)),
                ) {
                    RemoteThumb(info.thumbnail, Modifier.fillMaxSize())
                    Box(
                        Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape)
                            .background(Color(0x8C08080A)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Ic.Play, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        PlatformBadge(platform)
                        Text(
                            "${platform?.label ?: info.source ?: "Link"} · ${kindOf(info.url, info.hasVideo)}",
                            style = T.sub.copy(color = D.Text2, fontSize = 12.5.sp),
                        )
                    }
                    Text(info.title, style = T.grabTitle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Fmt.duration(info.durationSec).takeIf { it.isNotBlank() }?.let { MetaChip(it) }
                        info.best?.takeIf { it.width > 0 }?.let { MetaChip("${it.width}×${it.height}") }
                    }
                }
            }
        }

        // Format sheet
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = screenHeight * 0.72f)
                .shadow(40.dp, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), ambientColor = Color.Black)
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(D.Sheet)
                .border(1.dp, D.LineNav, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 18.dp)
                    .size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(D.Handle)
            )

            // Video / Audio only
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(17.dp)).background(D.Ground)
                    .border(1.dp, Color(0xFF222226), RoundedCornerShape(17.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ModeTab(Ic.Video, "Video", mode == Mode.VIDEO, info.hasVideo, Modifier.weight(1f)) { mode = Mode.VIDEO }
                ModeTab(Ic.Music, "Audio only", mode == Mode.AUDIO, true, Modifier.weight(1f)) { mode = Mode.AUDIO }
            }

            Column(
                Modifier.padding(top = 14.dp).weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { o ->
                    OptionRow(o, o.id == chosen?.id) {
                        if (mode == Mode.VIDEO) pickedVideo = o.id else pickedAudio = o.id
                    }
                }
                val top = info.best
                if (mode == Mode.VIDEO && top != null && bestShort != null && top.shortSide > bestShort) {
                    Text(
                        "Up to ${top.label} is available with Prefer MP4 off — Settings › Engine. " +
                            "Above ${bestShort}p this source only has VP9/AV1, which plays in fewer apps.",
                        style = T.sub, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }

            Row(
                Modifier.padding(top = 12.dp).fillMaxWidth().height(44.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Ic.Folder, null, tint = D.Muted, modifier = Modifier.size(18.dp))
                Text("Save to", style = T.sub.copy(fontSize = 13.sp))
                Text(folder, style = T.monoValue.copy(color = D.Text), modifier = Modifier.weight(1f))
                Text(
                    "Change", style = T.label.copy(color = accent, fontSize = 13.5.sp),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { changingFolder = true }
                        .padding(horizontal = 6.dp, vertical = 12.dp),
                )
            }

            Row(
                Modifier.padding(top = 8.dp).fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp))
                    .background(accent)
                    .clickable(enabled = chosen != null, role = Role.Button) {
                        val c = chosen ?: return@clickable
                        if (mode == Mode.VIDEO) {
                            onDownload(Mode.VIDEO, c.id, if (c.id == "best") c.tag else c.label, AudioFormat.MP3, mp3Kbps)
                        } else {
                            onDownload(Mode.AUDIO, "", c.label, AudioFormat.valueOf(c.id), mp3Kbps)
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                Icon(Ic.Grab, null, tint = D.Ink, modifier = Modifier.size(20.dp))
                Text(if (mode == Mode.VIDEO) "Download video" else "Download audio", style = T.cta)
                chosen?.bytes?.takeIf { it > 0 }?.let {
                    Text("· ${Fmt.bytes(it)}", style = T.monoValue.copy(color = D.Ink.copy(alpha = 0.7f), fontSize = 13.sp))
                }
            }
        }
    }

    if (changingFolder) {
        val choices = if (mode == Mode.VIDEO) MediaLibrary.VIDEO_FOLDERS else MediaLibrary.AUDIO_FOLDERS
        ChoiceDialog(
            title = if (mode == Mode.VIDEO) "Save videos to" else "Save audio to",
            options = choices, current = folder, mono = true,
            onPick = {
                if (mode == Mode.VIDEO) prefs.videoFolder = it else prefs.audioFolder = it
                changingFolder = false
            },
            onDismiss = { changingFolder = false },
        )
    }
}

@Composable
private fun GlassButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconBox(
        icon, label, onClick, radius = 22.dp, iconSize = 18.dp,
        background = Color(0x14FFFFFF), border = Color(0x1AFFFFFF),
    )
}

@Composable
private fun MetaChip(text: String) {
    Text(
        text, style = T.mono.copy(color = D.Text2),
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x12FFFFFF))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun ModeTab(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val fg = when { !enabled -> D.Faint; selected -> D.Text; else -> D.Text3 }
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(13.dp))
            .background(if (selected) D.Chip else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Tab) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(17.dp))
        Text(label, style = T.label.copy(color = fg, fontSize = 14.5.sp))
    }
}

@Composable
private fun OptionRow(o: Option, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) accent.copy(alpha = 0.08f) else D.Option)
            .border(1.5.dp, if (selected) accent else D.LineStrong, RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton) { onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(o.label, style = T.option)
                if (o.tag.isNotBlank()) {
                    Text(
                        o.tag, style = T.monoTag,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(D.Chip)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(o.sub, style = T.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (o.bytes > 0) Text(Fmt.bytes(o.bytes), style = T.monoValue)
        Box(
            Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) accent else D.Ring, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(accent)) }
    }
}

// ------------------------------------------------------------------ options

/**
 * With Prefer MP4 on, a tier above the best H.264 encode is unreachable — the
 * selector falls back to H.264 below it — so offering it would be a lie.
 */
private fun reachable(info: MediaInfo, preferMp4: Boolean): List<VideoTier> {
    val h264 = info.tiers.firstOrNull { it.codecName == "H.264" }
    return if (preferMp4 && h264 != null) info.tiers.filter { it.shortSide <= h264.shortSide } else info.tiers
}

private fun videoOptions(info: MediaInfo, preferMp4: Boolean): List<Option> {
    val tiers = reachable(info, preferMp4)
    val best = tiers.firstOrNull() ?: return emptyList()
    val rest = tiers.drop(1).filter { it.shortSide >= 360 }.take(4)
    return buildList {
        add(Option("best", "Best", best.label, "Highest the source offers · MP4", best.bytes))
        rest.forEach { t ->
            val sub = if (t.shortSide <= 360) "MP4 · data saver"
            else listOfNotNull("MP4", t.codecName, t.fps.takeIf { it > 0 }?.let { "$it fps" }).joinToString(" · ")
            add(Option(t.shortSide.toString(), t.label, t.friendly ?: "", sub, t.bytes))
        }
    }
}

private fun audioOptions(info: MediaInfo, mp3Kbps: Int): List<Option> = buildList {
    add(Option(AudioFormat.MP3.name, "MP3", "${mp3Kbps}k", "Plays everywhere",
        info.durationSec * mp3Kbps * 1000L / 8))
    info.m4a?.let { add(Option(AudioFormat.M4A.name, "M4A", if (it.abrKbps > 0) "${it.abrKbps}k" else "",
        "Original stream, no re-encode", it.bytes)) }
    info.opus?.let { add(Option(AudioFormat.OPUS.name, "OPUS", if (it.abrKbps > 0) "${it.abrKbps}k" else "",
        "Smallest file at this quality", it.bytes)) }
}

/** The row matching the Settings default: "Best" whenever the source tops out at or below it. */
private fun defaultVideo(options: List<Option>, preferred: String, bestShort: Int?): String {
    val want = preferred.removeSuffix("p").toIntOrNull() ?: return "best"
    if (bestShort == null || bestShort <= want) return "best"
    return options.firstOrNull { it.id.toIntOrNull()?.let { h -> h <= want } == true }?.id ?: "best"
}

private fun defaultAudio(options: List<Option>, preferred: String): String = when {
    preferred.startsWith("M4A") && options.any { it.id == AudioFormat.M4A.name } -> AudioFormat.M4A.name
    preferred.startsWith("OPUS") && options.any { it.id == AudioFormat.OPUS.name } -> AudioFormat.OPUS.name
    else -> AudioFormat.MP3.name
}
