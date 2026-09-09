package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.azm.grabby.model.DownloadJob
import dev.azm.grabby.model.JobState
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

@Composable
fun DownloadsScreen(
    jobs: List<DownloadJob>,
    onCancel: (DownloadJob) -> Unit,
    onRetry: (DownloadJob) -> Unit,
    onRemove: (DownloadJob) -> Unit,
) {
    val active = jobs.firstOrNull { it.state == JobState.RUNNING }
    val queued = jobs.filter { it.state == JobState.QUEUED }
    val completed = jobs.filter { it.state == JobState.COMPLETED }
    val failed = jobs.filter { it.state == JobState.FAILED || it.state == JobState.CANCELLED }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Downloads", style = T.title)
            if (active != null) {
                Text(
                    "Cancel all",
                    style = T.meta.copy(color = G.Brand, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.clickable { jobs.filter { !it.state.isFinished }.forEach(onCancel) },
                )
            }
        }

        if (active != null) {
            Card(Modifier.padding(horizontal = 20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Thumb(active.thumbnail)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(active.title, style = T.item, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(active.meta, style = T.meta)
                        }
                        RoundIconButton(
                            GIcon.Pause, size = 32, iconSize = 14, border = true,
                            onClick = { onCancel(active) },
                        )
                    }
                    ProgressTrack(active.progress)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(active.statusLine, style = T.meta, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                        Text(active.eta.ifBlank { active.speed }, style = T.meta)
                    }
                }
            }
        } else {
            Text(
                "Nothing downloading right now.",
                style = T.meta,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        Section("Queued", queued.isNotEmpty()) {
            queued.forEach { job ->
                MediaRow(job.title, job.meta, job.thumbnail) {
                    Text("Waiting", style = T.meta)
                }
                Hairline()
            }
        }

        Section("Needs attention", failed.isNotEmpty()) {
            failed.forEach { job ->
                Column {
                    MediaRow(job.title, job.meta, job.thumbnail) {
                        RoundIconButton(GIcon.Retry, size = 32, iconSize = 18,
                            onClick = { onRetry(job) })
                        RoundIconButton(GIcon.Trash, size = 32, iconSize = 16, tint = G.N400,
                            onClick = { onRemove(job) })
                    }
                    job.error?.let {
                        Text(it, style = T.meta.copy(color = G.Error),
                            modifier = Modifier.padding(bottom = 10.dp))
                    }
                }
                Hairline()
            }
        }

        Section("Completed", completed.isNotEmpty()) {
            completed.forEach { job ->
                MediaRow(job.title, job.meta, job.thumbnail) {
                    Icon(GIcon.CheckCircle, null, tint = G.Brand, modifier = Modifier.size(18.dp))
                }
                Hairline()
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String, visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    if (!visible) return
    SectionLabel(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp))
    Column(Modifier.padding(horizontal = 20.dp), content = content)
}

/** 6dp brand-filled progress track on the design's grey rail. */
@Composable
fun ProgressTrack(fraction: Float, height: Int = 6) {
    Box(
        Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(G.Thumb),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(G.Brand),
        )
    }
}
