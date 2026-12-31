package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class NexoraColors(
    val void: Color = GraphiteVoid,
    val base: Color = GraphiteBase,
    val panel: Color = GraphitePanel,
    val elevated: Color = GraphiteElevated,
    val control: Color = GraphiteControl,
    val controlHover: Color = GraphiteControlHover,
    val border: Color = BorderHairline,
    val bevel: Color = BorderBevel,
    val gridLine: Color = BorderSubtle,
    val textPrimary: Color = TextPrimary,
    val textSecondary: Color = TextSecondary,
    val textMuted: Color = TextMuted,
    val playhead: Color = CyanPlayhead,
    val playheadDim: Color = CyanDim,
    val audio: Color = AmberAudio,
    val audioDim: Color = AmberDim,
    val video: Color = SteelBlueVideo,
    val videoDim: Color = SteelBlueDim,
    val overlay: Color = CoralOverlay,
    val overlayDim: Color = CoralDim,
    val compositing: Color = VioletComp,
    val compositingDim: Color = VioletDim,
    val model3D: Color = TealModel3D,
    val live: Color = EmeraldLive,
    val liveDim: Color = EmeraldDim,
    val danger: Color = ErrorRed,
    val warning: Color = WarningAmber,
)

val LocalNexoraColors = staticCompositionLocalOf { NexoraColors() }

private val NexoraDarkColorScheme = darkColorScheme(
    primary = CyanPlayhead,
    onPrimary = GraphiteVoid,
    primaryContainer = CyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = AmberAudio,
    onSecondary = GraphiteVoid,
    secondaryContainer = AmberDim,
    onSecondaryContainer = TextPrimary,
    tertiary = VioletComp,
    onTertiary = GraphiteVoid,
    tertiaryContainer = VioletDim,
    onTertiaryContainer = TextPrimary,
    background = GraphiteBase,
    onBackground = TextPrimary,
    surface = GraphitePanel,
    onSurface = TextPrimary,
    surfaceVariant = GraphiteElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = GraphiteVoid,
    surfaceContainerLow = GraphiteBase,
    surfaceContainer = GraphitePanel,
    surfaceContainerHigh = GraphiteElevated,
    surfaceContainerHighest = GraphiteControl,
    outline = BorderHairline,
    outlineVariant = BorderSubtle,
    error = ErrorRed,
    onError = Color.White,
)

// Retro desktop sharp corners (2dp-4dp)
private val NexoraShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(3.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(6.dp),
)

@Composable
fun NexoraTheme(content: @Composable () -> Unit) {
    val nexoraColors = NexoraColors()
    CompositionLocalProvider(LocalNexoraColors provides nexoraColors) {
        MaterialTheme(
            colorScheme = NexoraDarkColorScheme,
            typography = NexoraTypography,
            shapes = NexoraShapes,
            content = content,
        )
    }
}

object StudioTheme {
    val colors: NexoraColors
        @Composable get() = LocalNexoraColors.current
}
