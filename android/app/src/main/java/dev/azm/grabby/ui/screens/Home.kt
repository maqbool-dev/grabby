package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.azm.grabby.model.DownloadJob
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.Card
import dev.azm.grabby.ui.components.Hairline
import dev.azm.grabby.ui.components.MediaRow
import dev.azm.grabby.ui.components.RoundIconButton
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

private val SOURCES = listOf(
    Triple("YouTube", G.Error, "Videos, shorts, playlists"),
    Triple("Instagram", G.Warning, "Reels and posts"),
    Triple("TikTok", G.N900, "Videos without watermark"),
    Triple("X / Twitter", G.Info, "Embedded video and GIFs"),
)

@Composable
fun HomeScreen(
    url: String,
    onUrlChange: (String) -> Unit,
    fetching: Boolean,
    error: String?,
    recent: List<DownloadJob>,
    onPaste: () -> Unit,
    onFetch: () -> Unit,
    onSearch: () -> Unit,
    onSeeAll: () -> Unit,
    onOpenRecent: (DownloadJob) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(G.Brand),
                    contentAlignment = Alignment.Center,
                ) { Icon(GIcon.Logo, null, tint = G.White, modifier = Modifier.size(16.dp)) }
                Text("Grabby", style = T.heading)
            }
            RoundIconButton(GIcon.Search, size = 38, tint = G.N600, onClick = onSearch)
        }

        // Link field. The border and focus ring switch to brand once something is typed,
        // which is how the design signals "ready to fetch".
        val filled = url.isNotBlank()
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(G.White)
                .border(1.dp, if (filled) G.Brand else G.N300, RoundedCornerShape(12.dp))
                .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(GIcon.Link, null, tint = G.N500, modifier = Modifier.size(18.dp))
            Box(Modifier.weight(1f)) {
                if (url.isEmpty()) {
                    Text("Paste a video or audio link", style = T.body.copy(color = G.N500),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = url,
                    onValueChange = onUrlChange,
                    singleLine = true,
                    cursorBrush = SolidColor(G.Brand),
                    textStyle = LocalTextStyle.current.merge(T.body.copy(color = G.N900)),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onGo = { onFetch() }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(G.Brand)
                    .clickable { if (filled) onFetch() else onPaste() }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text(if (filled) "Fetch" else "Paste", style = T.item.copy(color = G.White))
            }
        }

        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SOURCES.take(3).forEach { (name, dot, _) ->
                Row(
                    Modifier
                        .clip(CircleShape)
                        .border(1.dp, G.N200, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                    Text(name, style = T.meta.copy(color = G.N700))
                }
            }
        }

        if (fetching) {
            Card(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                Row(
                    Modifier.background(G.N50).fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp), color = G.Brand, strokeWidth = 2.dp,
                    )
                    Text("Reading the link…", style = T.label)
                }
            }
        }

        if (error != null) {
            Card(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                Text(
                    error,
                    style = T.meta.copy(color = G.Error),
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text("Recent", style = T.item)
            Text(
                "See all",
                style = T.meta.copy(color = G.Brand, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                modifier = Modifier.clickable { onSeeAll() },
            )
        }

        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            if (recent.isEmpty()) {
                Text("Nothing yet — paste a link above.", style = T.meta,
                    modifier = Modifier.padding(vertical = 12.dp))
            }
            recent.forEach { job ->
                MediaRow(
                    title = job.title,
                    meta = job.meta,
                    thumbnail = job.thumbnail,
                    onClick = { onOpenRecent(job) },
                ) {
                    Icon(GIcon.ChevronRight, null, tint = G.N400, modifier = Modifier.size(18.dp))
                }
                Hairline()
            }
        }
    }
}
