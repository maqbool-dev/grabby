package dev.azm.grabby.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.components.PrimaryButton
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

@Composable
fun OnboardingScreen(onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(G.White)
            .padding(start = 28.dp, end = 28.dp, bottom = 28.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(G.Brand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(GIcon.Logo, null, tint = G.White, modifier = Modifier.size(30.dp))
            }

            Spacer(Modifier.height(28.dp))
            Text("Save anything, watch it later", style = T.display)
            Spacer(Modifier.height(10.dp))
            Text(
                "Paste a link from YouTube, Instagram, TikTok or X. Grabby fetches " +
                    "the file and keeps it in your library.",
                style = T.body,
            )

            Spacer(Modifier.height(28.dp))
            Bullet("Video up to 4K, or audio only as MP3")
            Spacer(Modifier.height(14.dp))
            Bullet("Queue several links and download in the background")
            Spacer(Modifier.height(14.dp))
            Bullet("Everything stays on your device. No account")
        }

        PrimaryButton("Get started", Modifier.fillMaxWidth(), onClick = onStart)
        Spacer(Modifier.height(14.dp))
        Text(
            "Only download content you have the rights to save.",
            style = T.meta,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            GIcon.Check, null, tint = G.Brand,
            modifier = Modifier.padding(top = 3.dp).size(18.dp),
        )
        Text(text, style = T.label)
    }
}
