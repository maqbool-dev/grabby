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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.Card
import dev.azm.grabby.ui.components.Hairline
import dev.azm.grabby.ui.components.RoundIconButton
import dev.azm.grabby.ui.components.SectionLabel
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

private val BROWSE = listOf(
    Triple("YouTube", G.Error, "Videos, shorts, playlists") to "https://m.youtube.com",
    Triple("Instagram", G.Warning, "Reels and posts") to "https://instagram.com",
    Triple("TikTok", G.N900, "Videos without watermark") to "https://tiktok.com",
    Triple("X / Twitter", G.Info, "Embedded video and GIFs") to "https://x.com",
)

@Composable
fun SearchScreen(
    recentSearches: List<String>,
    onBack: () -> Unit,
    onOpenSource: (String) -> Unit,
    onPickRecent: (String) -> Unit,
    onClearRecent: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {

        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RoundIconButton(GIcon.ChevronLeft, onClick = onBack)
            Row(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .border(1.dp, G.N300, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(GIcon.Search, null, tint = G.N500, modifier = Modifier.size(16.dp))
                Text("Search or enter address", style = T.label.copy(color = G.N500))
            }
        }

        SectionLabel("Browse a source", Modifier.padding(horizontal = 20.dp))

        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BROWSE.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (meta, url) ->
                        val (name, dot, hint) = meta
                        Card(Modifier.weight(1f)) {
                            Column(
                                Modifier.clickable { onOpenSource(url) }.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                                Text(name, style = T.item)
                                Text(hint, style = T.meta)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        SectionLabel("Recent searches",
            Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 8.dp))

        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            if (recentSearches.isEmpty()) {
                Text("Links you fetch will show up here.", style = T.meta,
                    modifier = Modifier.padding(vertical = 12.dp))
            }
            recentSearches.forEach { query ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPickRecent(query) }.padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(GIcon.Clock, null, tint = G.N400, modifier = Modifier.size(16.dp))
                    Text(query, style = T.label, modifier = Modifier.weight(1f), maxLines = 1)
                    Icon(
                        GIcon.Close, null, tint = G.N300,
                        modifier = Modifier.size(14.dp).clickable { onClearRecent(query) },
                    )
                }
                Hairline()
            }
        }
    }
}
