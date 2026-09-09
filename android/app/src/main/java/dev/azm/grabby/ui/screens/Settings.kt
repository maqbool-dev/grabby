package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.azm.grabby.data.Prefs
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.Card
import dev.azm.grabby.ui.components.Hairline
import dev.azm.grabby.ui.components.SectionLabel
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

private val VIDEO_QUALITIES = listOf("Best available", "2160p", "1440p", "1080p", "720p", "480p")
private val AUDIO_BITRATES = listOf("320", "256", "192", "128")

@Composable
fun SettingsScreen(
    prefs: Prefs,
    storageUsed: String,
    fileCount: Int,
    saveLocation: String,
    ytdlpVersion: String?,
    updatingEngine: Boolean,
    engineMessage: String?,
    onPickCookies: () -> Unit,
    onUpdateEngine: () -> Unit,
) {
    var picking by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Settings", style = T.title,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 14.dp))

        Group("Downloads") {
            ValueRow("Default video quality", "Used when you tap download",
                prefs.videoQuality) { picking = "video" }
            Hairline()
            ValueRow("Default audio format", "For audio-only grabs",
                "MP3 ${prefs.audioBitrate}") { picking = "audio" }
            Hairline()
            ToggleRow("Prefer MP4 / H.264", "Widest compatibility; may cap resolution",
                prefs.preferMp4) { prefs.preferMp4 = it }
            Hairline()
            ToggleRow("Wi-Fi only", "Pause downloads on mobile data",
                prefs.wifiOnly) { prefs.wifiOnly = it }
        }

        Group("Behaviour") {
            ToggleRow("Detect links automatically", "Offer to grab a copied link",
                prefs.detectLinks) { prefs.detectLinks = it }
            Hairline()
            ValueRow(
                "Cookies file",
                "Lifts rate limits and unlocks private videos",
                if (prefs.cookiesPath.isBlank()) "None" else "Set",
                onClick = onPickCookies,
            )
            Hairline()
            ValueRow("Save location", saveLocation, "Internal") {}
        }

        Group("About") {
            ValueRow("Storage used", "$fileCount file${if (fileCount == 1) "" else "s"}",
                storageUsed) {}
            Hairline()
            ValueRow(
                "yt-dlp",
                when {
                    updatingEngine -> "Updating…"
                    engineMessage != null -> engineMessage
                    else -> "Tap to check for a newer engine"
                },
                ytdlpVersion ?: "—",
                onClick = onUpdateEngine,
            )
        }

        Text("Grabby 1.0 · only download content you have the rights to save.",
            style = T.meta.copy(color = G.N400),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 28.dp))
    }

    when (picking) {
        "video" -> ChoiceDialog("Default video quality", VIDEO_QUALITIES, prefs.videoQuality,
            onPick = { prefs.videoQuality = it; picking = null }, onDismiss = { picking = null })
        "audio" -> ChoiceDialog("Default audio bitrate", AUDIO_BITRATES.map { "$it kbps" },
            "${prefs.audioBitrate} kbps",
            onPick = { prefs.audioBitrate = it.removeSuffix(" kbps"); picking = null },
            onDismiss = { picking = null })
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionLabel(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp))
    Card(Modifier.padding(horizontal = 20.dp), content = content)
}

@Composable
private fun RowShell(
    label: String,
    hint: String,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = T.item)
            Text(hint, style = T.meta)
        }
        trailing()
    }
}

@Composable
private fun ValueRow(label: String, hint: String, value: String, onClick: () -> Unit) {
    RowShell(label, hint, onClick) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(value, style = T.meta.copy(color = G.N500))
            Icon(GIcon.ChevronRight, null, tint = G.N400, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ToggleRow(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    RowShell(label, hint, { onChange(!checked) }) {
        Box(
            Modifier
                .size(40.dp, 24.dp)
                .clip(CircleShape)
                .background(if (checked) G.Brand else G.N200)
                .padding(2.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(G.White))
        }
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text(title, style = T.heading) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(option) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(option, style = T.label.copy(color = G.N900), modifier = Modifier.weight(1f))
                        if (option == current) {
                            Icon(GIcon.Check, null, tint = G.Brand, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        containerColor = G.White,
    )
}
