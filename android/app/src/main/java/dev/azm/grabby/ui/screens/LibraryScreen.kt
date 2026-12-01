package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.LocalAccent
import dev.azm.grabby.ui.theme.Platform
import dev.azm.grabby.ui.theme.T

private data class Filter(val id: String, val label: String, val dot: Color? = null)

private val FILTERS = listOf(Filter("all", "All"), Filter("video", "Video"), Filter("audio", "Audio")) +
    Platform.entries.map { Filter(it.code, it.label, it.color) }

@Composable
fun LibraryScreen(
    items: List<LibraryItem>,
    searchOpen: Boolean,
    onSearchOpen: (Boolean) -> Unit,
    onOpen: (LibraryItem) -> Unit,
    bottomPadding: Dp,
) {
    val accent = LocalAccent.current
    var filter by rememberSaveable { mutableStateOf("all") }
    var query by rememberSaveable { mutableStateOf("") }

    val shown = items.filter { m ->
        val byKind = when (filter) {
            "all" -> true
            "video" -> !m.isAudio
            "audio" -> m.isAudio
            else -> m.platform == filter
        }
        byKind && (query.isBlank() || m.title.contains(query, ignoreCase = true))
    }
    val mb = shown.sumOf { it.sizeBytes }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Library", style = T.pageTitle)
                            Text(
                                "${shown.size} ${if (shown.size == 1) "file" else "files"} · ${Fmt.bytes(mb).takeUnless { mb == 0L } ?: "0 MB"} on device",
                                style = T.mono.copy(fontSize = 11.5.sp),
                            )
                        }
                        IconBox(if (searchOpen) Ic.Close else Ic.Search,
                            if (searchOpen) "Close search" else "Search library",
                            { if (searchOpen) { query = ""; onSearchOpen(false) } else onSearchOpen(true) })
                    }
                    if (searchOpen) SearchField(query) { query = it }
                }
            }

            item(span = { GridItemSpan(2) }) {
                Row(
                    Modifier.padding(top = 2.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FILTERS.forEach { f ->
                        val on = f.id == filter
                        Row(
                            Modifier.height(44.dp).clip(RoundedCornerShape(22.dp))
                                .background(if (on) accent else D.Card)
                                .border(1.dp, if (on) accent else D.LineStrong, RoundedCornerShape(22.dp))
                                .clickable(role = Role.Tab) { filter = f.id }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            f.dot?.let { Box(Modifier.size(8.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
                            Text(f.label, style = T.chip.copy(color = if (on) D.Ink else D.Text2))
                        }
                    }
                }
            }

            if (shown.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Text(
                        if (items.isEmpty()) "Nothing saved yet." else "Nothing matches that.",
                        style = T.sub, modifier = Modifier.padding(4.dp),
                    )
                }
            }

            items(shown, key = { it.uri }) { m -> Tile(m) { onOpen(m) } }
        }

        // Fade the grid out under the floating nav.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).background(
                Brush.verticalGradient(0f to Color(0x000C0C0E), 0.55f to Color(0xEB0C0C0E), 1f to D.Ground)
            )
        )
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val accent = LocalAccent.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.padding(top = 14.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp))
            .background(D.Field).border(1.dp, D.LineStrong, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Ic.Search, null, tint = D.Muted, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Search by title", style = T.body.copy(color = D.Muted))
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true, textStyle = T.body,
                cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
    }
}

@Composable
private fun Tile(m: LibraryItem, onClick: () -> Unit) {
    val accent = LocalAccent.current
    // "New" means it arrived in the last day.
    val isNew = System.currentTimeMillis() / 1000 - m.addedAt < 86_400
    Column(
        Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onClick() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(20.dp))
                .background(D.Card).border(1.dp, Color(0xFF1E1E22), RoundedCornerShape(20.dp)),
        ) {
            when {
                m.isAudio -> Box(
                    Modifier.fillMaxSize().background(accent.copy(alpha = 0.11f)).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Waveform(WAVE_LARGE, 18, accent, Modifier.fillMaxWidth().height(50.dp)) }
                m.thumbnail != null -> RemoteThumb(m.thumbnail, Modifier.fillMaxSize())
                else -> LocalThumb(m.uri, Modifier.fillMaxSize())
            }
            DurationBadge(Fmt.duration(m.durationSec), Modifier.align(Alignment.BottomStart).padding(8.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { PlatformBadge(Platform.of(m.platform)) }
            if (isNew) {
                Text(
                    "NEW",
                    style = T.monoTag.copy(color = D.Ink, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em),
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(7.dp))
                        .background(accent).padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(m.title, style = T.chip.copy(lineHeight = 17.5.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(m.meta, style = T.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
