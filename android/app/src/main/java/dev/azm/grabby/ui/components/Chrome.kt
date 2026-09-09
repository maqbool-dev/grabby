package dev.azm.grabby.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", GIcon.Home),
    DOWNLOADS("Downloads", GIcon.Download),
    LIBRARY("Library", GIcon.Library),
    SETTINGS("Settings", GIcon.Settings),
}

@Composable
fun TabBar(current: Tab, activeDownloads: Int, onSelect: (Tab) -> Unit) {
    Column {
        Hairline(Modifier.background(G.N200))
        Row(
            Modifier.fillMaxWidth().background(G.White).padding(top = 8.dp, bottom = 6.dp),
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                Column(
                    Modifier.weight(1f).clickable { onSelect(tab) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            tab.icon, null,
                            tint = if (selected) G.Brand else G.N500,
                            modifier = Modifier.size(22.dp),
                        )
                        if (tab == Tab.DOWNLOADS && activeDownloads > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 7.dp, y = (-3).dp)
                                    .defaultMinSize(16.dp, 16.dp)
                                    .clip(CircleShape)
                                    .background(G.Brand)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "$activeDownloads",
                                    style = T.meta.copy(
                                        color = G.White, fontSize = 10.sp, lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        }
                    }
                    Text(
                        tab.label,
                        style = T.meta.copy(
                            color = if (selected) G.Brand else G.N500,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}

/** Dark pill toast with a View action, matching the design. */
@Composable
fun GrabbyToast(text: String, onView: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(G.N900)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(GIcon.Check, null, tint = G.Brand300, modifier = Modifier.size(16.dp))
        Text(text, style = T.meta.copy(color = G.White), modifier = Modifier.weight(1f))
        Text(
            "View",
            style = T.meta.copy(color = G.Brand300, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.clickable { onView() },
        )
    }
}
