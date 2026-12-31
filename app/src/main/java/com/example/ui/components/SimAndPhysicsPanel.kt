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
import com.example.core.DestructionSimModel
import com.example.core.EnvironmentFxModel
import com.example.core.FluidSimModel
import com.example.core.RigidBodyModel
import com.example.core.RigidShapeType
import com.example.core.SimQualityPreset
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun SimAndPhysicsPanel(
    state: StudioUiState,
    onUpdateFluid: ((FluidSimModel) -> FluidSimModel) -> Unit,
    onAddRigidBody: (RigidShapeType) -> Unit,
    onSelectRigidBody: (String) -> Unit,
    onDeleteRigidBody: (String) -> Unit,
    onUpdateRigidBody: (String, (RigidBodyModel) -> RigidBodyModel) -> Unit,
    onUpdateDestruction: ((DestructionSimModel) -> DestructionSimModel) -> Unit,
    onUpdateEnvironment: ((EnvironmentFxModel) -> EnvironmentFxModel) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val fluid = state.project.fluidSim
    val bodies = state.project.rigidBodies
    val selectedBody = bodies.firstOrNull { it.id == state.selectedRigidBodyId } ?: bodies.firstOrNull()
    val dest = state.project.destruction
    val env = state.project.environmentFx

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(title = "Sim & Physics (31–35)", accentColor = Color(0xFF0EA5E9)) {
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
            // ── STEP 31: FLUID ─────────────────────────────────────────
            SimSectionCard(title = "FLUID SIMULATION", accent = Color(0xFF0EA5E9)) {
                StudioActionChip(
                    text = if (fluid.enabled) "Fluid: ACTIVE" else "Fluid: OFF",
                    selected = fluid.enabled,
                    onClick = { onUpdateFluid { it.copy(enabled = !it.enabled) } },
                    accentColor = Color(0xFF0EA5E9),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_fluid_sim",
                )
                if (fluid.enabled) {
                    TrackSliderRow("Viscosity", fluid.viscosity, 0.02f..0.95f) { v -> onUpdateFluid { it.copy(viscosity = v) } }
                    TrackSliderRow("Density", fluid.density, 0.2f..2.0f) { v -> onUpdateFluid { it.copy(density = v) } }
                    TrackSliderRow("Gravity", fluid.gravity, 0.1f..2.0f) { v -> onUpdateFluid { it.copy(gravity = v) } }
                    TrackSliderRow("Flow X", fluid.flowX, -1f..1f) { v -> onUpdateFluid { it.copy(flowX = v) } }
                    TrackSliderRow("Splash", fluid.splashStrength, 0f..1.5f) { v -> onUpdateFluid { it.copy(splashStrength = v) } }
                    TrackSliderRow("Wave Speed", fluid.waveSpeed, 0.1f..1.5f) { v -> onUpdateFluid { it.copy(waveSpeed = v) } }
                    TrackSliderRow("Surface Y", fluid.surfaceY, 0.25f..0.92f) { v -> onUpdateFluid { it.copy(surfaceY = v) } }
                    TrackSliderRow("Opacity", fluid.opacity, 0.15f..1f) { v -> onUpdateFluid { it.copy(opacity = v) } }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        SimQualityPreset.entries.forEach { q ->
                            StudioActionChip(
                                text = q.label,
                                selected = fluid.resolutionPreset == q,
                                onClick = { onUpdateFluid { it.copy(resolutionPreset = q) } },
                                accentColor = Color(0xFF0EA5E9),
                            )
                        }
                    }
                    Text("1D shallow-water heightfield waves & splash (mobile-optimized; not 3D FLIP/PIC CFD).", color = c.textMuted, fontSize = 9.sp)
                }
            }

            // ── STEP 32: RIGID BODY PHYSICS ────────────────────────────
            SimSectionCard(title = "RIGID BODY PHYSICS", accent = Color(0xFFF59E0B)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioActionChip(
                        text = "+ Box",
                        selected = false,
                        onClick = { onAddRigidBody(RigidShapeType.BOX) },
                        accentColor = Color(0xFFF59E0B),
                        testTag = "add_rigid_box",
                    )
                    StudioActionChip(
                        text = "+ Sphere",
                        selected = false,
                        onClick = { onAddRigidBody(RigidShapeType.SPHERE) },
                        accentColor = Color(0xFFF59E0B),
                        testTag = "add_rigid_sphere",
                    )
                }
                if (bodies.isEmpty()) {
                    Text("No rigid bodies. Add a box or sphere to simulate gravity, bounce & pairwise collisions.", color = c.textMuted, fontSize = 9.sp)
                } else {
                    bodies.forEach { b ->
                        val isSel = b.id == selectedBody?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isSel) c.playheadDim else c.control)
                                .border(0.75.dp, if (isSel) Color(0xFFF59E0B) else c.border, RoundedCornerShape(2.dp))
                                .clickable { onSelectRigidBody(b.id) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${b.name} (${b.shape.label})", color = c.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                            StudioIconButton(
                                icon = Icons.Default.Delete,
                                contentDescription = "Delete rigid body",
                                onClick = { onDeleteRigidBody(b.id) },
                                tintOverride = c.danger,
                            )
                        }
                    }
                    selectedBody?.let { sb ->
                        val id = sb.id
                        TrackSliderRow("Mass", sb.mass, 0.2f..10f) { v -> onUpdateRigidBody(id) { it.copy(mass = v) } }
                        TrackSliderRow("Gravity", sb.gravity, 0f..2.5f) { v -> onUpdateRigidBody(id) { it.copy(gravity = v) } }
                        TrackSliderRow("Bounce", sb.restitution, 0f..0.95f) { v -> onUpdateRigidBody(id) { it.copy(restitution = v) } }
                        TrackSliderRow("Friction", sb.friction, 0f..0.9f) { v -> onUpdateRigidBody(id) { it.copy(friction = v) } }
                        TrackSliderRow("Start X", sb.startX, 0.08f..0.92f) { v -> onUpdateRigidBody(id) { it.copy(startX = v) } }
                        TrackSliderRow("Start Y", sb.startY, 0.08f..0.8f) { v -> onUpdateRigidBody(id) { it.copy(startY = v) } }
                        TrackSliderRow("Vel X", sb.velX, -0.8f..0.8f) { v -> onUpdateRigidBody(id) { it.copy(velX = v) } }
                        TrackSliderRow("Size", sb.sizeNorm, 0.03f..0.18f) { v -> onUpdateRigidBody(id) { it.copy(sizeNorm = v) } }
                    }
                }
            }

            // ── STEPS 33–34: DESTRUCTION & DEBRIS ──────────────────────
            SimSectionCard(title = "DESTRUCTION & DEBRIS", accent = Color(0xFFFB7185)) {
                StudioActionChip(
                    text = if (dest.enabled) "Destruction: ACTIVE" else "Destruction: OFF",
                    selected = dest.enabled,
                    onClick = { onUpdateDestruction { it.copy(enabled = !it.enabled) } },
                    accentColor = Color(0xFFFB7185),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_destruction_sim",
                )
                if (dest.enabled) {
                    TrackSliderRow("Trigger ms", dest.triggerTimeMs.toFloat(), 0f..5000f) { v -> onUpdateDestruction { it.copy(triggerTimeMs = v.toLong()) } }
                    TrackSliderRow("Strength", dest.strength, 0.1f..1f) { v -> onUpdateDestruction { it.copy(strength = v) } }
                    TrackSliderRow("Impulse", dest.explosionImpulse, 0.1f..1.5f) { v -> onUpdateDestruction { it.copy(explosionImpulse = v) } }
                    TrackSliderRow("Shards", dest.fragmentCount.toFloat(), 4f..48f) { v -> onUpdateDestruction { it.copy(fragmentCount = v.toInt()) } }
                    TrackSliderRow("Dust", dest.dustAmount, 0f..1f) { v -> onUpdateDestruction { it.copy(dustAmount = v) } }
                    TrackSliderRow("Debris Scale", dest.debrisSizeScale, 0.4f..2.0f) { v -> onUpdateDestruction { it.copy(debrisSizeScale = v) } }
                    TrackSliderRow("Lifetime (s)", dest.lifetimeSec, 0.6f..6.0f) { v -> onUpdateDestruction { it.copy(lifetimeSec = v) } }
                    Text("Grid/polygon shard impulse & bounce (not Voronoi 3D mesh slicing).", color = c.textMuted, fontSize = 9.sp)
                }
            }

            // ── STEP 35: PROCEDURAL ENVIRONMENT FX ─────────────────────
            SimSectionCard(title = "ENVIRONMENT FX", accent = Color(0xFF94A3B8)) {
                StudioActionChip(
                    text = if (env.enabled) "Atmosphere: ACTIVE" else "Atmosphere: OFF",
                    selected = env.enabled,
                    onClick = { onUpdateEnvironment { it.copy(enabled = !it.enabled) } },
                    accentColor = Color(0xFF94A3B8),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_env_fx",
                )
                if (env.enabled) {
                    TrackSliderRow("Fog Density", env.fogDensity, 0f..1f) { v -> onUpdateEnvironment { it.copy(fogDensity = v) } }
                    TrackSliderRow("Haze", env.hazeAmount, 0f..1f) { v -> onUpdateEnvironment { it.copy(hazeAmount = v) } }
                    TrackSliderRow("Clouds", env.cloudDensity, 0f..1f) { v -> onUpdateEnvironment { it.copy(cloudDensity = v) } }
                    TrackSliderRow("Cloud Speed", env.cloudSpeed, 0f..1f) { v -> onUpdateEnvironment { it.copy(cloudSpeed = v) } }
                    TrackSliderRow("Dust Motes", env.dustCount.toFloat(), 0f..100f) { v -> onUpdateEnvironment { it.copy(dustCount = v.toInt()) } }
                    TrackSliderRow("Wind X", env.windX, -1f..1f) { v -> onUpdateEnvironment { it.copy(windX = v) } }
                }
            }
        }
    }
}

@Composable
internal fun SimSectionCard(
    title: String,
    accent: Color,
    content: @Composable () -> Unit,
) {
    val c = StudioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(3.dp))
            .background(c.base)
            .border(0.75.dp, c.border, RoundedCornerShape(3.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(title, color = accent, style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold))
        content()
    }
}
