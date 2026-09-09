package dev.azm.grabby.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.model.FormatOption
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

private val AUDIO_OPTIONS = listOf(
    FormatOption("320", "MP3 · 320 kbps", "Highest quality audio", ""),
    FormatOption("192", "MP3 · 192 kbps", "Recommended", ""),
    FormatOption("128", "MP3 · 128 kbps", "Data saver", ""),
)

/** Builds the video rows from what the link actually offers, not a fixed list. */
fun videoOptions(info: MediaInfo): List<FormatOption> = buildList {
    add(FormatOption("best", "Best available", "Highest the source offers", ""))
    info.tiers.forEach { tier ->
        add(
            FormatOption(
                key = tier.label,
                label = "MP4 · ${tier.label}",
                detail = tier.friendly ?: "",
                sizeLabel = if (tier.bytes > 0) Fmt.bytes(tier.bytes) else "",
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSheet(
    info: MediaInfo,
    mode: Mode,
    selectedKey: String,
    onMode: (Mode) -> Unit,
    onSelect: (String) -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = if (mode == Mode.VIDEO) videoOptions(info) else AUDIO_OPTIONS

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = G.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        scrimColor = G.Overlay,
    ) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Thumb(info.thumbnail, width = 80, height = 54, radius = 8)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(info.title, style = T.item.copy(fontSize = T.body.fontSize),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            info.source,
                            Fmt.duration(info.durationSec).ifBlank { null },
                            info.uploader,
                        ).joinToString(" · "),
                        style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Segmented(
                left = "Video", right = "Audio only",
                leftSelected = mode == Mode.VIDEO,
                onLeft = { onMode(Mode.VIDEO) },
                onRight = { onMode(Mode.AUDIO) },
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option ->
                    val on = option.key == selectedKey
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) G.Brand25 else G.White)
                            .border(1.dp, if (on) G.Brand else G.N200, RoundedCornerShape(10.dp))
                            .clickable { onSelect(option.key) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(option.label, style = T.item)
                            if (option.detail.isNotBlank()) {
                                Text(option.detail, style = T.meta)
                            }
                        }
                        if (option.sizeLabel.isNotBlank()) {
                            Text(option.sizeLabel, style = T.meta.copy(color = G.N600))
                        }
                        Box(
                            Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (on) G.Brand else G.White)
                                .border(1.dp, if (on) G.Brand else G.N300, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(6.dp).clip(CircleShape)
                                    .background(if (on) G.White else Color.Transparent)
                            )
                        }
                    }
                }
            }

            PrimaryButton(
                if (mode == Mode.VIDEO) "Download video" else "Download audio",
                Modifier.fillMaxWidth(),
                onClick = onDownload,
            )
        }
    }
}
