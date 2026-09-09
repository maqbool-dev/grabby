package dev.azm.grabby.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.azm.grabby.ui.GIcon
import dev.azm.grabby.ui.theme.G
import dev.azm.grabby.ui.theme.T

/** The design's primary action: brand fill, 8dp radius, subtle inner ring. */
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) G.Brand else G.N300)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = T.button)
    }
}

/** Uppercase group label used above every list section. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = T.section, modifier = modifier)
}

/** Bordered white card — the design's `border + radius 12 + shadow-xs`. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .shadow(1.dp, RoundedCornerShape(12.dp), clip = false)
            .clip(RoundedCornerShape(12.dp))
            .background(G.White)
            .border(1.dp, G.N200, RoundedCornerShape(12.dp)),
        content = content,
    )
}

/**
 * Video thumbnail with the design's grey placeholder. Falls back to a play glyph
 * when there is no artwork, which is what the mockup shows.
 */
@Composable
fun Thumb(
    url: String?,
    width: Int = 66,
    height: Int = 44,
    radius: Int = 6,
    icon: ImageVector? = GIcon.PlayTriangle,
) {
    Box(
        modifier = Modifier
            .size(width.dp, height.dp)
            .clip(RoundedCornerShape(radius.dp))
            .background(G.Thumb),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            if (icon != null) {
                Icon(icon, null, tint = G.N400, modifier = Modifier.size((height / 2.6).dp))
            }
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Two-option segmented control (Video/Audio, Library tabs, sheet mode). */
@Composable
fun Segmented(
    left: String,
    right: String,
    leftSelected: Boolean,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(G.N100)
            .padding(3.dp),
    ) {
        SegmentedItem(left, leftSelected, Modifier.weight(1f), onLeft)
        SegmentedItem(right, !leftSelected, Modifier.weight(1f), onRight)
    }
}

@Composable
private fun SegmentedItem(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .then(if (selected) Modifier.shadow(1.dp, RoundedCornerShape(6.dp)) else Modifier)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) G.White else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = T.item.copy(color = if (selected) G.N900 else G.N500),
        )
    }
}

/** Circular icon button used for back arrows and row actions. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    size: Int = 36,
    iconSize: Int = 20,
    tint: Color = G.N700,
    border: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .then(if (border) Modifier.border(1.dp, G.N200, CircleShape) else Modifier)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize.dp))
    }
}

/** Shared list row: thumbnail, title + meta, trailing slot. */
@Composable
fun MediaRow(
    title: String,
    meta: String,
    thumbnail: String? = null,
    thumbHeight: Int = 44,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 12.dp),
    ) {
        Thumb(thumbnail, height = thumbHeight)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = T.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** Hairline divider matching the design's `border-bottom: 1px solid #f5f5f5`. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(G.N100))
}
