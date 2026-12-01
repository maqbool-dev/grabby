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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.azm.grabby.data.MediaLibrary
import dev.azm.grabby.data.Prefs
import dev.azm.grabby.data.YtDlpEngine
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.Accent
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.T

private val VIDEO_QUALITIES = listOf("Best available", "2160p", "1440p", "1080p", "720p", "480p")
private val AUDIO_CHOICES = listOf("MP3 · 320 kbps", "MP3 · 192 kbps", "MP3 · 128 kbps", "M4A · original", "OPUS · original")

@Composable
fun SettingsScreen(
    prefs: Prefs,
    ytdlpVersion: String?,
    updatingEngine: Boolean,
    engineMessage: String?,
    onParallelChanged: () -> Unit,
    onPickCookies: () -> Unit,
    onUpdateEngine: () -> Unit,
    updates: dev.azm.grabby.data.Updates,
    onAllowInstalls: () -> Unit,
    bottomPadding: Dp,
) {
    var picking by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(bottom = bottomPadding),
    ) {
        Text("Settings", style = T.pageTitle, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp))

        Group("Downloads") {
            ValueRow("Video quality", prefs.videoQuality, mono = false, first = true) { picking = "video" }
            ValueRow("Audio format", prefs.audioChoice, mono = false) { picking = "audio" }
            ValueRow("Save to", prefs.videoFolder, mono = true) { picking = "folder" }
            ValueRow("File names", prefs.fileNames, mono = true) { picking = "names" }
        }

        Group("Automation") {
            SwitchRow("Watch clipboard", "Show a ready-to-grab card when you copy a link",
                prefs.watchClipboard, first = true) { prefs.watchClipboard = it }
            SwitchRow("Wi-Fi only", "Hold the queue on mobile data", prefs.wifiOnly) {
                prefs.wifiOnly = it
                onParallelChanged()
            }
            Row(
                Modifier.fillMaxWidth().height(64.dp).drawTopLine().padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Parallel downloads", style = T.itemMedium)
                    Text("Others wait in the queue", style = T.sub)
                }
                Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(D.Ground)
                        .border(1.dp, D.LineStrong, RoundedCornerShape(14.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    StepButton(Ic.Minus, "Fewer parallel downloads") {
                        prefs.parallel = (prefs.parallel - 1).coerceAtLeast(1); onParallelChanged()
                    }
                    Text("${prefs.parallel}", style = T.stepper,
                        modifier = Modifier.widthIn(min = 22.dp).semantics { contentDescription = "${prefs.parallel} at a time" })
                    StepButton(Ic.Plus, "More parallel downloads") {
                        prefs.parallel = (prefs.parallel + 1).coerceAtMost(5); onParallelChanged()
                    }
                }
            }
        }

        Eyebrow("Accent", Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp))
        val current = Accent.of(prefs.accent)
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(68.dp)
                .clip(RoundedCornerShape(22.dp)).background(D.Card).border(1.dp, D.Line, RoundedCornerShape(22.dp))
                .padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(current.label, style = T.monoValue.copy(fontSize = 13.sp), modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Accent.entries.forEach { a ->
                    val on = a == current
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .clickable(role = Role.RadioButton, onClickLabel = a.label) { prefs.accent = a.name }
                            .semantics { contentDescription = a.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Selected: a 3dp gap in the card colour, then a 2dp ring.
                        if (on) Box(Modifier.size(38.dp).border(2.dp, a.color, CircleShape))
                        Box(Modifier.size(28.dp).clip(CircleShape).background(a.color))
                    }
                }
            }
        }

        // Not in the redesign, but these are what made 4K and Instagram downloads
        // work; dropping them would quietly break downloads that work today.
        Group("Engine") {
            ValueRow("Cookies file", if (prefs.cookiesPath.isBlank()) "None" else "Set",
                mono = false, first = true, onClick = onPickCookies)
            SwitchRow("Prefer MP4 / H.264", "Plays anywhere; can cap the top resolution",
                prefs.preferMp4) { prefs.preferMp4 = it }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).drawTopLine()
                    .clickable(role = Role.Button) { onUpdateEngine() }
                    .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("yt-dlp", style = T.itemMedium)
                    Text(
                        when {
                            updatingEngine -> "Updating…"
                            engineMessage != null -> engineMessage
                            else -> "Tap to check for a newer engine"
                        },
                        style = T.sub,
                    )
                }
                if (updatingEngine) Spinner()
                else Text(ytdlpVersion ?: "—", style = T.monoValue.copy(color = D.Text3, fontSize = 13.sp))
            }
        }

        Group("App") {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    .clickable(role = Role.Button) { onUpdateRowTap(updates, onAllowInstalls) }
                    .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("App version", style = T.itemMedium)
                    Text(updateSummary(updates), style = T.sub)
                }
                if (updates.state is dev.azm.grabby.data.UpdateState.Checking) Spinner()
                else Text(updates.installedVersion, style = T.monoValue.copy(color = D.Text3, fontSize = 13.sp))
            }
        }

        Text(
            "Grabby ${updates.installedVersion} · Only download content you have the rights to save.",
            style = T.mono.copy(color = D.Faint),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
        )
    }

    when (picking) {
        "video" -> ChoiceDialog("Video quality", VIDEO_QUALITIES, prefs.videoQuality,
            onPick = { prefs.videoQuality = it; picking = null }, onDismiss = { picking = null })
        "audio" -> ChoiceDialog("Audio format", AUDIO_CHOICES, prefs.audioChoice,
            onPick = { prefs.audioChoice = it; picking = null }, onDismiss = { picking = null })
        "folder" -> ChoiceDialog("Save videos to", MediaLibrary.VIDEO_FOLDERS, prefs.videoFolder, mono = true,
            onPick = { prefs.videoFolder = it; picking = null }, onDismiss = { picking = null })
        "names" -> ChoiceDialog("File names", YtDlpEngine.FILE_NAME_CHOICES, prefs.fileNames, mono = true,
            onPick = { prefs.fileNames = it; picking = null }, onDismiss = { picking = null })
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Eyebrow(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp))
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(D.Card).border(1.dp, D.Line, RoundedCornerShape(22.dp)),
        content = content,
    )
}

/** Hairline between rows inside a group; the first row has none. */
private fun Modifier.drawTopLine() = drawBehind {
    drawLine(D.Line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
}

@Composable
private fun ValueRow(label: String, value: String, mono: Boolean, first: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).then(if (first) Modifier else Modifier.drawTopLine())
            .clickable(role = Role.Button) { onClick() }
            .padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = T.itemMedium, modifier = Modifier.weight(1f))
        Text(
            value,
            style = if (mono) T.monoValue.copy(color = D.Text3, fontSize = 13.sp)
            else TextStyle(fontFamily = T.body.fontFamily, fontSize = 13.sp, color = D.Text3),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp),
        )
        Icon(Ic.Chevron, null, tint = D.Faint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun SwitchRow(label: String, sub: String, checked: Boolean, first: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (first) Modifier else Modifier.drawTopLine())
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = T.itemMedium)
            Text(sub, style = T.sub.copy(lineHeight = 17.sp))
        }
        GSwitch(checked)
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp, 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = D.Text2, modifier = Modifier.size(16.dp)) }
}
