package com.example.ui.home

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AppRoute
import com.example.core.ProjectSortMode
import com.example.core.ProjectSummary
import com.example.core.ProjectType
import com.example.core.TimecodeUtil
import com.example.core.WorkspaceMode
import com.example.data.ProjectRepository
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class QuickToolAction(
    val id: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit,
)

@Composable
fun NexoraHomeLibraryScreen(
    state: StudioUiState,
    onNewProjectClick: () -> Unit,
    onQuickCreate: (ProjectType, WorkspaceMode?) -> Unit,
    onNavigateRoute: (AppRoute) -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onToggleAutosave: () -> Unit,
    onProbeGpu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(ProjectSortMode.MODIFIED) }
    var isGridView by remember { mutableStateOf(true) }
    var showSortMenu by remember { mutableStateOf(false) }

    var showProfileDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var unavailableToolTitle by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectSummary?>(null) }

    val filteredProjects = remember(state.recentProjects, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase()
        val base = if (q.isEmpty()) state.recentProjects else state.recentProjects.filter {
            it.name.lowercase().contains(q) || it.projectType.label.lowercase().contains(q)
        }
        when (sortMode) {
            ProjectSortMode.MODIFIED -> base.sortedByDescending { it.updatedAtMs }
            ProjectSortMode.NAME -> base.sortedBy { it.name.lowercase() }
            ProjectSortMode.DURATION -> base.sortedByDescending { it.durationMs }
            ProjectSortMode.SIZE -> base.sortedByDescending { it.fileSizeBytes }
            ProjectSortMode.TYPE -> base.sortedBy { it.projectType.label }
        }
    }

    val quickActions = remember {
        listOf(
            QuickToolAction("edit_video", "Edit Video", "Timeline cut & mix", Icons.Default.MovieCreation, Color(0xFF38BDF8)) {
                onQuickCreate(ProjectType.VIDEO_EDIT, WorkspaceMode.EDIT)
            },
            QuickToolAction("edit_image", "Edit Image", "Layers & retouch", Icons.Default.Image, Color(0xFFE879F9)) {
                onQuickCreate(ProjectType.IMAGE_EDIT, WorkspaceMode.EDIT)
            },
            QuickToolAction("ai_gen", "AI Generator", "Not configured", Icons.Default.AutoAwesome, Color(0xFF94A3B8)) {
                unavailableToolTitle = "AI Generator"
            },
            QuickToolAction("auto_captions", "Auto Captions", "Not implemented", Icons.Default.ClosedCaption, Color(0xFF94A3B8)) {
                unavailableToolTitle = "Auto Captions"
            },
            QuickToolAction("vfx_tools", "VFX Tools", "Key, mask & particles", Icons.Default.AutoFixHigh, Color(0xFFF97316)) {
                onQuickCreate(ProjectType.VFX_COMPOSITING, WorkspaceMode.PARTICLES)
            },
            QuickToolAction("compositing", "Compositing", "Node graph editor", Icons.Default.Layers, Color(0xFFA78BFA)) {
                onQuickCreate(ProjectType.VFX_COMPOSITING, WorkspaceMode.NODES)
            },
            QuickToolAction("tracking", "Motion Tracking", "Point, planar & 3D", Icons.Default.TrackChanges, Color(0xFF22C55E)) {
                onQuickCreate(ProjectType.VFX_COMPOSITING, WorkspaceMode.TRACKING)
            },
            QuickToolAction("cgi_3d", "3D CGI", "Camera, lights & meshes", Icons.Default.ViewInAr, Color(0xFF2DD4BF)) {
                onQuickCreate(ProjectType.CGI_3D, WorkspaceMode.CGI_3D)
            },
            QuickToolAction("asset_lib", "Asset Library", "Saved project media", Icons.Default.PermMedia, Color(0xFF60A5FA)) {
                onNavigateRoute(AppRoute.ASSET_LIBRARY)
            },
            QuickToolAction("templates", "Templates", "Starter setups", Icons.Default.DashboardCustomize, Color(0xFFF59E0B)) {
                onNavigateRoute(AppRoute.TEMPLATES)
            },
            QuickToolAction("all_tools", "All Tools", "Full studio index", Icons.Default.Apps, Color(0xFF00C8F0)) {
                onNavigateRoute(AppRoute.ALL_TOOLS)
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A0C10), c.base))
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("home_library_screen"),
    ) {
        // ── TOP HEADER ────────────────────────────────────────────────
        HomeTopHeader(
            recoveryCount = state.recentProjects.count { it.hasRecoverySnapshot },
            onNotifications = { showNotificationsDialog = true },
            onSettings = { onProbeGpu(); showSettingsDialog = true },
            onProfile = { showProfileDialog = true },
        )

        if (!state.statusBanner.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.playheadDim)
                    .padding(horizontal = 16.dp, vertical = 5.dp),
            ) {
                Text(state.statusBanner, color = c.playhead, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // ── RESPONSIVE BODY (PORTRAIT & LANDSCAPE) ────────────────────
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 680.dp

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Left Hero Column: New Project + Quick Tools
                    LazyColumn(
                        modifier = Modifier.weight(0.40f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            NewProjectHeroCard(onClick = onNewProjectClick)
                        }
                        item {
                            Text(
                                "STUDIO TOOLS",
                                color = c.textMuted,
                                style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                quickActions.chunked(2).forEach { rowItems ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        rowItems.forEach { action ->
                                            QuickActionCard(action = action, modifier = Modifier.weight(1f))
                                        }
                                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Right Column: Recent Projects Library
                    Column(
                        modifier = Modifier.weight(0.60f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LibraryToolbar(
                            count = filteredProjects.size,
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            sortMode = sortMode,
                            showSortMenu = showSortMenu,
                            onShowSortMenu = { showSortMenu = it },
                            onSelectSort = { sortMode = it; showSortMenu = false },
                            isGridView = isGridView,
                            onToggleView = { isGridView = !isGridView },
                        )
                        ProjectsContentArea(
                            isLoaded = state.isLoaded,
                            isOpening = state.isOpeningProject,
                            projects = filteredProjects,
                            isGridView = isGridView,
                            gridCols = 2,
                            hasActiveSearch = searchQuery.isNotBlank(),
                            onNewProject = onNewProjectClick,
                            onOpen = onOpenProject,
                            onRename = { renameTarget = it },
                            onDuplicate = { onDuplicateProject(it.id) },
                            onDelete = { deleteTarget = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                // Portrait Mobile Layout
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (isGridView) 2 else 1),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        NewProjectHeroCard(onClick = onNewProjectClick)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "QUICK ACCESS",
                                color = c.textMuted,
                                style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                quickActions.forEach { action ->
                                    QuickActionPill(action = action)
                                }
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LibraryToolbar(
                            count = filteredProjects.size,
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            sortMode = sortMode,
                            showSortMenu = showSortMenu,
                            onShowSortMenu = { showSortMenu = it },
                            onSelectSort = { sortMode = it; showSortMenu = false },
                            isGridView = isGridView,
                            onToggleView = { isGridView = !isGridView },
                        )
                    }

                    when {
                        !state.isLoaded || state.isOpeningProject -> {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = c.playhead, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                        filteredProjects.isEmpty() -> {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                EmptyLibraryCard(
                                    hasSearch = searchQuery.isNotBlank(),
                                    onNewProject = onNewProjectClick,
                                )
                            }
                        }
                        else -> {
                            items(filteredProjects, key = { it.id }) { proj ->
                                if (isGridView) {
                                    ProjectGridCard(
                                        project = proj,
                                        onOpen = { onOpenProject(proj.id) },
                                        onRename = { renameTarget = proj },
                                        onDuplicate = { onDuplicateProject(proj.id) },
                                        onDelete = { deleteTarget = proj },
                                    )
                                } else {
                                    ProjectListRow(
                                        project = proj,
                                        onOpen = { onOpenProject(proj.id) },
                                        onRename = { renameTarget = proj },
                                        onDuplicate = { onDuplicateProject(proj.id) },
                                        onDelete = { deleteTarget = proj },
                                    )
                                }
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    // ── DIALOGS ───────────────────────────────────────────────────────
    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = c.elevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.nx_brand_logo),
                        contentDescription = "NX logo",
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Text("Local Studio Profile", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Account Mode: Offline Local Workstation", color = c.textPrimary, fontSize = 12.sp)
                    Text("Cloud sign-in is not enabled in this build. All projects and backups are stored privately inside app storage.", color = c.textSecondary, fontSize = 11.sp)
                    Text("Projects Saved: ${state.recentProjects.size}", color = c.playhead, style = MonoTextStyles.micro)
                }
            },
            confirmButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Close", color = c.playhead) } },
        )
    }

    if (showNotificationsDialog) {
        val recoveryProjects = state.recentProjects.filter { it.hasRecoverySnapshot }
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            containerColor = c.elevated,
            title = { Text("Notifications", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (recoveryProjects.isNotEmpty()) {
                        Text("${recoveryProjects.size} project(s) have unsaved recovery snapshots:", color = c.audio, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        recoveryProjects.forEach { rp ->
                            Text("• ${rp.name}", color = c.textSecondary, fontSize = 11.sp)
                        }
                    } else {
                        Text("All saved projects are clean and up to date.", color = c.textSecondary, fontSize = 12.sp)
                    }
                    Text("Offline Engines: Editing, Node Compositor, Keying, ML Kit Person Segmentation, Tracking, Particle/Fluid/Physics FX, 3D Import, Color Grading & MediaCodec MP4 Export.", color = c.textMuted, fontSize = 10.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showNotificationsDialog = false }) { Text("OK", color = c.playhead) } },
        )
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = c.elevated,
            title = { Text("App Settings", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(c.control).clickable { onToggleAutosave() }.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Autosave Recovery", color = c.textPrimary, fontSize = 12.sp)
                        Text(if (state.workspacePrefs.autosaveEnabled) "ON" else "OFF", color = if (state.workspacePrefs.autosaveEnabled) c.live else c.textMuted, style = MonoTextStyles.micro)
                    }
                    Text("GPU Renderer: ${state.gpuCapabilities.rendererName}", color = c.textSecondary, fontSize = 11.sp)
                    Text("GL: ${state.gpuCapabilities.glVersion}", color = c.textMuted, style = MonoTextStyles.micro)
                    Text("Max Texture: ${state.gpuCapabilities.maxTextureSize}px • H.264: ${if (state.gpuCapabilities.supportsH264Encode) "YES" else "NO"} • H.265: ${if (state.gpuCapabilities.supportsH265Encode) "YES" else "NO"}", color = c.textMuted, style = MonoTextStyles.micro)
                    Text("Storage: Internal App Folder (NexoraProjects/)", color = c.textMuted, fontSize = 10.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showSettingsDialog = false }) { Text("Done", color = c.playhead) } },
        )
    }

    unavailableToolTitle?.let { tool ->
        AlertDialog(
            onDismissRequest = { unavailableToolTitle = null },
            containerColor = c.elevated,
            title = { Text("$tool — Unavailable", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    when (tool) {
                        "AI Generator" -> "Generative AI image/video synthesis is not configured in this build because no cloud or local generation model endpoint is bundled. Existing on-device ML Kit person segmentation is available inside the VFX Inspector."
                        else -> "Automatic speech-to-text caption generation is not yet implemented in this build. You can add manual text/title layers inside the Video Editing workspace."
                    },
                    color = c.textSecondary,
                    fontSize = 12.sp,
                )
            },
            confirmButton = { TextButton(onClick = { unavailableToolTitle = null }) { Text("OK", color = c.playhead) } },
        )
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = c.elevated,
            title = { Text("Rename Project", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Project name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.playhead,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        onRenameProject(target.id, text.trim())
                        renameTarget = null
                    },
                ) { Text("Save", color = c.playhead) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = c.elevated,
            title = { Text("Delete Project?", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text("Permanently remove '${target.name}' and its local cache/exports from device storage?", color = c.textSecondary, fontSize = 12.sp)
            },
            confirmButton = {
                TextButton(onClick = { onDeleteProject(target.id); deleteTarget = null }) {
                    Text("Delete", color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }
}

@Composable
private fun HomeTopHeader(
    recoveryCount: Int,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
) {
    val c = StudioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Color(0xFF0E1014))
            .border(width = 0.5.dp, color = c.border)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Image(
                painter = painterResource(id = R.drawable.nx_brand_logo),
                contentDescription = "NX logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .testTag("home_nx_logo"),
            )
            Column {
                Text(
                    "NEXORA",
                    color = c.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    maxLines = 1,
                )
                Text(
                    "VFX STUDIO",
                    color = c.playhead,
                    style = MonoTextStyles.micro.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onNotifications, modifier = Modifier.testTag("header_notifications_btn")) {
                Box {
                    Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = c.textSecondary, modifier = Modifier.size(21.dp))
                    if (recoveryCount > 0) {
                        Box(Modifier.size(8.dp).align(Alignment.TopEnd).background(c.audio, CircleShape))
                    }
                }
            }
            IconButton(onClick = onSettings, modifier = Modifier.testTag("header_settings_btn")) {
                Icon(Icons.Default.Settings, contentDescription = "App settings", tint = c.textSecondary, modifier = Modifier.size(21.dp))
            }
            IconButton(onClick = onProfile, modifier = Modifier.testTag("header_profile_btn")) {
                Icon(Icons.Default.AccountCircle, contentDescription = "Profile and account", tint = c.textPrimary, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun NewProjectHeroCard(onClick: () -> Unit) {
    val c = StudioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0A2A3B), Color(0xFF141B26), Color(0xFF1B1930))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(c.playhead.copy(alpha = 0.85f), Color(0xFF38BDF8).copy(alpha = 0.35f))),
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(18.dp)
            .testTag("home_new_project_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF00C8F0), Color(0xFF2563EB)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create new project", tint = Color.Black, modifier = Modifier.size(30.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("New Project", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Video Editing • VFX Compositing • 3D CGI • Film • Image",
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickActionPill(action: QuickToolAction) {
    val c = StudioTheme.colors
    Column(
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.panel)
            .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
            .clickable(onClick = action.onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag("quick_action_${action.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(action.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(action.icon, contentDescription = action.label, tint = action.accent, modifier = Modifier.size(19.dp))
        }
        Text(action.label, color = c.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickActionCard(action: QuickToolAction, modifier: Modifier = Modifier) {
    val c = StudioTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(c.panel)
            .border(0.75.dp, c.border, RoundedCornerShape(8.dp))
            .clickable(onClick = action.onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp)
            .testTag("quick_action_${action.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(action.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(action.icon, contentDescription = action.label, tint = action.accent, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(action.label, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(action.subtitle, color = c.textMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LibraryToolbar(
    count: Int,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    sortMode: ProjectSortMode,
    showSortMenu: Boolean,
    onShowSortMenu: (Boolean) -> Unit,
    onSelectSort: (ProjectSortMode) -> Unit,
    isGridView: Boolean,
    onToggleView: () -> Unit,
) {
    val c = StudioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "RECENT PROJECTS ($count)",
                color = c.textSecondary,
                style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(onClick = { onShowSortMenu(true) }, modifier = Modifier.testTag("library_sort_btn")) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort projects", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { onShowSortMenu(false) }, modifier = Modifier.background(c.elevated)) {
                        ProjectSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        mode.label,
                                        color = if (sortMode == mode) c.playhead else c.textPrimary,
                                        fontSize = 12.sp,
                                    )
                                },
                                onClick = { onSelectSort(mode) },
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleView, modifier = Modifier.testTag("library_view_toggle_btn")) {
                    Icon(
                        if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.panel)
                .border(0.75.dp, c.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(16.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text("Search projects...", color = c.textMuted, fontSize = 12.sp)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    textStyle = TextStyle(color = c.textPrimary, fontSize = 12.sp),
                    cursorBrush = SolidColor(c.playhead),
                    modifier = Modifier.fillMaxWidth().testTag("library_search_input"),
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = c.textMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ProjectsContentArea(
    isLoaded: Boolean,
    isOpening: Boolean,
    projects: List<ProjectSummary>,
    isGridView: Boolean,
    gridCols: Int,
    hasActiveSearch: Boolean,
    onNewProject: () -> Unit,
    onOpen: (String) -> Unit,
    onRename: (ProjectSummary) -> Unit,
    onDuplicate: (ProjectSummary) -> Unit,
    onDelete: (ProjectSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    when {
        !isLoaded || isOpening -> Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.playhead, modifier = Modifier.size(28.dp))
        }
        projects.isEmpty() -> Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            EmptyLibraryCard(hasSearch = hasActiveSearch, onNewProject = onNewProject)
        }
        isGridView -> LazyVerticalGrid(
            columns = GridCells.Fixed(gridCols),
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(projects, key = { it.id }) { proj ->
                ProjectGridCard(proj, { onOpen(proj.id) }, { onRename(proj) }, { onDuplicate(proj) }, { onDelete(proj) })
            }
        }
        else -> LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(projects, key = { it.id }) { proj ->
                ProjectListRow(proj, { onOpen(proj.id) }, { onRename(proj) }, { onDuplicate(proj) }, { onDelete(proj) })
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(hasSearch: Boolean, onNewProject: () -> Unit) {
    val c = StudioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.panel)
            .border(0.75.dp, c.border, RoundedCornerShape(12.dp))
            .padding(24.dp)
            .testTag("empty_library_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(36.dp))
        Text(
            if (hasSearch) "No matching projects" else "Your library is empty",
            color = c.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (hasSearch) "Try a different search term." else "Create a new Video, VFX, 3D CGI, Film, or Image project to begin editing.",
            color = c.textSecondary,
            fontSize = 11.sp,
        )
        if (!hasSearch) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.playhead)
                    .clickable(onClick = onNewProject)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("empty_library_new_project_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Text("New Project", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProjectThumbnailBox(project: ProjectSummary, modifier: Modifier = Modifier) {
    val c = StudioTheme.colors
    val thumbBmp = remember(project.thumbnailPath) {
        project.thumbnailPath?.let { p ->
            runCatching { File(p).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) } }.getOrNull()
        }
    }
    val accent = Color(project.projectType.accentHex)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF0E1117), accent.copy(alpha = 0.22f)))
            )
            .border(0.5.dp, c.border, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbBmp != null) {
            Image(
                bitmap = thumbBmp.asImageBitmap(),
                contentDescription = "${project.name} thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(project.aspectRatio, color = accent, style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold))
                Text("${project.width}×${project.height}", color = c.textMuted, fontSize = 9.sp)
            }
        }
        // Corner type badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(project.projectType.shortLabel.uppercase(), color = accent, style = MonoTextStyles.micro.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold))
        }
        if (project.durationMs > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(TimecodeUtil.formatShort(project.durationMs), color = Color.White, style = MonoTextStyles.micro.copy(fontSize = 8.sp))
            }
        }
    }
}

@Composable
private fun ProjectGridCard(
    project: ProjectSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = StudioTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.updatedAtMs) { SimpleDateFormat("MMM d", Locale.US).format(Date(project.updatedAtMs)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.panel)
            .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(8.dp)
            .testTag("project_card_${project.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ProjectThumbnailBox(project, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(project.name, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$dateStr • ${ProjectRepository.formatFileSize(project.fileSizeBytes)}",
                    color = c.textMuted,
                    style = MonoTextStyles.micro,
                    maxLines = 1,
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Project options", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                }
                ProjectOverflowMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onOpen = onOpen,
                    onRename = onRename,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun ProjectListRow(
    project: ProjectSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = StudioTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.updatedAtMs) { SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(project.updatedAtMs)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.panel)
            .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(8.dp)
            .testTag("project_row_${project.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProjectThumbnailBox(project, modifier = Modifier.width(86.dp).height(54.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(project.name, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${project.width}×${project.height} • ${project.fps}fps • ${ProjectRepository.formatFileSize(project.fileSizeBytes)}",
                color = c.textSecondary,
                style = MonoTextStyles.micro,
                maxLines = 1,
            )
            Text(
                "Modified $dateStr" + if (project.hasRecoverySnapshot) " • Recovery ready" else "",
                color = if (project.hasRecoverySnapshot) c.audio else c.textMuted,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Project options", tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
            ProjectOverflowMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                onOpen = onOpen,
                onRename = onRename,
                onDuplicate = onDuplicate,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun ProjectOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = StudioTheme.colors
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.background(c.elevated)) {
        DropdownMenuItem(
            text = { Text("Open", color = c.textPrimary, fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.FolderOpen, null, tint = c.playhead, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onOpen() },
        )
        DropdownMenuItem(
            text = { Text("Rename", color = c.textPrimary, fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null, tint = c.textSecondary, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onRename() },
        )
        DropdownMenuItem(
            text = { Text("Duplicate", color = c.textPrimary, fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.ContentCopy, null, tint = c.textSecondary, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onDuplicate() },
        )
        DropdownMenuItem(
            text = { Text("Delete", color = c.danger, fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.danger, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onDelete() },
        )
    }
}
