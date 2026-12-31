package com.example.ui.home

import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AspectRatioPreset
import com.example.core.ProjectType
import com.example.core.ResolutionPreset
import com.example.core.WorkspaceMode
import com.example.data.ProjectRepository
import com.example.ui.StudioUiState
import com.example.ui.components.StudioActionChip
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun CreateProjectScreen(
    state: StudioUiState,
    initialType: ProjectType,
    initialWorkspaceOverride: WorkspaceMode?,
    initialAspect: AspectRatioPreset? = null,
    initialResolution: ResolutionPreset? = null,
    initialFps: Int? = null,
    onCreate: (
        name: String,
        type: ProjectType,
        ratio: AspectRatioPreset,
        width: Int,
        height: Int,
        fps: Int,
        bgColorHex: Long,
        workspaceOverride: WorkspaceMode?,
    ) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val context = LocalContext.current
    BackHandler(onBack = onCancel)

    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var projectName by remember(initialType) {
        val count = state.recentProjects.size + 1
        mutableStateOf("${initialType.shortLabel} Project $count")
    }
    var ratio by remember(initialAspect, initialType) { mutableStateOf(initialAspect ?: initialType.defaultAspect) }
    var resolution by remember(initialResolution) { mutableStateOf(initialResolution ?: ResolutionPreset.FHD_1080) }
    var fps by remember(initialFps, initialType) { mutableIntStateOf(initialFps ?: initialType.defaultFps) }
    var bgHex by remember { mutableStateOf(0xFF0E1014L) }

    val (computedW, computedH) = remember(ratio, resolution) {
        ProjectRepository.computeDimensions(ratio, resolution)
    }

    val freeSpaceLabel = remember {
        runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            val freeMb = (stat.availableBytes / (1024L * 1024L))
            if (freeMb >= 1024) "%.1f GB free".format(freeMb / 1024.0) else "$freeMb MB free"
        }.getOrDefault("Internal app storage")
    }

    val duplicateName = state.recentProjects.any { it.name.equals(projectName.trim(), ignoreCase = true) }
    val supports4K = state.gpuCapabilities.maxTextureSize >= 3840

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.base)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("create_project_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(c.panel)
                .border(0.5.dp, c.border)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel, modifier = Modifier.testTag("create_project_back_btn")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library", tint = c.textPrimary)
            }
            Text("Create New Project", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Step 1: Project Type Selection
            Text(
                "1. PROJECT TYPE",
                color = c.textSecondary,
                style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjectType.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { pt ->
                            val isSel = selectedType == pt
                            val accent = Color(pt.accentHex)
                            val icon = when (pt) {
                                ProjectType.VIDEO_EDIT -> Icons.Default.MovieCreation
                                ProjectType.VFX_COMPOSITING -> Icons.Default.Layers
                                ProjectType.CGI_3D -> Icons.Default.ViewInAr
                                ProjectType.FILM_CINEMATIC -> Icons.Default.Movie
                                ProjectType.IMAGE_EDIT -> Icons.Default.Image
                                ProjectType.CUSTOM -> Icons.Default.Tune
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) accent.copy(alpha = 0.14f) else c.panel)
                                    .border(
                                        width = if (isSel) 1.25.dp else 0.75.dp,
                                        color = if (isSel) accent else c.border,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        selectedType = pt
                                        ratio = pt.defaultAspect
                                        fps = pt.defaultFps
                                    }
                                    .padding(10.dp)
                                    .testTag("project_type_${pt.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pt.shortLabel, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(pt.subtitle, color = c.textMuted, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Project Configuration
            Text(
                "2. CONFIGURATION",
                color = c.textSecondary,
                style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            )

            OutlinedTextField(
                value = projectName,
                onValueChange = { projectName = it },
                label = { Text("Project Name") },
                singleLine = true,
                isError = projectName.isBlank(),
                supportingText = if (duplicateName) {
                    { Text("A project with this name already exists.", color = c.audio, fontSize = 10.sp) }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.playhead,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.textPrimary,
                    unfocusedTextColor = c.textPrimary,
                ),
                modifier = Modifier.fillMaxWidth().testTag("create_project_name_input"),
            )

            // Aspect Ratio + live miniature preview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.panel)
                    .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        Text("Aspect Ratio", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AspectRatioPreset.entries.forEach { preset ->
                                StudioActionChip(
                                    text = preset.label,
                                    selected = ratio == preset,
                                    onClick = { ratio = preset },
                                    accentColor = c.playhead,
                                    testTag = "ratio_${preset.label.replace(":", "x")}",
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.size(64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (ratio.ratioWidth >= ratio.ratioHeight) 1f else (ratio.ratioWidth / ratio.ratioHeight))
                                .aspectRatio(ratio.ratioWidth / ratio.ratioHeight)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(bgHex.toInt()))
                                .border(1.dp, c.playhead, RoundedCornerShape(3.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(ratio.label, color = if (bgHex == 0xFFFFFFFFL) Color.Black else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Resolution
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Resolution", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("${computedW}×${computedH} px", color = c.playhead, style = MonoTextStyles.micro)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ResolutionPreset.entries.forEach { res ->
                            StudioActionChip(
                                text = res.label,
                                selected = resolution == res,
                                onClick = { resolution = res },
                                accentColor = c.playhead,
                                modifier = Modifier.weight(1f),
                                testTag = "res_${res.name.lowercase()}",
                            )
                        }
                    }
                    if (resolution == ResolutionPreset.UHD_4K && !supports4K) {
                        Text("Note: Device GL texture probe is below 4K; preview/export will safely downscale when needed.", color = c.audio, fontSize = 10.sp)
                    }
                }

                // Frame Rate
                if (selectedType != ProjectType.IMAGE_EDIT) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Frame Rate", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(24, 25, 30, 60).forEach { f ->
                                StudioActionChip(
                                    text = "$f FPS",
                                    selected = fps == f,
                                    onClick = { fps = f },
                                    accentColor = c.playhead,
                                    modifier = Modifier.weight(1f),
                                    testTag = "fps_$f",
                                )
                            }
                        }
                    }
                }

                // Background / Canvas Color
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Canvas Background", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val swatches = listOf(
                            0xFF0E1014L to "Obsidian",
                            0xFF000000L to "Black",
                            0xFF1F242DL to "Slate",
                            0xFF4B5563L to "Gray",
                            0xFFFFFFFFL to "White",
                            0xFF00B140L to "Green",
                        )
                        swatches.forEach { (hex, label) ->
                            val isSel = bgHex == hex
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex.toInt()))
                                    .border(if (isSel) 2.dp else 1.dp, if (isSel) c.playhead else c.border, CircleShape)
                                    .clickable { bgHex = hex },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSel) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = label,
                                        tint = if (hex == 0xFFFFFFFFL) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Storage Location
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Storage Location", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Internal App Storage / NexoraProjects/ ($freeSpaceLabel)", color = c.textMuted, style = MonoTextStyles.micro)
                }
            }
        }

        // Bottom Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.panel)
                .border(0.5.dp, c.border)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp).testTag("create_project_cancel_btn"),
            ) {
                Text("Cancel", color = c.textSecondary)
            }
            Button(
                enabled = projectName.isNotBlank() && !state.isCreatingProject,
                onClick = {
                    onCreate(
                        projectName.trim(),
                        selectedType,
                        ratio,
                        computedW,
                        computedH,
                        fps,
                        bgHex,
                        initialWorkspaceOverride,
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.playhead, contentColor = Color.Black),
                modifier = Modifier.weight(1.4f).height(48.dp).testTag("create_project_confirm_btn"),
            ) {
                if (state.isCreatingProject) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Create Project", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
