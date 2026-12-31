package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BlendModeType
import com.example.core.EmitterShape
import com.example.core.ParticleLayerModel
import com.example.core.ParticleSystemKind
import com.example.core.PointTrackModel
import com.example.core.SimQualityPreset
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun ParticleWorkspacePanel(
    state: StudioUiState,
    onAddParticleLayer: (ParticleSystemKind) -> Unit,
    onSelectParticleLayer: (String) -> Unit,
    onDeleteParticleLayer: (String) -> Unit,
    onUpdateParticleLayer: (String, (ParticleLayerModel) -> ParticleLayerModel) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val layers = state.project.particleLayers
    val active = layers.firstOrNull { it.id == state.selectedParticleLayerId } ?: layers.firstOrNull()
    val pointTracks: List<PointTrackModel> = state.project.pointTracks

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(title = "Particle & FX Studio", accentColor = Color(0xFFF97316)) {
            StudioIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Collapse panel",
                onClick = onCollapse,
            )
        }

        // Quick Add Preset Strip (Steps 26–30)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.base)
                .border(0.5.dp, c.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ParticleSystemKind.entries.forEach { kind ->
                StudioActionChip(
                    text = "+ ${kind.label}",
                    selected = false,
                    onClick = { onAddParticleLayer(kind) },
                    accentColor = Color(kind.accentHex),
                    testTag = "add_particle_${kind.name.lowercase()}",
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Layer Stack
            if (layers.isEmpty()) {
                Text(
                    "No FX layers yet. Tap any preset above (+ Particles, + Fire, + Smoke, + Rain, + Snow, + Sparks/Arc). Fire & Smoke use optimized real-time procedural / 2D advection methods.",
                    color = c.textMuted,
                    fontSize = 10.sp,
                )
            } else {
                layers.forEach { layer ->
                    val isSel = layer.id == active?.id
                    val accent = Color(layer.kind.accentHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSel) c.playheadDim else c.control)
                            .border(0.75.dp, if (isSel) accent else c.border, RoundedCornerShape(2.dp))
                            .clickable { onSelectParticleLayer(layer.id) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).background(accent, RoundedCornerShape(1.dp)))
                        Spacer(Modifier.width(5.dp))
                        Column(Modifier.weight(1f)) {
                            Text(layer.name, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("${layer.kind.label} • ${layer.kind.simNote}", color = c.textMuted, style = MonoTextStyles.micro)
                        }
                        StudioIconButton(
                            icon = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle visibility",
                            onClick = { onUpdateParticleLayer(layer.id) { it.copy(visible = !it.visible) } },
                            tintOverride = if (layer.visible) accent else c.textMuted,
                        )
                        StudioIconButton(
                            icon = Icons.Default.Delete,
                            contentDescription = "Delete FX layer",
                            onClick = { onDeleteParticleLayer(layer.id) },
                            tintOverride = c.textMuted,
                        )
                    }
                }
            }

            if (active != null) {
                val id = active.id
                // Emitter & Quality Controls
                Text("EMITTER & QUALITY", color = c.textMuted, style = MonoTextStyles.micro)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    EmitterShape.entries.forEach { sh ->
                        StudioActionChip(
                            text = sh.label,
                            selected = active.emitterShape == sh,
                            onClick = { onUpdateParticleLayer(id) { it.copy(emitterShape = sh) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    SimQualityPreset.entries.forEach { q ->
                        StudioActionChip(
                            text = q.label,
                            selected = active.quality == q,
                            onClick = { onUpdateParticleLayer(id) { it.copy(quality = q) } },
                            accentColor = c.live,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    StudioActionChip(
                        text = "Collide",
                        selected = active.collisionEnabled,
                        onClick = { onUpdateParticleLayer(id) { it.copy(collisionEnabled = !it.collisionEnabled) } },
                        accentColor = c.audio,
                    )
                }

                // Follow a Point Track (Integration requirement)
                if (pointTracks.isNotEmpty()) {
                    Text("Attach Emitter to Track", color = c.textMuted, style = MonoTextStyles.micro)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        StudioActionChip(
                            text = "Free",
                            selected = active.followTrackId == null,
                            onClick = { onUpdateParticleLayer(id) { it.copy(followTrackId = null) } },
                        )
                        pointTracks.forEach { pt ->
                            StudioActionChip(
                                text = pt.name,
                                selected = active.followTrackId == pt.id,
                                onClick = { onUpdateParticleLayer(id) { it.copy(followTrackId = pt.id) } },
                                accentColor = Color(pt.colorHex),
                            )
                        }
                    }
                }

                TrackSliderRow("Particle Count", active.particleCount.toFloat(), 16f..280f) { v ->
                    onUpdateParticleLayer(id) { it.copy(particleCount = v.toInt()) }
                }
                TrackSliderRow("Size (px)", active.sizePx, 1f..42f) { v ->
                    onUpdateParticleLayer(id) { it.copy(sizePx = v) }
                }
                TrackSliderRow("Speed", active.speed, 0.02f..1.6f) { v ->
                    onUpdateParticleLayer(id) { it.copy(speed = v) }
                }
                TrackSliderRow("Direction (deg)", active.directionDeg, -180f..180f) { v ->
                    onUpdateParticleLayer(id) { it.copy(directionDeg = v) }
                }
                TrackSliderRow("Spread (deg)", active.spreadDeg, 0f..360f) { v ->
                    onUpdateParticleLayer(id) { it.copy(spreadDeg = v) }
                }
                TrackSliderRow("Lifetime (s)", active.lifetimeSec, 0.3f..7f) { v ->
                    onUpdateParticleLayer(id) { it.copy(lifetimeSec = v) }
                }
                TrackSliderRow("Gravity Y", active.gravityY, -0.6f..1.0f) { v ->
                    onUpdateParticleLayer(id) { it.copy(gravityY = v) }
                }
                TrackSliderRow("Wind X", active.windX, -0.6f..0.6f) { v ->
                    onUpdateParticleLayer(id) { it.copy(windX = v) }
                }
                TrackSliderRow("Turbulence", active.turbulence, 0f..1f) { v ->
                    onUpdateParticleLayer(id) { it.copy(turbulence = v) }
                }
                TrackSliderRow("Opacity", active.opacity, 0.05f..1f) { v ->
                    onUpdateParticleLayer(id) { it.copy(opacity = v) }
                }
                if (active.collisionEnabled) {
                    TrackSliderRow("Floor Y", active.collisionPlaneY, 0.2f..0.98f) { v ->
                        onUpdateParticleLayer(id) { it.copy(collisionPlaneY = v) }
                    }
                    TrackSliderRow("Bounce", active.collisionBounce, 0f..0.95f) { v ->
                        onUpdateParticleLayer(id) { it.copy(collisionBounce = v) }
                    }
                }

                // Specialized Controls per FX Kind
                when (active.kind) {
                    ParticleSystemKind.FIRE -> {
                        Text("PROCEDURAL FIRE CONTROLS", color = Color(0xFFF97316), style = MonoTextStyles.micro)
                        TrackSliderRow("Flame Intensity", active.flameIntensity, 0.1f..1.5f) { v ->
                            onUpdateParticleLayer(id) { it.copy(flameIntensity = v) }
                        }
                        TrackSliderRow("Heat Distortion", active.heatDistortion, 0f..1f) { v ->
                            onUpdateParticleLayer(id) { it.copy(heatDistortion = v) }
                        }
                        Text("Note: Real-time procedural plume + ripple distortion (not full CFD fluid sim).", color = c.textMuted, fontSize = 9.sp)
                    }
                    ParticleSystemKind.SMOKE -> {
                        Text("2D ADVECTION SMOKE GRID (${active.quality.gridW}×${active.quality.gridH})", color = c.textSecondary, style = MonoTextStyles.micro)
                        TrackSliderRow("Density", active.smokeDensity, 0.1f..1.4f) { v ->
                            onUpdateParticleLayer(id) { it.copy(smokeDensity = v) }
                        }
                        TrackSliderRow("Dissipation", active.smokeDissipation, 0.05f..0.9f) { v ->
                            onUpdateParticleLayer(id) { it.copy(smokeDissipation = v) }
                        }
                        Text("Note: Mobile-optimized 2D density grid (not full 3D Navier-Stokes).", color = c.textMuted, fontSize = 9.sp)
                    }
                    ParticleSystemKind.RAIN, ParticleSystemKind.SNOW -> {
                        Text("WEATHER CONTROLS", color = Color(0xFF60A5FA), style = MonoTextStyles.micro)
                        TrackSliderRow("Depth Parallax", active.weatherDepth, 0.1f..1f) { v ->
                            onUpdateParticleLayer(id) { it.copy(weatherDepth = v) }
                        }
                        if (active.kind == ParticleSystemKind.RAIN) {
                            TrackSliderRow("Streak Length", active.streakLength, 0.01f..0.12f) { v ->
                                onUpdateParticleLayer(id) { it.copy(streakLength = v) }
                            }
                            StudioActionChip(
                                text = if (active.splashEnabled) "Ground Splash: ON" else "Ground Splash: OFF",
                                selected = active.splashEnabled,
                                onClick = { onUpdateParticleLayer(id) { it.copy(splashEnabled = !it.splashEnabled) } },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    ParticleSystemKind.SPARKS -> {
                        Text("SPARKS & ELECTRIC ARCS", color = Color(0xFFFACC15), style = MonoTextStyles.micro)
                        TrackSliderRow("Trail Length", active.trailLength, 0.005f..0.1f) { v ->
                            onUpdateParticleLayer(id) { it.copy(trailLength = v) }
                        }
                        TrackSliderRow("Electric Arcs", active.electricArcCount.toFloat(), 0f..8f) { v ->
                            onUpdateParticleLayer(id) { it.copy(electricArcCount = v.toInt()) }
                        }
                        TrackSliderRow("Arc Jitter", active.electricArcJitter, 0.05f..1f) { v ->
                            onUpdateParticleLayer(id) { it.copy(electricArcJitter = v) }
                        }
                        TrackSliderRow("Glow", active.glowIntensity, 0f..1.5f) { v ->
                            onUpdateParticleLayer(id) { it.copy(glowIntensity = v) }
                        }
                    }
                    else -> Unit
                }

                // Blend & Color Presets
                Text("Blend Mode", color = c.textMuted, style = MonoTextStyles.micro)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(BlendModeType.SCREEN, BlendModeType.ADD, BlendModeType.NORMAL, BlendModeType.MULTIPLY).forEach { bm ->
                        StudioActionChip(
                            text = bm.label,
                            selected = active.blendMode == bm,
                            onClick = { onUpdateParticleLayer(id) { it.copy(blendMode = bm) } },
                        )
                    }
                }
                Text("Drag the emitter crosshair directly on the video preview to animate placement.", color = c.textMuted, fontSize = 10.sp)
            }
        }
    }
}
