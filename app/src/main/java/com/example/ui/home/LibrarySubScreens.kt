package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AspectRatioPreset
import com.example.core.ProjectSummary
import com.example.core.ProjectType
import com.example.core.ResolutionPreset
import com.example.core.WorkspaceMode
import com.example.data.ProjectRepository
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

data class StudioTemplateSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: ProjectType,
    val ratio: AspectRatioPreset,
    val resolution: ResolutionPreset,
    val fps: Int,
    val accent: Color,
)

private val BUILT_IN_TEMPLATES = listOf(
    StudioTemplateSpec("yt_16_9", "YouTube Widescreen", "16:9 • 1080p • 30fps • Multi-track video edit", ProjectType.VIDEO_EDIT, AspectRatioPreset.RATIO_16_9, ResolutionPreset.FHD_1080, 30, Color(0xFF38BDF8)),
    StudioTemplateSpec("shorts_9_16", "Vertical Reel / Short", "9:16 • 1080p • 60fps • Fast social cut", ProjectType.VIDEO_EDIT, AspectRatioPreset.RATIO_9_16, ResolutionPreset.FHD_1080, 60, Color(0xFF00C8F0)),
    StudioTemplateSpec("cinema_24", "Cinema 24fps Film", "16:9 • 1080p • 24fps • Color Grade & Lens FX", ProjectType.FILM_CINEMATIC, AspectRatioPreset.RATIO_16_9, ResolutionPreset.FHD_1080, 24, Color(0xFFF59E0B)),
    StudioTemplateSpec("vfx_comp", "VFX Chroma Comp", "16:9 • 1080p • 24fps • Node Graph & Keyer", ProjectType.VFX_COMPOSITING, AspectRatioPreset.RATIO_16_9, ResolutionPreset.FHD_1080, 24, Color(0xFFA78BFA)),
    StudioTemplateSpec("cgi_stage", "3D CGI Stage", "16:9 • 1080p • 24fps • Virtual Camera & Lights", ProjectType.CGI_3D, AspectRatioPreset.RATIO_16_9, ResolutionPreset.FHD_1080, 24, Color(0xFF2DD4BF)),
    StudioTemplateSpec("square_img", "Square Poster / Retouch", "1:1 • 1080p • Layers, Masks & Grading", ProjectType.IMAGE_EDIT, AspectRatioPreset.RATIO_1_1, ResolutionPreset.FHD_1080, 30, Color(0xFFE879F9)),
)

@Composable
private fun SubScreenHeader(title: String, onBack: () -> Unit) {
    val c = StudioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(c.panel)
            .border(0.5.dp, c.border)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back_btn")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
        }
        Text(title, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun AssetLibraryScreen(
    projects: List<ProjectSummary>,
    onOpenProject: (String) -> Unit,
    onCreateProject: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    BackHandler(onBack = onBack)
    val projectsWithAssets = projects.filter { it.assetCount > 0 }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.base)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("asset_library_screen"),
    ) {
        SubScreenHeader("Asset Library", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "Aggregated index of media assets stored inside your local Nexora projects (SAF references). Tap any project to inspect or manage its Media Browser.",
                    color = c.textSecondary,
                    fontSize = 11.sp,
                )
            }
            if (projectsWithAssets.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.panel)
                            .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(32.dp))
                        Text("No imported assets yet", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Open or create a project and import MP4, MOV, PNG, JPG, WAV, or 3D files via Android SAF.", color = c.textMuted, fontSize = 11.sp)
                        TextButton(onClick = onCreateProject) { Text("Create Project", color = c.playhead) }
                    }
                }
            } else {
                items(projectsWithAssets, key = { it.id }) { proj ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.panel)
                            .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
                            .clickable { onOpenProject(proj.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.VideoFile, contentDescription = null, tint = c.playhead, modifier = Modifier.size(26.dp))
                        Column(Modifier.weight(1f)) {
                            Text(proj.name, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${proj.assetCount} asset(s) • ${ProjectRepository.formatFileSize(proj.fileSizeBytes)}", color = c.textSecondary, style = MonoTextStyles.micro)
                        }
                        Text("Open", color = c.playhead, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun TemplatesScreen(
    onSelectTemplate: (StudioTemplateSpec) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.base)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("templates_screen"),
    ) {
        SubScreenHeader("Project Templates", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(BUILT_IN_TEMPLATES, key = { it.id }) { tpl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.panel)
                        .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
                        .clickable { onSelectTemplate(tpl) }
                        .padding(14.dp)
                        .testTag("template_${tpl.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpl.accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tpl.ratio.label, color = tpl.accent, style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tpl.title, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(tpl.subtitle, color = c.textSecondary, fontSize = 11.sp)
                    }
                    Text("Use", color = tpl.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private data class StudioToolEntry(
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val accent: Color,
    val available: Boolean,
    val type: ProjectType? = null,
    val workspace: WorkspaceMode? = null,
)

@Composable
fun AllToolsScreen(
    onLaunchTool: (ProjectType, WorkspaceMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    BackHandler(onBack = onBack)
    var unavailableInfo by remember { mutableStateOf<String?>(null) }

    val tools = remember {
        listOf(
            StudioToolEntry("Video Editor", "Multi-track timeline, split, trim, ripple, audio mix", Icons.Default.MovieCreation, Color(0xFF38BDF8), true, ProjectType.VIDEO_EDIT, WorkspaceMode.EDIT),
            StudioToolEntry("Image Editor", "Single-frame layers, masks, alpha & grading", Icons.Default.Image, Color(0xFFE879F9), true, ProjectType.IMAGE_EDIT, WorkspaceMode.EDIT),
            StudioToolEntry("Node Compositor", "Node graph, blend modes, sockets & undo/redo", Icons.Default.Layers, Color(0xFFA78BFA), true, ProjectType.VFX_COMPOSITING, WorkspaceMode.NODES),
            StudioToolEntry("Motion Tracking", "Point, planar corner-pin, camera solve & object tracking", Icons.Default.TrackChanges, Color(0xFF22C55E), true, ProjectType.VFX_COMPOSITING, WorkspaceMode.TRACKING),
            StudioToolEntry("Particles & FX", "Particles, procedural fire, 2D smoke, rain, snow & arcs", Icons.Default.AutoFixHigh, Color(0xFFF97316), true, ProjectType.VFX_COMPOSITING, WorkspaceMode.PARTICLES),
            StudioToolEntry("Fluid & Physics", "Heightfield fluid, rigid bodies, fracture & environment", Icons.Default.Water, Color(0xFF0EA5E9), true, ProjectType.VFX_COMPOSITING, WorkspaceMode.SIM),
            StudioToolEntry("3D CGI & Polyforge", "OBJ/MTL/STL/GLTF/GLB import, virtual camera & lights", Icons.Default.ViewInAr, Color(0xFF2DD4BF), true, ProjectType.CGI_3D, WorkspaceMode.CGI_3D),
            StudioToolEntry("Color & Lens FX", "Lift/Gamma/Gain, .cube LUT, bloom, DoF & motion blur", Icons.Default.Palette, Color(0xFFF59E0B), true, ProjectType.FILM_CINEMATIC, WorkspaceMode.GRADE),
            StudioToolEntry("Render Queue & MP4", "GPU probe, H.264/H.265 MediaCodec export & backups", Icons.Default.Movie, Color(0xFF00C8F0), true, ProjectType.VIDEO_EDIT, WorkspaceMode.EXPORT),
            StudioToolEntry("AI Generator", "Unavailable — no generative model configured in this build", Icons.Default.AutoAwesome, Color(0xFF667182), false),
            StudioToolEntry("Auto Captions", "Unavailable — speech-to-text captions not yet implemented", Icons.Default.ClosedCaption, Color(0xFF667182), false),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.base)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("all_tools_screen"),
    ) {
        SubScreenHeader("All Studio Tools", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tools) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.panel)
                        .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
                        .clickable {
                            if (item.available && item.type != null && item.workspace != null) {
                                onLaunchTool(item.type, item.workspace)
                            } else {
                                unavailableInfo = item.title
                            }
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(item.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(item.icon, contentDescription = null, tint = item.accent, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = if (item.available) c.textPrimary else c.textMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(item.desc, color = c.textMuted, fontSize = 10.sp, maxLines = 2)
                    }
                    if (!item.available) {
                        Text("N/A", color = c.textMuted, style = MonoTextStyles.micro)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    unavailableInfo?.let { name ->
        AlertDialog(
            onDismissRequest = { unavailableInfo = null },
            containerColor = c.elevated,
            title = { Text("$name — Not Available", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("This capability is not implemented or configured in the current build. No mock screen is shown.", color = c.textSecondary, fontSize = 12.sp) },
            confirmButton = { TextButton(onClick = { unavailableInfo = null }) { Text("OK", color = c.playhead) } },
        )
    }
}
