package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.MediaAsset
import com.example.core.MediaSortMode
import com.example.core.MediaType
import com.example.core.NexoraMemoryManager
import com.example.core.TimecodeUtil
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import java.io.File

@Composable
fun MediaBrowserPanel(
    state: StudioUiState,
    onImportClick: () -> Unit,
    onCancelImport: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (MediaType?) -> Unit,
    onSortChange: (MediaSortMode) -> Unit,
    onSelectAsset: (String) -> Unit,
    onAddAssetToTimeline: (MediaAsset) -> Unit,
    onInspectAsset: (MediaAsset) -> Unit,
    onRemoveAsset: (String) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    var sortMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(
            title = "${stringResource(R.string.panel_media)} (${state.project.assets.size})",
            accentColor = c.video,
        ) {
            Box {
                StudioIconButton(
                    icon = Icons.Default.Sort,
                    contentDescription = "Sort assets",
                    onClick = { sortMenuOpen = true },
                )
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                    modifier = Modifier.background(c.elevated).border(0.75.dp, c.bevel),
                ) {
                    MediaSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, fontSize = 11.sp, color = if (state.mediaSortMode == mode) c.playhead else c.textPrimary) },
                            onClick = {
                                sortMenuOpen = false
                                onSortChange(mode)
                            },
                            modifier = Modifier.height(32.dp),
                        )
                    }
                }
            }
            StudioIconButton(
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.cd_toggle_media_panel),
                onClick = onCollapse,
            )
        }

        // Import & Search controls
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            StudioToolButton(
                icon = Icons.Default.AddPhotoAlternate,
                contentDescription = stringResource(R.string.cd_import_media),
                label = "Import Media (SAF)",
                onClick = onImportClick,
                active = true,
                accentColor = c.playhead,
                visualHeight = 26.dp,
                testTag = "media_import_button",
                modifier = Modifier.fillMaxWidth(),
            )

            // Search box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(c.void, RoundedCornerShape(2.dp))
                    .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, tint = c.textMuted, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.mediaSearchQuery.isEmpty()) {
                        Text("Search assets...", color = c.textMuted, fontSize = 10.sp)
                    }
                    BasicTextField(
                        value = state.mediaSearchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(color = c.textPrimary, fontSize = 11.sp),
                        cursorBrush = SolidColor(c.playhead),
                        modifier = Modifier.fillMaxWidth().testTag("media_search_input"),
                    )
                }
                if (state.mediaSearchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = c.textMuted,
                        modifier = Modifier.size(13.dp).clickable { onSearchChange("") },
                    )
                }
            }

            // Filter tabs
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                StudioActionChip("ALL", state.mediaTypeFilter == null, { onFilterChange(null) })
                StudioActionChip("VID", state.mediaTypeFilter == MediaType.VIDEO, { onFilterChange(MediaType.VIDEO) }, accentColor = c.video)
                StudioActionChip("IMG", state.mediaTypeFilter == MediaType.IMAGE, { onFilterChange(MediaType.IMAGE) }, accentColor = c.overlay)
                StudioActionChip("AUD", state.mediaTypeFilter == MediaType.AUDIO, { onFilterChange(MediaType.AUDIO) }, accentColor = c.audio)
                StudioActionChip("3D", state.mediaTypeFilter == MediaType.MODEL_3D, { onFilterChange(MediaType.MODEL_3D) }, accentColor = c.model3D)
            }
        }

        // Import progress bar
        if (state.importProgress.active) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .background(c.elevated, RoundedCornerShape(2.dp))
                    .border(0.5.dp, c.playhead.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Importing ${state.importProgress.completedCount + 1}/${state.importProgress.totalCount}: ${state.importProgress.currentFileName}",
                        color = c.textPrimary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    StudioIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_cancel_import),
                        onClick = onCancelImport,
                        tintOverride = c.danger,
                    )
                }
                LinearProgressIndicator(
                    progress = { state.importProgress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = c.playhead,
                    trackColor = c.void,
                )
            }
        }

        // Asset List
        val assets = state.filteredAssets
        if (assets.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.AddPhotoAlternate, null, tint = c.textMuted, modifier = Modifier.size(28.dp))
                    Text(
                        text = if (state.project.assets.isEmpty()) stringResource(R.string.empty_media_hint) else "No assets match filter.",
                        color = c.textMuted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 14.sp,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(assets, key = { it.id }) { asset ->
                    AssetRowCard(
                        asset = asset,
                        selected = asset.id == state.selectedAssetId,
                        onSelect = { onSelectAsset(asset.id) },
                        onAdd = { onAddAssetToTimeline(asset) },
                        onInspect = { onInspectAsset(asset) },
                        onRemove = { onRemoveAsset(asset.id) },
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun AssetRowCard(
    asset: MediaAsset,
    selected: Boolean,
    onSelect: () -> Unit,
    onAdd: () -> Unit,
    onInspect: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = StudioTheme.colors
    val badgeColor = when {
        asset.isCorrupt -> c.danger
        asset.mediaType == MediaType.VIDEO -> c.video
        asset.mediaType == MediaType.IMAGE -> c.overlay
        asset.mediaType == MediaType.AUDIO -> c.audio
        asset.mediaType == MediaType.MODEL_3D -> c.model3D
        else -> c.textMuted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("asset_item_${asset.id}")
            .clip(RoundedCornerShape(2.dp))
            .background(if (selected) c.playheadDim.copy(alpha = 0.65f) else c.elevated)
            .border(0.75.dp, if (selected) c.playhead else c.border, RoundedCornerShape(2.dp))
            .clickable(onClick = onSelect)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Thumbnail box
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 32.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(c.void)
                .border(0.5.dp, c.border, RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val cachedBmp = remember(asset.id) { NexoraMemoryManager.getThumbnail(asset.id) }
            when {
                asset.isCorrupt -> Icon(Icons.Default.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(16.dp))
                cachedBmp != null -> Image(
                    bitmap = cachedBmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_media_thumbnail),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                asset.thumbnailPath != null && File(asset.thumbnailPath).exists() -> AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(File(asset.thumbnailPath)).crossfade(true).build(),
                    contentDescription = stringResource(R.string.cd_media_thumbnail),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                asset.mediaType == MediaType.AUDIO -> {
                    if (asset.waveformPeaks.isNotEmpty()) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                            val step = size.width / asset.waveformPeaks.size.coerceAtLeast(1)
                            val midY = size.height * 0.5f
                            asset.waveformPeaks.forEachIndexed { idx, amp ->
                                val h = amp * size.height * 0.9f
                                drawLine(
                                    color = badgeColor,
                                    start = Offset(idx * step, midY - h / 2),
                                    end = Offset(idx * step, midY + h / 2),
                                    strokeWidth = 1.2f,
                                )
                            }
                        }
                    } else {
                        Icon(Icons.Default.AudioFile, null, tint = badgeColor, modifier = Modifier.size(16.dp))
                    }
                }
                asset.mediaType == MediaType.MODEL_3D -> Icon(Icons.Default.ViewInAr, null, tint = badgeColor, modifier = Modifier.size(16.dp))
                asset.mediaType == MediaType.VIDEO -> Icon(Icons.Default.Videocam, null, tint = badgeColor, modifier = Modifier.size(16.dp))
                else -> Icon(Icons.Default.Image, null, tint = badgeColor, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.width(6.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = asset.name,
                color = if (asset.isCorrupt) c.danger else c.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StudioTextBadge(asset.mediaType.shortCode, badgeColor)
                val metaText = when {
                    asset.isCorrupt -> asset.errorMessage ?: "Invalid"
                    asset.mediaType == MediaType.VIDEO || asset.mediaType == MediaType.AUDIO -> TimecodeUtil.formatShort(asset.durationMs)
                    asset.mediaType == MediaType.IMAGE -> "${asset.width}×${asset.height}"
                    asset.mediaType == MediaType.MODEL_3D -> "${asset.vertexCount}v"
                    else -> ""
                }
                Text(metaText, color = c.textMuted, style = MonoTextStyles.micro, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!asset.isCorrupt) {
                StudioIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add ${asset.name} to timeline",
                    onClick = onAdd,
                    tintOverride = c.playhead,
                )
            }
            StudioIconButton(
                icon = Icons.Default.Info,
                contentDescription = "Asset metadata",
                onClick = onInspect,
            )
            if (selected) {
                StudioIconButton(
                    icon = Icons.Default.Delete,
                    contentDescription = "Remove asset",
                    onClick = onRemove,
                    tintOverride = c.danger,
                )
            }
        }
    }
}
