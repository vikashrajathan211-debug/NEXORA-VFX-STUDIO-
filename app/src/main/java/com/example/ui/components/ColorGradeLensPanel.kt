package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ColorGradingSettings
import com.example.core.ColorPreset
import com.example.core.LensFxSettings
import com.example.engine.ColorLensCompositorEngine
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun ColorGradeLensPanel(
    state: StudioUiState,
    onUpdateGrade: ((ColorGradingSettings) -> ColorGradingSettings) -> Unit,
    onImportCubeLut: () -> Unit,
    onClearLut: () -> Unit,
    onUpdateLensFx: ((LensFxSettings) -> LensFxSettings) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val grade = state.project.colorGrading
    val fx = state.project.lensFx

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(title = "Color & Lens FX (41–45)", accentColor = Color(0xFFE879F9)) {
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
            // ── STEP 41: COLOR GRADING & .CUBE LUT ─────────────────────
            SimSectionCard(title = "CINEMATIC COLOR GRADING", accent = Color(0xFFE879F9)) {
                StudioActionChip(
                    text = if (grade.enabled) "Color Grade: ACTIVE" else "Color Grade: OFF",
                    selected = grade.enabled,
                    onClick = { onUpdateGrade { it.copy(enabled = !it.enabled) } },
                    accentColor = Color(0xFFE879F9),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_color_grade",
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    ColorPreset.entries.forEach { preset ->
                        StudioActionChip(
                            text = preset.label,
                            selected = grade.preset == preset && grade.enabled,
                            onClick = {
                                val pv = ColorLensCompositorEngine.presetValues(preset)
                                onUpdateGrade { pv.copy(lutPath = it.lutPath, lutName = it.lutName, lutStrength = it.lutStrength) }
                            },
                            accentColor = Color(0xFFE879F9),
                        )
                    }
                }
                if (grade.enabled) {
                    TrackSliderRow("Exposure", grade.exposure, -2f..2f) { v -> onUpdateGrade { it.copy(exposure = v) } }
                    TrackSliderRow("Contrast", grade.contrast, 0.4f..2f) { v -> onUpdateGrade { it.copy(contrast = v) } }
                    TrackSliderRow("Saturation", grade.saturation, 0f..2f) { v -> onUpdateGrade { it.copy(saturation = v) } }
                    TrackSliderRow("Temp", grade.temperature, -1f..1f) { v -> onUpdateGrade { it.copy(temperature = v) } }
                    TrackSliderRow("Tint", grade.tint, -1f..1f) { v -> onUpdateGrade { it.copy(tint = v) } }
                    Text("LIFT / GAMMA / GAIN", color = c.textMuted, style = MonoTextStyles.micro)
                    TrackSliderRow("Lift R", grade.liftR, -0.35f..0.35f) { v -> onUpdateGrade { it.copy(liftR = v) } }
                    TrackSliderRow("Lift B", grade.liftB, -0.35f..0.35f) { v -> onUpdateGrade { it.copy(liftB = v) } }
                    TrackSliderRow("Gamma G", grade.gammaG, 0.4f..2.2f) { v -> onUpdateGrade { it.copy(gammaG = v) } }
                    TrackSliderRow("Gain R", grade.gainR, 0.4f..1.8f) { v -> onUpdateGrade { it.copy(gainR = v) } }
                    TrackSliderRow("Gain B", grade.gainB, 0.4f..1.8f) { v -> onUpdateGrade { it.copy(gainB = v) } }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StudioActionChip(
                            text = grade.lutName ?: "Import .cube LUT",
                            selected = grade.lutPath != null,
                            onClick = onImportCubeLut,
                            accentColor = Color(0xFFE879F9),
                            modifier = Modifier.weight(1f),
                            testTag = "import_cube_lut_btn",
                        )
                        if (grade.lutPath != null) {
                            StudioActionChip(text = "Clear", selected = false, onClick = onClearLut)
                        }
                    }
                    if (grade.lutPath != null) {
                        TrackSliderRow("LUT Mix", grade.lutStrength, 0f..1f) { v -> onUpdateGrade { it.copy(lutStrength = v) } }
                    }
                }
            }

            // ── STEPS 42–45: LENS FX, DOF, MOTION BLUR & COMP ──────────
            SimSectionCard(title = "LENS FX, DOF & COMPOSITING", accent = Color(0xFF38BDF8)) {
                StudioActionChip(
                    text = if (fx.enabled) "Lens & Comp FX: ACTIVE" else "Lens & Comp FX: OFF",
                    selected = fx.enabled,
                    onClick = { onUpdateLensFx { it.copy(enabled = !it.enabled) } },
                    accentColor = Color(0xFF38BDF8),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_lens_fx",
                )
                if (fx.enabled) {
                    TrackSliderRow("Bloom", fx.bloom, 0f..1f) { v -> onUpdateLensFx { it.copy(bloom = v) } }
                    TrackSliderRow("Bloom Thr", fx.bloomThreshold, 0.3f..0.98f) { v -> onUpdateLensFx { it.copy(bloomThreshold = v) } }
                    TrackSliderRow("Glare", fx.glare, 0f..1f) { v -> onUpdateLensFx { it.copy(glare = v) } }
                    TrackSliderRow("Lens Flare", fx.flareIntensity, 0f..1f) { v -> onUpdateLensFx { it.copy(flareIntensity = v) } }
                    TrackSliderRow("Chrom. Ab.", fx.chromaticAberration, 0f..1f) { v -> onUpdateLensFx { it.copy(chromaticAberration = v) } }
                    TrackSliderRow("Distortion", fx.distortion, -0.4f..0.4f) { v -> onUpdateLensFx { it.copy(distortion = v) } }
                    TrackSliderRow("Vignette", fx.vignette, 0f..1f) { v -> onUpdateLensFx { it.copy(vignette = v) } }
                    Text("DEPTH OF FIELD & MOTION BLUR", color = c.textMuted, style = MonoTextStyles.micro)
                    StudioActionChip(
                        text = if (fx.dofEnabled) "Radial DoF: ON" else "Radial DoF: OFF",
                        selected = fx.dofEnabled,
                        onClick = { onUpdateLensFx { it.copy(dofEnabled = !it.dofEnabled) } },
                        accentColor = Color(0xFF38BDF8),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (fx.dofEnabled) {
                        TrackSliderRow("Focus Dist", fx.dofFocusDist, 0f..1f) { v -> onUpdateLensFx { it.copy(dofFocusDist = v) } }
                        TrackSliderRow("DoF Blur", fx.dofBlurStrength, 0f..1f) { v -> onUpdateLensFx { it.copy(dofBlurStrength = v) } }
                    }
                    TrackSliderRow("Motion Blur", fx.motionBlur, 0f..1f) { v -> onUpdateLensFx { it.copy(motionBlur = v) } }
                    Text("ADVANCED COMP & GS MATCH", color = c.textMuted, style = MonoTextStyles.micro)
                    TrackSliderRow("Sharpen", fx.sharpen, 0f..1f) { v -> onUpdateLensFx { it.copy(sharpen = v) } }
                    TrackSliderRow("Light Wrap", fx.lightWrap, 0f..1f) { v -> onUpdateLensFx { it.copy(lightWrap = v) } }
                    TrackSliderRow("Edge Refine", fx.edgeRefine, 0f..1f) { v -> onUpdateLensFx { it.copy(edgeRefine = v) } }
                    TrackSliderRow("CGI Match", fx.matchStrength, 0f..1f) { v -> onUpdateLensFx { it.copy(matchStrength = v) } }
                }
            }
            Text("Switch preview mode to Composite or Checkerboard to inspect graded output live.", color = c.textMuted, fontSize = 9.sp)
        }
    }
}
