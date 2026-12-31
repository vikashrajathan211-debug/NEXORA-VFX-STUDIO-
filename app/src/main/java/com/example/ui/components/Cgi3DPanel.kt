package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LightType
import com.example.core.PerformanceMode
import com.example.core.SceneLightModel
import com.example.core.VirtualCameraModel
import com.example.engine.Mesh3DAndPolyforgeEngine
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun Cgi3DPanel(
    state: StudioUiState,
    onImport3DFile: () -> Unit,
    onExportPolyforgeManifest: () -> Unit,
    onImportPolyforgeManifest: () -> Unit,
    onUpdateCamera: ((VirtualCameraModel) -> VirtualCameraModel) -> Unit,
    onSaveCameraKeyframe: () -> Unit,
    onClearCameraKeyframes: () -> Unit,
    onAddLight: (LightType) -> Unit,
    onSelectLight: (String) -> Unit,
    onDeleteLight: (String) -> Unit,
    onUpdateLight: (String, (SceneLightModel) -> SceneLightModel) -> Unit,
    onSetPerformanceMode: (PerformanceMode) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val cam = state.project.virtualCamera
    val lights = state.project.sceneLights
    val selectedLight = lights.firstOrNull { it.id == state.selectedLightId } ?: lights.firstOrNull()
    val models = state.project.imported3DMetas
    val fov = Mesh3DAndPolyforgeEngine.focalToFovDeg(cam.focalMm, cam.sensorWidthMm)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(title = "3D / CGI & Polyforge (36–40)", accentColor = Color(0xFF38BDF8)) {
            StudioIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Collapse panel",
                onClick = onCollapse,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── STEP 36: POLYFORGE 3D EXCHANGE ─────────────────────────
            SimSectionCard(title = "POLYFORGE 3D CONNECTOR", accent = Color(0xFF38BDF8)) {
                Text("Schema: polyforge.exchange.v1 • Status: Local SAF JSON Bridge (direct IPC requires companion app).", color = c.textMuted, fontSize = 9.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioActionChip(
                        text = "Export Manifest",
                        selected = false,
                        onClick = onExportPolyforgeManifest,
                        accentColor = Color(0xFF38BDF8),
                        modifier = Modifier.weight(1f),
                        testTag = "polyforge_export_btn",
                    )
                    StudioActionChip(
                        text = "Import Manifest",
                        selected = false,
                        onClick = onImportPolyforgeManifest,
                        accentColor = Color(0xFF38BDF8),
                        modifier = Modifier.weight(1f),
                        testTag = "polyforge_import_btn",
                    )
                }
            }

            // ── STEP 37: 3D MODEL IMPORTER ─────────────────────────────
            SimSectionCard(title = "3D ASSETS (OBJ/MTL/STL/GLTF/GLB)", accent = Color(0xFF2DD4BF)) {
                StudioActionChip(
                    text = "+ Import & Parse 3D File (SAF)",
                    selected = true,
                    onClick = onImport3DFile,
                    accentColor = Color(0xFF2DD4BF),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "import_3d_asset_btn",
                )
                if (models.isEmpty()) {
                    Text("No parsed 3D models. FBX is rejected honestly because it requires a proprietary native SDK.", color = c.textMuted, fontSize = 9.sp)
                } else {
                    models.forEach { m ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.control, RoundedCornerShape(2.dp))
                                .border(0.5.dp, if (m.valid) c.border else c.danger, RoundedCornerShape(2.dp))
                                .padding(5.dp),
                        ) {
                            Text("${m.name} [${m.format}]", color = if (m.valid) c.textPrimary else c.danger, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text("Verts: ${m.vertexCount} • Faces: ${m.faceCount} • Mats: ${m.materialCount}", color = c.textMuted, style = MonoTextStyles.micro)
                            m.warning?.let { Text(it, color = c.audio, fontSize = 9.sp) }
                        }
                    }
                }
            }

            // ── STEP 38: VIRTUAL 3D CAMERA ─────────────────────────────
            SimSectionCard(title = "VIRTUAL 3D CAMERA", accent = Color(0xFFA78BFA)) {
                StudioActionChip(
                    text = if (cam.enabled) "CGI Viewport Overlay: ON" else "CGI Viewport Overlay: OFF",
                    selected = cam.enabled,
                    onClick = { onUpdateCamera { it.copy(enabled = !it.enabled) } },
                    accentColor = Color(0xFFA78BFA),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_virtual_cam",
                )
                TrackSliderRow("Focal (mm)", cam.focalMm, 12f..150f) { v -> onUpdateCamera { it.copy(focalMm = v) } }
                Text("FOV: ${"%.1f".format(fov)}° • Keyframes: ${cam.keyframes.size}", color = c.textMuted, style = MonoTextStyles.micro)
                TrackSliderRow("Pos X", cam.pos.x, -8f..8f) { v -> onUpdateCamera { it.copy(pos = it.pos.copy(x = v)) } }
                TrackSliderRow("Pos Y", cam.pos.y, -5f..5f) { v -> onUpdateCamera { it.copy(pos = it.pos.copy(y = v)) } }
                TrackSliderRow("Pos Z", cam.pos.z, -12f..2f) { v -> onUpdateCamera { it.copy(pos = it.pos.copy(z = v)) } }
                TrackSliderRow("Pitch (°)", cam.rotDeg.x, -60f..60f) { v -> onUpdateCamera { it.copy(rotDeg = it.rotDeg.copy(x = v)) } }
                TrackSliderRow("Yaw (°)", cam.rotDeg.y, -90f..90f) { v -> onUpdateCamera { it.copy(rotDeg = it.rotDeg.copy(y = v)) } }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioActionChip(text = "+ Keyframe", selected = false, onClick = onSaveCameraKeyframe, accentColor = Color(0xFFA78BFA), modifier = Modifier.weight(1f))
                    StudioActionChip(text = "Clear Keys", selected = false, onClick = onClearCameraKeyframes, modifier = Modifier.weight(1f))
                }
                StudioActionChip(
                    text = if (cam.followCameraSolve) "Linked to Camera Solve: ON" else "Link to Camera Solve",
                    selected = cam.followCameraSolve,
                    onClick = { onUpdateCamera { it.copy(followCameraSolve = !it.followCameraSolve) } },
                    accentColor = c.live,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // ── STEP 39: LIGHTING & SHADOWS ────────────────────────────
            SimSectionCard(title = "LIGHTING & SHADOWS", accent = Color(0xFFFDE047)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    LightType.entries.forEach { lt ->
                        StudioActionChip(
                            text = "+ ${lt.label}",
                            selected = false,
                            onClick = { onAddLight(lt) },
                            accentColor = Color(0xFFFDE047),
                        )
                    }
                }
                lights.forEach { l ->
                    val isSel = l.id == selectedLight?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSel) c.playheadDim else c.control)
                            .border(0.75.dp, if (isSel) Color(0xFFFDE047) else c.border, RoundedCornerShape(2.dp))
                            .clickable { onSelectLight(l.id) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${l.name} (${l.type.label})", color = c.textPrimary, fontSize = 10.sp)
                        StudioIconButton(icon = Icons.Default.Delete, contentDescription = "Delete light", onClick = { onDeleteLight(l.id) }, tintOverride = c.danger)
                    }
                }
                selectedLight?.let { sl ->
                    val id = sl.id
                    TrackSliderRow("Intensity", sl.intensity, 0f..2.5f) { v -> onUpdateLight(id) { it.copy(intensity = v) } }
                    TrackSliderRow("Light X", sl.pos.x, -8f..8f) { v -> onUpdateLight(id) { it.copy(pos = it.pos.copy(x = v)) } }
                    TrackSliderRow("Light Y", sl.pos.y, -8f..4f) { v -> onUpdateLight(id) { it.copy(pos = it.pos.copy(y = v)) } }
                    StudioActionChip(
                        text = if (sl.castShadows) "Cast Shadows: ON" else "Cast Shadows: OFF",
                        selected = sl.castShadows,
                        onClick = { onUpdateLight(id) { it.copy(castShadows = !it.castShadows) } },
                        accentColor = Color(0xFFFDE047),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ── STEP 40: PREVIEW PERFORMANCE MODE ──────────────────────
            SimSectionCard(title = "CGI PREVIEW PERFORMANCE", accent = c.live) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PerformanceMode.entries.forEach { pm ->
                        StudioActionChip(
                            text = pm.label,
                            selected = state.project.performanceMode == pm,
                            onClick = { onSetPerformanceMode(pm) },
                            accentColor = c.live,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text("Real-time preview uses software-projected proxy cubes, ground grid, lighting & shadow ellipse (not Filament/Vulkan PBR).", color = c.textMuted, fontSize = 9.sp)
            }
        }
    }
}
