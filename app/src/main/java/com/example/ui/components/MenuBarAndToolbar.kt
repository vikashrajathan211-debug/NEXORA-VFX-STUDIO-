package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AspectRatioPreset
import com.example.core.EditorTool
import com.example.core.EffectType
import com.example.core.TrackType
import com.example.ui.ActiveDialog
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

private data class MenuAction(
    val label: String,
    val shortcut: String? = null,
    val icon: ImageVector? = null,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun DesktopMenuAndToolbar(
    state: StudioUiState,
    onImportMedia: () -> Unit,
    onImportProject: () -> Unit,
    onExportProject: () -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSplit: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onDuplicate: () -> Unit,
    onRippleDelete: () -> Unit,
    onDelete: () -> Unit,
    onSetTool: (EditorTool) -> Unit,
    onToggleMedia: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleTimeline: () -> Unit,
    onToggleSnap: () -> Unit,
    onToggleGuides: () -> Unit,
    onToggleAutosave: () -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onAddEffect: (EffectType) -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onOpenDialog: (ActiveDialog) -> Unit,
    onSetViewerMode: (com.example.core.ViewerMode) -> Unit,
    onOpenVfxInspector: () -> Unit,
    onSetWorkspaceMode: (com.example.core.WorkspaceMode) -> Unit,
    onReturnHome: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    var expandedMenu by remember { mutableStateOf<String?>(null) }

    val menus: List<Pair<String, List<MenuAction>>> = listOf(
        "File" to listOf(
            MenuAction("New Project...", "Ctrl+N", Icons.Default.MovieCreation) { onOpenDialog(ActiveDialog.NEW_PROJECT) },
            MenuAction("Open / Recent Projects...", "Ctrl+O", Icons.Default.FileOpen) { onOpenDialog(ActiveDialog.PROJECT_MANAGER) },
            MenuAction("Save Project", "Ctrl+S", Icons.Default.Save) { onSave() },
            MenuAction("Save As...", "Ctrl+⇧+S", Icons.Default.SaveAs) { onOpenDialog(ActiveDialog.SAVE_AS) },
            MenuAction("Import Media (SAF)...", "Ctrl+I", Icons.Default.AddPhotoAlternate) { onImportMedia() },
            MenuAction("Import .nxvfx Package...", null, Icons.Default.FileOpen) { onImportProject() },
            MenuAction("Export .nxvfx Package...", null, Icons.Default.SaveAs) { onExportProject() },
        ),
        "Edit" to listOf(
            MenuAction("Undo", "Ctrl+Z", Icons.AutoMirrored.Filled.Undo, enabled = state.canUndo) { onUndo() },
            MenuAction("Redo", "Ctrl+Y", Icons.AutoMirrored.Filled.Redo, enabled = state.canRedo) { onRedo() },
            MenuAction("Split at Playhead", "S", Icons.Default.ContentCut) { onSplit() },
            MenuAction("Cut Clip", "Ctrl+X", Icons.Default.ContentCut, enabled = state.selectedClipIds.isNotEmpty()) { onCut() },
            MenuAction("Paste Clip", "Ctrl+V", Icons.Default.Save, enabled = state.clipboardClips.isNotEmpty()) { onPaste() },
            MenuAction("Duplicate Clip", "Ctrl+D", Icons.Default.Layers, enabled = state.selectedClipIds.isNotEmpty()) { onDuplicate() },
            MenuAction("Delete Clip", "Del", Icons.Default.DeleteSweep, enabled = state.selectedClipIds.isNotEmpty()) { onDelete() },
            MenuAction("Ripple Delete", "⇧+Del", Icons.Default.DeleteSweep, enabled = state.selectedClipIds.isNotEmpty()) { onRippleDelete() },
        ),
        "View" to listOf(
            MenuAction("Media Browser", null, null, checked = state.workspacePrefs.showMediaPanel) { onToggleMedia() },
            MenuAction("Inspector / Layers", null, null, checked = state.workspacePrefs.showInspectorPanel) { onToggleInspector() },
            MenuAction("Timeline Panel", null, null, checked = state.workspacePrefs.showTimelinePanel) { onToggleTimeline() },
            MenuAction("Node Compositor", null, null, checked = state.viewerMode == com.example.core.ViewerMode.NODE_GRAPH) { onSetViewerMode(com.example.core.ViewerMode.NODE_GRAPH) },
            MenuAction("Alpha Channel View", null, null, checked = state.viewerMode == com.example.core.ViewerMode.ALPHA_MATTE) { onSetViewerMode(com.example.core.ViewerMode.ALPHA_MATTE) },
            MenuAction("Checkerboard View", null, null, checked = state.viewerMode == com.example.core.ViewerMode.CHECKERBOARD) { onSetViewerMode(com.example.core.ViewerMode.CHECKERBOARD) },
            MenuAction("Chroma Matte View", null, null, checked = state.viewerMode == com.example.core.ViewerMode.CHROMA_MATTE) { onSetViewerMode(com.example.core.ViewerMode.CHROMA_MATTE) },
            MenuAction("Before / After Split", null, null, checked = state.viewerMode == com.example.core.ViewerMode.BEFORE_AFTER) { onSetViewerMode(com.example.core.ViewerMode.BEFORE_AFTER) },
            MenuAction("Safe Guides & Grid", null, Icons.Default.GridOn, checked = state.workspacePrefs.showSafeGuides) { onToggleGuides() },
            MenuAction("Snap to Edges", null, null, checked = state.workspacePrefs.snapEnabled) { onToggleSnap() },
            MenuAction("Workspace Layouts...", null, Icons.Default.ViewSidebar) { onOpenDialog(ActiveDialog.WORKSPACE_LAYOUTS) },
        ),
        "Project" to listOf(
            MenuAction("Project Settings...", null, Icons.Default.Settings) { onOpenDialog(ActiveDialog.PROJECT_SETTINGS) },
            MenuAction("Rename Project...", null, Icons.Default.Settings) { onOpenDialog(ActiveDialog.RENAME_PROJECT) },
            MenuAction("Canvas 16:9 (Widescreen)", null, null, checked = state.project.settings.aspectRatio == AspectRatioPreset.RATIO_16_9) { onSetAspectRatio(AspectRatioPreset.RATIO_16_9) },
            MenuAction("Canvas 9:16 (Vertical)", null, null, checked = state.project.settings.aspectRatio == AspectRatioPreset.RATIO_9_16) { onSetAspectRatio(AspectRatioPreset.RATIO_9_16) },
            MenuAction("Canvas 1:1 (Square)", null, null, checked = state.project.settings.aspectRatio == AspectRatioPreset.RATIO_1_1) { onSetAspectRatio(AspectRatioPreset.RATIO_1_1) },
            MenuAction("Canvas 4:3 (Classic)", null, null, checked = state.project.settings.aspectRatio == AspectRatioPreset.RATIO_4_3) { onSetAspectRatio(AspectRatioPreset.RATIO_4_3) },
            MenuAction("Autosave Recovery", null, null, checked = state.workspacePrefs.autosaveEnabled) { onToggleAutosave() },
        ),
        "Tools" to listOf(
            MenuAction("Select Tool", "V", null, checked = state.activeTool == EditorTool.SELECT) { onSetTool(EditorTool.SELECT) },
            MenuAction("Razor Cut Tool", "C", null, checked = state.activeTool == EditorTool.RAZOR) { onSetTool(EditorTool.RAZOR) },
            MenuAction("Trim Tool", "T", null, checked = state.activeTool == EditorTool.TRIM) { onSetTool(EditorTool.TRIM) },
            MenuAction("Node Compositor", null, Icons.Default.Layers) { onSetViewerMode(com.example.core.ViewerMode.NODE_GRAPH) },
            MenuAction("Masks & Rotoscoping", null, Icons.Default.AutoFixHigh) { onSetViewerMode(com.example.core.ViewerMode.ROTO_MASK); onOpenVfxInspector() },
            MenuAction("Motion Mask Tracking", null, Icons.Default.Tune) { onOpenVfxInspector() },
            MenuAction("Add Video Track", null, Icons.Default.ViewTimeline) { onAddTrack(TrackType.VIDEO) },
            MenuAction("Add Audio Track", null, Icons.Default.ViewTimeline) { onAddTrack(TrackType.AUDIO) },
            MenuAction("Add Layer...", "L", Icons.Default.Layers) { onOpenDialog(ActiveDialog.ADD_LAYER) },
        ),
        "Effects" to listOf(
            MenuAction("VFX Inspector (Key/Mask/AI)...", null, Icons.Default.AutoFixHigh) { onOpenVfxInspector() },
            MenuAction("Chroma Key / Green Screen", null, Icons.Default.Tune) { onSetViewerMode(com.example.core.ViewerMode.CHROMA_MATTE); onOpenVfxInspector() },
            MenuAction("AI Object Segmentation", null, Icons.Default.AutoFixHigh) { onOpenVfxInspector() },
            MenuAction("Browse All Effects...", null, Icons.Default.AutoFixHigh) { onOpenDialog(ActiveDialog.ADD_EFFECT) },
            MenuAction("Brightness / Contrast", null, Icons.Default.Tune) { onAddEffect(EffectType.CONTRAST) },
            MenuAction("Saturation Boost", null, Icons.Default.Tune) { onAddEffect(EffectType.SATURATION) },
            MenuAction("Amber Vintage Tint", null, Icons.Default.AutoFixHigh) { onAddEffect(EffectType.TINT_WARM) },
            MenuAction("Cyan Sci-Fi Grade", null, Icons.Default.AutoFixHigh) { onAddEffect(EffectType.TINT_CYAN) },
            MenuAction("Gaussian Blur", null, Icons.Default.AutoFixHigh) { onAddEffect(EffectType.BLUR) },
            MenuAction("Vignette", null, Icons.Default.AutoFixHigh) { onAddEffect(EffectType.VIGNETTE) },
            MenuAction("CRT Scanlines", null, Icons.Default.AutoFixHigh) { onAddEffect(EffectType.SCANLINES) },
        ),
        "Render" to listOf(
            MenuAction("Render & Export Frame...", "Ctrl+M", Icons.Default.PlayArrow) { onOpenDialog(ActiveDialog.RENDER_EXPORT) },
            MenuAction("Export .nxvfx Project...", null, Icons.Default.SaveAs) { onExportProject() },
        ),
        "Help" to listOf(
            MenuAction("System Diagnostics & Logs...", null, Icons.Default.Terminal) { onOpenDialog(ActiveDialog.DIAGNOSTICS) },
            MenuAction("Shortcuts & Reference...", null, Icons.Default.Settings) { onOpenDialog(ActiveDialog.SHORTCUTS_HELP) },
        ),
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(Brush.verticalGradient(listOf(c.elevated, c.panel)))
            .border(0.5.dp, c.border)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Brand badge — exact NX monogram logo returns cleanly to Home / Library
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(androidx.compose.ui.graphics.Color.Black)
                .border(0.5.dp, c.playhead.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .clickable { onReturnHome() }
                .padding(horizontal = 5.dp, vertical = 2.dp)
                .testTag("editor_home_brand_btn"),
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.nx_brand_logo),
                contentDescription = "Return to Home Library",
                modifier = Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "HOME",
                color = c.textPrimary,
                style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
            )
        }

        Spacer(Modifier.width(6.dp))

        // Classic desktop menu strip
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            for ((menuTitle, actions) in menus) {
                Box {
                    Text(
                        text = menuTitle,
                        color = if (expandedMenu == menuTitle) c.playhead else c.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .testTag("menu_${menuTitle.lowercase()}")
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (expandedMenu == menuTitle) c.playheadDim else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { expandedMenu = if (expandedMenu == menuTitle) null else menuTitle }
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                    )
                    DropdownMenu(
                        expanded = expandedMenu == menuTitle,
                        onDismissRequest = { expandedMenu = null },
                        modifier = Modifier
                            .background(c.elevated)
                            .border(0.75.dp, c.bevel),
                    ) {
                        actions.forEachIndexed { idx, action ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = action.label,
                                            color = if (action.enabled) c.textPrimary else c.textMuted,
                                            fontSize = 11.sp,
                                        )
                                        if (action.shortcut != null) {
                                            Spacer(Modifier.width(14.dp))
                                            Text(
                                                text = action.shortcut,
                                                color = c.textMuted,
                                                style = MonoTextStyles.micro,
                                            )
                                        }
                                    }
                                },
                                leadingIcon = {
                                    when {
                                        action.checked == true -> Icon(Icons.Default.Check, null, tint = c.playhead, modifier = Modifier.size(14.dp))
                                        action.icon != null -> Icon(action.icon, null, tint = if (action.enabled) c.textSecondary else c.textMuted, modifier = Modifier.size(14.dp))
                                        else -> Spacer(Modifier.size(14.dp))
                                    }
                                },
                                enabled = action.enabled,
                                onClick = {
                                    expandedMenu = null
                                    action.onClick()
                                },
                                modifier = Modifier.height(34.dp),
                            )
                            if (idx == 3 && menuTitle == "File") {
                                HorizontalDivider(color = c.border, thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.width(4.dp))

        // Dedicated Workspace Switcher (Edit | Track | FX | Sim | 3D | Grade | Nodes | Render)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            com.example.core.WorkspaceMode.entries.forEach { wm ->
                val accent = when (wm) {
                    com.example.core.WorkspaceMode.TRACKING -> c.live
                    com.example.core.WorkspaceMode.PARTICLES -> androidx.compose.ui.graphics.Color(0xFFF97316)
                    com.example.core.WorkspaceMode.SIM -> androidx.compose.ui.graphics.Color(0xFF0EA5E9)
                    com.example.core.WorkspaceMode.CGI_3D -> androidx.compose.ui.graphics.Color(0xFF38BDF8)
                    com.example.core.WorkspaceMode.GRADE -> androidx.compose.ui.graphics.Color(0xFFE879F9)
                    com.example.core.WorkspaceMode.NODES -> c.compositing
                    com.example.core.WorkspaceMode.EXPORT -> c.audio
                    else -> c.playhead
                }
                StudioActionChip(
                    text = wm.label,
                    selected = state.workspaceMode == wm,
                    onClick = { onSetWorkspaceMode(wm) },
                    accentColor = accent,
                    testTag = "workspace_mode_${wm.name.lowercase()}",
                )
            }
        }

        Spacer(Modifier.width(6.dp))

        // Right quick toolbar buttons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            StudioIconButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Undo",
                onClick = onUndo,
                enabled = state.canUndo,
                testTag = "toolbar_undo",
            )
            StudioIconButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                contentDescription = "Redo",
                onClick = onRedo,
                enabled = state.canRedo,
                testTag = "toolbar_redo",
            )
            StudioIconButton(
                icon = Icons.Default.Save,
                contentDescription = "Save project",
                onClick = onSave,
                tintOverride = if (state.isDirty) c.audio else c.live,
                testTag = "toolbar_save",
            )
            StudioIconButton(
                icon = Icons.Default.AddPhotoAlternate,
                contentDescription = "Import media",
                onClick = onImportMedia,
                tintOverride = c.playhead,
                testTag = "toolbar_import",
            )
            StudioToolButton(
                icon = Icons.Default.PlayArrow,
                contentDescription = "Render and export",
                label = "EXPORT",
                onClick = { onOpenDialog(ActiveDialog.RENDER_EXPORT) },
                active = true,
                accentColor = c.playhead,
                visualHeight = 24.dp,
                testTag = "toolbar_render",
            )
        }
    }
}
