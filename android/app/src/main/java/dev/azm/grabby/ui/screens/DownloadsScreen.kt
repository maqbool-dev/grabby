package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.model.DownloadJob
import dev.azm.grabby.model.JobState
import dev.azm.grabby.model.Mode
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.LocalAccent
import dev.azm.grabby.ui.theme.Platform
import dev.azm.grabby.ui.theme.T
import java.util.Locale

@Composable
fun DownloadsScreen(
    jobs: List<DownloadJob>,
    throughput: List<Float>,
    onPause: (DownloadJob) -> Unit,
    onResume: (DownloadJob) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetry: (DownloadJob) -> Unit,
    onRemove: (DownloadJob) -> Unit,
    bottomPadding: Dp,
) {
    val accent = LocalAccent.current
    val active = jobs.filter { it.state.isActive }
    val queued = jobs.filter { it.state == JobState.QUEUED }
    val failed = jobs.filter { it.state == JobState.FAILED }
    val running = active.count { it.state == JobState.RUNNING }
    val anyRunning = running > 0 || queued.isNotEmpty()
    val anyPaused = active.any { it.state == JobState.PAUSED }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(bottom = bottomPadding),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Downloads", style = T.pageTitle)
            if (anyRunning || anyPaused) {
                Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(D.Card)
                        .border(1.dp, D.LineStrong, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { if (anyRunning) onPauseAll() else onResumeAll() }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(if (anyRunning) Ic.Pause else Ic.Play, null, tint = D.Text, modifier = Modifier.size(16.dp))
                    Text(if (anyRunning) "Pause all" else "Resume all", style = T.label)
                }
            }
        }

        // Throughput
        val speed = throughput.lastOrNull() ?: 0f
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(D.Card)
                .border(1.dp, D.Line, RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PulseDot(if (running > 0) accent else D.Faint, animate = running > 0)
                    Eyebrow("Throughput")
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(String.format(Locale.US, "%.1f", speed), style = T.bigNumber)
                    Text("MB/s", style = T.monoValue.copy(color = D.Text3, fontSize = 13.sp),
                        modifier = Modifier.padding(bottom = 6.dp))
                }
                Text("$running running · ${queued.size} queued", style = T.sub)
            }
            Sparkline(throughput, accent)
        }

        if (active.isEmpty() && queued.isEmpty() && failed.isEmpty()) {
            Text(
                "Nothing downloading. Copy a link and Grabby offers it on Home.",
                style = T.sub, modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            )
        }

        if (active.isNotEmpty()) {
            GroupLabel("Active", active.size)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                active.forEach { ActiveCard(it, onPause, onResume) }
            }
        }

        if (queued.isNotEmpty() || failed.isNotEmpty()) {
            GroupLabel("Queue", queued.size + failed.size)
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(D.Card).border(1.dp, D.Line, RoundedCornerShape(22.dp)),
            ) {
                val rows = queued + failed
                rows.forEachIndexed { i, job ->
                    if (i > 0) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(D.Line))
                    if (job.state == JobState.FAILED) FailedRow(job, onRetry, onRemove)
                    else QueuedRow(job, first = i == 0)
                }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Eyebrow(text)
        Eyebrow("$count")
    }
}

@Composable
private fun ActiveCard(job: DownloadJob, onPause: (DownloadJob) -> Unit, onResume: (DownloadJob) -> Unit) {
    val accent = LocalAccent.current
    val paused = job.state == JobState.PAUSED
    val platform = Platform.of(job.platform)
    // Prefer the size we were told to expect, so both halves of a merged
    // download read as one file rather than two.
    val total = if (job.expectedBytes > 0) job.expectedBytes else job.totalBytes
    val done = if (job.expectedBytes > 0) (job.progress * job.expectedBytes).toLong() else job.downloadedBytes

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(D.Card)
            .border(1.dp, D.Line, RoundedCornerShape(22.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteThumb(job.thumbnail, Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(job.title, style = T.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformBadge(platform, 16.dp)
                    Text(job.meta, style = T.sub.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconBox(
                if (paused) Ic.Play else Ic.Pause,
                if (paused) "Resume download" else "Pause download",
                { if (paused) onResume(job) else onPause(job) },
                background = D.Raised, border = D.LineRaised, iconSize = if (paused) 16.dp else 18.dp,
            )
        }
        SegmentedBar(job.progress, 12.dp, if (paused) D.Faint else accent)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${(job.progress * 100).toInt()}%", style = T.percent.copy(color = if (paused) D.Text3 else accent))
            if (total > 0) {
                Text(Fmt.progress(done, total), style = T.mono.copy(color = D.Text3, fontSize = 11.5.sp),
                    modifier = Modifier.padding(bottom = 3.dp))
            }
            Text(
                when {
                    paused -> "Paused"
                    job.speedBps > 0 -> listOf(Fmt.rate(job.speedBps), Fmt.eta(job.etaSec))
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    else -> job.statusLine
                },
                style = T.mono.copy(color = D.Text2, fontSize = 11.5.sp, textAlign = TextAlign.End),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 3.dp).weight(1f),
            )
        }
    }
}

@Composable
private fun QueuedRow(job: DownloadJob, first: Boolean) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (job.mode == Mode.AUDIO) Ic.Music else Ic.Video, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(job.title, style = T.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(job.meta, job.expectedBytes.takeIf { it > 0 }?.let(Fmt::bytes)).joinToString(" · "),
                style = T.mono, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            if (job.statusLine == "Waiting for Wi-Fi") "WI-FI" else if (first) "NEXT" else "WAITING",
            style = T.monoTag.copy(letterSpacing = 0.06.sp * 10),
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(D.Chip)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun FailedRow(job: DownloadJob, onRetry: (DownloadJob) -> Unit, onRemove: (DownloadJob) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(D.ErrorTile),
            contentAlignment = Alignment.Center,
        ) { Icon(Ic.Alert, null, tint = D.ErrorIcon, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(job.title, style = T.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(job.error ?: "Failed", style = T.sub.copy(color = D.ErrorText, fontSize = 12.sp),
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(D.Raised)
                .border(1.dp, D.LineRaised, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { onRetry(job) }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Ic.Retry, null, tint = D.Text, modifier = Modifier.size(15.dp))
            Text("Retry", style = T.label.copy(fontSize = 13.sp))
        }
        IconBox(Ic.Close, "Remove from queue", { onRemove(job) },
            background = Color.Transparent, border = null, tint = D.Muted, iconSize = 16.dp)
    }
}
