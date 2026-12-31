package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun PanelHeaderBar(
    title: String,
    modifier: Modifier = Modifier,
    accentColor: Color = StudioTheme.colors.playhead,
    trailing: @Composable () -> Unit = {},
) {
    val c = StudioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(
                Brush.verticalGradient(listOf(c.elevated, c.panel))
            )
            .border(width = 0.5.dp, color = c.border)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(11.dp)
                    .background(accentColor)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                color = c.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            trailing()
        }
    }
}

@Composable
fun StudioToolButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    accentColor: Color = StudioTheme.colors.playhead,
    label: String? = null,
    testTag: String? = null,
    visualHeight: Dp = 26.dp,
) {
    val c = StudioTheme.colors
    val bg = when {
        !enabled -> Color.Transparent
        active -> accentColor.copy(alpha = 0.18f)
        else -> c.control
    }
    val border = when {
        !enabled -> c.border.copy(alpha = 0.4f)
        active -> accentColor
        else -> c.border
    }
    val tint = when {
        !enabled -> c.textMuted
        active -> accentColor
        else -> c.textPrimary
    }

    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Row(
        modifier = modifier
            .then(tagMod)
            .clip(RoundedCornerShape(2.dp))
            .background(bg)
            .border(width = 0.75.dp, color = border, shape = RoundedCornerShape(2.dp))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accentColor),
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription }
            .height(visualHeight)
            .padding(horizontal = if (label != null) 7.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        if (label != null) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun StudioIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    testTag: String? = null,
) {
    val c = StudioTheme.colors
    val tint = when {
        !enabled -> c.textMuted
        tintOverride != null -> tintOverride
        active -> c.playhead
        else -> c.textSecondary
    }
    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Box(
        modifier = modifier
            .then(tagMod)
            .clip(RoundedCornerShape(2.dp))
            .background(if (active) c.playheadDim else Color.Transparent)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = c.playhead),
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription }
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun StudioTextBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    background: Color = color.copy(alpha = 0.14f),
) {
    Text(
        text = text,
        color = color,
        style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold),
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(background)
            .border(0.5.dp, color.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
fun VerticalSplitter(
    onDragDp: (Float) -> Unit,
    density: Float,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(6.dp)
            .background(c.base)
            .pointerInput(density) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDp(dragAmount / density.coerceAtLeast(1f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(c.border)
        )
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(22.dp)
                .background(c.bevel, RoundedCornerShape(1.dp))
        )
    }
}

@Composable
fun HorizontalSplitter(
    onDragPx: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(c.base)
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    onDragPx(dragAmount)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(c.border)
        )
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(2.dp)
                .background(c.bevel, RoundedCornerShape(1.dp))
        )
    }
}

@Composable
fun StereoVuMeter(
    level: Float,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val green = c.live
    val amber = c.audio
    val red = c.danger
    val bg = c.void
    val border = c.border

    Canvas(
        modifier = modifier
            .height(10.dp)
            .background(bg, RoundedCornerShape(2.dp))
            .border(0.5.dp, border, RoundedCornerShape(2.dp))
    ) {
        val segments = 14
        val gap = 1.5f
        val segW = (size.width - gap * (segments + 1)) / segments
        val litCount = (level.coerceIn(0f, 1f) * segments).toInt()
        for (i in 0 until segments) {
            val x = gap + i * (segW + gap)
            val color = when {
                i >= segments - 2 -> red
                i >= segments - 5 -> amber
                else -> green
            }
            drawRect(
                color = if (i < litCount) color else color.copy(alpha = 0.16f),
                topLeft = Offset(x, 1.5f),
                size = Size(segW.coerceAtLeast(1f), (size.height - 3f).coerceAtLeast(1f)),
            )
        }
    }
}

@Composable
fun StudioActionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = StudioTheme.colors.playhead,
    testTag: String? = null,
) {
    val c = StudioTheme.colors
    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Box(
        modifier = modifier
            .then(tagMod)
            .clip(RoundedCornerShape(2.dp))
            .background(if (selected) accentColor.copy(alpha = 0.2f) else c.control)
            .border(0.75.dp, if (selected) accentColor else c.border, RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) accentColor else c.textSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
