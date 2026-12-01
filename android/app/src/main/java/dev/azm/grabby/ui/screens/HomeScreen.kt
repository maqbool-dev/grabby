package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.azm.grabby.data.ClipCard
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.model.DownloadJob
import dev.azm.grabby.model.JobState
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.model.Mode
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.LocalAccent
import dev.azm.grabby.ui.theme.Platform
import dev.azm.grabby.ui.theme.T

@Composable
fun HomeScreen(
    clip: ClipCard?,
    url: String,
    onUrlChange: (String) -> Unit,
    probing: Boolean,
    probeError: String?,
    onPaste: () -> Unit,
    onSubmit: () -> Unit,
    active: List<DownloadJob>,
    activeCount: Int,
    onPause: (DownloadJob) -> Unit,
    onResume: (DownloadJob) -> Unit,
    recent: List<LibraryItem>,
    onGrabClip: (Mode) -> Unit,
    onDismissClip: () -> Unit,
    onSearch: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenItem: (LibraryItem) -> Unit,
    bottomPadding: Dp,
    banner: @Composable () -> Unit = {},
) {
    val accent = LocalAccent.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(bottom = bottomPadding),
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ClawMark(40.dp)
                Text("grabby", style = T.wordmark)
            }
            IconBox(Ic.Search, "Search downloads", onSearch)
        }

        banner()
        if (clip != null) ClipboardCard(clip, onGrabClip, onDismissClip)

        // Manual link
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().height(60.dp)
                .clip(RoundedCornerShape(20.dp)).background(D.Field)
                .dashedBorder(D.LineDashed, 20.dp)
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Ic.Link, null, tint = D.Muted, modifier = Modifier.size(20.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (url.isEmpty()) {
                    Text("YouTube, Instagram, TikTok, X…", style = T.body.copy(color = D.Muted),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = url,
                    onValueChange = onUrlChange,
                    singleLine = true,
                    textStyle = T.body,
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (probing) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Spinner() }
            } else {
                Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(D.Raised)
                        .border(1.dp, D.LineRaised, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { if (url.isBlank()) onPaste() else onSubmit() }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(if (url.isBlank()) Ic.Paste else Ic.Grab, null, tint = D.Text, modifier = Modifier.size(16.dp))
                    Text(if (url.isBlank()) "Paste" else "Fetch", style = T.label)
                }
            }
        }
        if (probeError != null) {
            Text(
                probeError, style = T.sub.copy(color = D.ErrorText),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
            )
        }

        // In progress
        val current = active.firstOrNull()
        if (current != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("In progress", style = T.section)
                Text(
                    "$activeCount active →", style = T.monoLink.copy(color = accent),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenDownloads() }.padding(4.dp),
                )
            }
            ActiveRow(current, onPause, onResume)
        }

        // Recent
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Recent", style = T.section)
            Text(
                "Library →", style = T.monoLink.copy(color = D.Text3),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenLibrary() }.padding(4.dp),
            )
        }
        if (recent.isEmpty()) {
            Text(
                "Nothing yet. Copy a link anywhere and it shows up here.",
                style = T.sub, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                items(recent, key = { it.uri }) { item -> RecentTile(item) { onOpenItem(item) } }
            }
        }
    }
}

@Composable
private fun ClipboardCard(clip: ClipCard, onGrab: (Mode) -> Unit, onDismiss: () -> Unit) {
    val accent = LocalAccent.current
    val info = clip.info
    val platform = Platform.from(info?.source)
    val ready = info != null

    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).fillMaxWidth()
            .clip(RoundedCornerShape(28.dp)).background(D.Card)
            .border(1.dp, D.Line, RoundedCornerShape(28.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PulseDot(if (clip.error != null) D.Faint else accent)
                Eyebrow("Copied ${Fmt.ago(clip.copiedAt)}")
            }
            IconBox(
                Ic.Close, "Dismiss", onDismiss,
                modifier = Modifier.offset(x = 12.dp), size = 44.dp, iconSize = 18.dp,
                background = Color.Transparent, border = null, tint = D.Muted,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(74.dp, 98.dp).clip(RoundedCornerShape(16.dp))) {
                RemoteThumb(info?.thumbnail, Modifier.fillMaxSize())
                if (clip.loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
                DurationBadge(Fmt.duration(info?.durationSec ?: 0), Modifier.align(Alignment.BottomStart).padding(6.dp))
            }
            Column(
                Modifier.weight(1f).height(98.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
            ) {
                if (ready) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        PlatformBadge(platform)
                        Text(
                            "${platform?.label ?: info?.source ?: "Link"} · ${kindOf(clip.url, info?.hasVideo ?: true)}",
                            style = T.sub.copy(color = D.Text2, fontSize = 12.5.sp),
                        )
                    }
                }
                Text(
                    when {
                        info != null -> info.title
                        clip.error != null -> clip.error
                        else -> "Reading the link…"
                    },
                    style = if (clip.error != null && info == null) T.sub.copy(color = D.ErrorText, fontSize = 13.sp)
                    else T.cardTitle,
                    maxLines = if (clip.error != null) 3 else 2, overflow = TextOverflow.Ellipsis,
                )
                Text(shortUrl(clip.url), style = T.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (ready && info!!.hasVideo) accent else D.Raised)
                    .clickable(enabled = ready && info!!.hasVideo, role = Role.Button) { onGrab(Mode.VIDEO) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                val fg = if (ready && info!!.hasVideo) D.Ink else D.Faint
                Icon(Ic.Grab, null, tint = fg, modifier = Modifier.size(20.dp))
                Text("Grab video", style = T.cta.copy(color = fg))
            }
            Row(
                Modifier.height(56.dp).clip(RoundedCornerShape(18.dp)).background(D.Raised)
                    .border(1.dp, D.LineRaised, RoundedCornerShape(18.dp))
                    .clickable(enabled = ready, role = Role.Button) { onGrab(Mode.AUDIO) }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val fg = if (ready) D.Text else D.Faint
                Icon(Ic.Music, null, tint = fg, modifier = Modifier.size(18.dp))
                Text("Audio", style = T.label.copy(color = fg, fontSize = 15.sp))
            }
        }
    }
}

@Composable
fun ActiveRow(job: DownloadJob, onPause: (DownloadJob) -> Unit, onResume: (DownloadJob) -> Unit) {
    val accent = LocalAccent.current
    val paused = job.state == JobState.PAUSED
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)).background(D.Card)
            .border(1.dp, D.Line, RoundedCornerShape(22.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RemoteThumb(job.thumbnail, Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(job.title, style = T.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${(job.progress * 100).toInt()}%", style = T.percentSmall.copy(color = if (paused) D.Text3 else accent))
            }
            SegmentedBar(job.progress, 8.dp, if (paused) D.Faint else accent)
            Text(rowMeta(job), style = T.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBox(
            if (paused) Ic.Play else Ic.Pause,
            if (paused) "Resume download" else "Pause download",
            { if (paused) onResume(job) else onPause(job) },
            background = D.Raised, border = D.LineRaised, iconSize = 18.dp,
        )
    }
}

private fun rowMeta(job: DownloadJob): String {
    val what = if (job.mode == Mode.VIDEO) {
        if (job.quality == "best") "Best" else "${job.quality}p"
    } else job.formatLabel
    return when (job.state) {
        JobState.PAUSED -> "$what · Paused"
        JobState.QUEUED -> "$what · ${job.statusLine}"
        else -> if (job.speedBps > 0) {
            listOf(what, Fmt.rate(job.speedBps), Fmt.eta(job.etaSec)).filter { it.isNotBlank() }.joinToString(" · ")
        } else "$what · ${job.statusLine}"
    }
}

@Composable
private fun RecentTile(item: LibraryItem, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier.size(148.dp, 112.dp).clip(RoundedCornerShape(20.dp))
            .background(if (item.isAudio) accent.copy(alpha = 0.11f) else D.Placeholder)
            .clickable(role = Role.Button) { onClick() },
    ) {
        when {
            item.isAudio -> Waveform(WAVE_SMALL, 15, accent,
                Modifier.padding(start = 12.dp, end = 12.dp, top = 22.dp).fillMaxWidth().height(40.dp))
            item.thumbnail != null -> RemoteThumb(item.thumbnail, Modifier.fillMaxSize())
            else -> LocalThumb(item.uri, Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.3f to Color(0x0008080A), 1f to Color(0xD108080A))
            )
        )
        DurationBadge(Fmt.duration(item.durationSec), Modifier.align(Alignment.TopStart).padding(8.dp))
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { PlatformBadge(Platform.of(item.platform)) }
        Text(
            item.title, style = T.tile, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 9.dp),
        )
    }
}

/** "Reel", "Short", "Post"… — what kind of thing was copied, from its URL. */
fun kindOf(url: String, hasVideo: Boolean): String {
    val u = url.lowercase()
    return when {
        !hasVideo -> "Audio"
        "/reel" in u -> "Reel"
        "/shorts/" in u -> "Short"
        "/status/" in u -> "Post"
        "instagram.com/p/" in u -> "Post"
        else -> "Video"
    }
}

/** instagram.com/reel/…7u/?knvt=MWhj — scheme and www dropped, middle elided. */
fun shortUrl(url: String): String {
    val bare = url.substringAfter("://").removePrefix("www.").removePrefix("m.")
    return if (bare.length <= 34) bare else bare.take(19) + "…" + bare.takeLast(14)
}
