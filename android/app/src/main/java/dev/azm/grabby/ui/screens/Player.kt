package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.azm.grabby.data.AudioPlayer
import dev.azm.grabby.data.Fmt
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.Hairline
import dev.azm.grabby.ui.components.RoundIconButton
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    player: AudioPlayer,
    title: String,
    meta: String,
    onBack: () -> Unit,
    onShare: () -> Unit,
) {
    // Position is polled rather than observed; MediaPlayer offers no progress callback.
    LaunchedEffect(player.playing) {
        while (player.playing) { player.syncPosition(); delay(500) }
    }

    val fraction =
        if (player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else 0f

    Column(
        Modifier.fillMaxSize().background(G.White)
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(GIcon.ChevronDown, onClick = onBack)
            Text("Now playing", style = T.section)
            Spacer(Modifier.size(36.dp))
        }

        Box(
            Modifier
                .padding(top = 28.dp, bottom = 32.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(G.Thumb),
            contentAlignment = Alignment.Center,
        ) {
            Icon(GIcon.MusicNote, null, tint = G.N400, modifier = Modifier.size(40.dp))
        }

        Text(title, style = T.heading.copy(fontSize = 20.sp, lineHeight = 26.sp))
        Spacer(Modifier.height(6.dp))
        Text(meta, style = T.label.copy(color = G.N500))

        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(G.Thumb),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(CircleShape).background(G.Brand),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Fmt.duration(player.positionMs / 1000), style = T.meta)
            Text(
                "-" + Fmt.duration(((player.durationMs - player.positionMs) / 1000).coerceAtLeast(0)),
                style = T.meta,
            )
        }

        Spacer(Modifier.height(28.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                GIcon.SkipBack, null, tint = G.N600,
                modifier = Modifier.size(26.dp)
                    .clickable { player.seekTo((fraction - 0.1f).coerceAtLeast(0f)) },
            )
            Spacer(Modifier.width(28.dp))
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(G.Brand)
                    .clickable { player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (player.playing) GIcon.Pause else GIcon.PlayLarge,
                    null, tint = G.White, modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(28.dp))
            Icon(
                GIcon.SkipForward, null, tint = G.N600,
                modifier = Modifier.size(26.dp)
                    .clickable { player.seekTo((fraction + 0.1f).coerceAtMost(1f)) },
            )
        }

        Spacer(Modifier.weight(1f))
        Hairline()
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Saved to Library", style = T.label.copy(color = G.N600))
            Text(
                "Share file",
                style = T.label.copy(color = G.Brand, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.clickable { onShare() },
            )
        }
    }
}
