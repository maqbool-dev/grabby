package dev.azm.grabby.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.Hairline
import dev.azm.grabby.ui.components.MediaRow
import dev.azm.grabby.ui.components.Segmented
import dev.azm.grabby.ui.theme.T

@Composable
fun LibraryScreen(
    items: List<LibraryItem>,
    videoTab: Boolean,
    onTab: (Boolean) -> Unit,
    onOpen: (LibraryItem) -> Unit,
) {
    val shown = items.filter { it.isAudio != videoTab }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Library", style = T.title,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 14.dp))

        Segmented(
            left = "Video", right = "Audio", leftSelected = videoTab,
            onLeft = { onTab(true) }, onRight = { onTab(false) },
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        )

        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
            if (shown.isEmpty()) {
                Text(
                    if (videoTab) "No videos saved yet." else "No audio saved yet.",
                    style = T.meta, modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            shown.forEach { item ->
                MediaRow(item.title, item.meta, thumbHeight = 48, onClick = { onOpen(item) }) {
                    Icon(GIcon.MoreVertical, null, tint = dev.azm.grabby.ui.theme.G.N400,
                        modifier = Modifier.size(18.dp))
                }
                Hairline()
            }
        }
    }
}
