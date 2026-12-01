package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.data.UpdateState
import dev.azm.grabby.data.Updates
import dev.azm.grabby.ui.Ic
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.theme.D
import dev.azm.grabby.ui.theme.LocalAccent
import dev.azm.grabby.ui.theme.T

/** The Home card for a new version of Grabby itself, in the clipboard card's style. */
@Composable
fun UpdateCard(updates: Updates, onAllowInstalls: () -> Unit) {
    val accent = LocalAccent.current
    val state = updates.state
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.NeedsPermission -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Installing -> state.release
        is UpdateState.Failed -> state.release
        else -> null
    } ?: return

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
                PulseDot(if (state is UpdateState.Failed) D.Faint else accent)
                Eyebrow(
                    when (state) {
                        is UpdateState.Downloading -> "Downloading update"
                        is UpdateState.Installing -> "Installing update"
                        is UpdateState.Failed -> "Update didn't finish"
                        else -> "Update available"
                    }
                )
            }
            if (state is UpdateState.Available) {
                IconBox(
                    Ic.Close, "Not now", updates::dismiss,
                    modifier = Modifier.offset(x = 12.dp), iconSize = 18.dp,
                    background = Color.Transparent, border = null, tint = D.Muted,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ClawMark(48.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Grabby ${release.version}", style = T.cardTitle)
                Text(
                    "You have ${updates.installedVersion}" +
                        (release.apkBytes.takeIf { it > 0 }?.let { " · ${Fmt.bytes(it)}" } ?: ""),
                    style = T.mono,
                )
            }
        }

        when (state) {
            is UpdateState.Downloading -> {
                SegmentedBar(if (state.total > 0) state.done.toFloat() / state.total else 0f, 10.dp, accent)
                Text(Fmt.progress(state.done, state.total), style = T.mono.copy(color = D.Text3))
            }
            is UpdateState.Installing -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Spinner()
                Text(
                    "Grabby closes for a moment to finish, then lets you know. If Android asks, tap Update.",
                    style = T.sub.copy(color = D.Text2, fontSize = 13.sp),
                )
            }
            is UpdateState.NeedsPermission -> {
                Text(
                    "Android needs your OK once before Grabby can install its own updates. " +
                        "Turn on \"Allow from this source\", then come back.",
                    style = T.sub.copy(color = D.Text2, fontSize = 13.sp),
                )
                CardButton("Allow installs", accent, D.Ink, onAllowInstalls)
            }
            is UpdateState.Failed -> {
                Text(state.message, style = T.sub.copy(color = D.ErrorText, fontSize = 13.sp))
                CardButton("Try again", D.Raised, D.Text, updates::start, border = true)
            }
            else -> {
                notesPreview(release.notes)?.let {
                    Text(it, style = T.sub.copy(color = D.Text2, fontSize = 13.sp, lineHeight = 18.sp),
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                CardButton("Update now", accent, D.Ink, updates::start)
            }
        }
    }
}

@Composable
private fun CardButton(label: String, bg: Color, fg: Color, onClick: () -> Unit, border: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp)).background(bg)
            .then(if (border) Modifier.border(1.dp, D.LineRaised, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(role = Role.Button) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Icon(Ic.Grab, null, tint = fg, modifier = Modifier.size(18.dp))
        Text(label, style = T.cta.copy(color = fg, fontSize = 16.sp))
    }
}

/** Release notes are Markdown; show their first few plain lines. */
private fun notesPreview(notes: String): String? =
    notes.lines()
        .map { it.trim().removePrefix("- ").removePrefix("* ").trimStart('#').replace("**", "").replace("`", "").trim() }
        .filter { it.isNotBlank() && !it.startsWith("```") }
        .take(4)
        .joinToString("\n")
        .ifBlank { null }

/** The one line the Settings row shows for each state. */
fun updateSummary(updates: Updates): String = when (val s = updates.state) {
    UpdateState.Idle -> "Tap to check for updates"
    UpdateState.Checking -> "Checking GitHub…"
    UpdateState.UpToDate -> "You have the latest"
    is UpdateState.Available -> "${s.release.version} is available — tap to update"
    is UpdateState.NeedsPermission -> "Allow installs to update to ${s.release.version}"
    is UpdateState.Downloading -> "Downloading ${s.release.version}… ${Fmt.progress(s.done, s.total)}"
    is UpdateState.Installing -> "Installing ${s.release.version} — Grabby closes briefly"
    is UpdateState.Failed -> s.message
}

/** Settings row tap: act on what is pending, otherwise check again. */
fun onUpdateRowTap(updates: Updates, onAllowInstalls: () -> Unit) {
    when (val s = updates.state) {
        is UpdateState.Available -> updates.start()
        is UpdateState.NeedsPermission -> onAllowInstalls()
        is UpdateState.Failed -> if (s.release != null) updates.start() else updates.check(force = true)
        is UpdateState.Downloading, is UpdateState.Installing, UpdateState.Checking -> Unit
        else -> updates.check(force = true)
    }
}
