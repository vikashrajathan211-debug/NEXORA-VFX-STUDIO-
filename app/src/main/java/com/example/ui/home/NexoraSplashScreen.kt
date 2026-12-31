package com.example.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.delay

/**
 * Brand launch splash using the EXACT attached NX monogram logo on a seamless pure black background.
 * No extra lettering is placed over the NX symbol.
 */
@Composable
fun NexoraSplashScreen(
    isLibraryReady: Boolean,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val alphaAnim = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(0.90f) }

    LaunchedEffect(Unit) {
        alphaAnim.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        scaleAnim.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(isLibraryReady) {
        if (isLibraryReady) {
            delay(850L)
            onFinish()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (isLibraryReady) onFinish()
            }
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.nx_brand_logo),
                contentDescription = "NX official monogram logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(164.dp)
                    .scale(scaleAnim.value)
                    .alpha(alphaAnim.value)
                    .clip(RoundedCornerShape(28.dp))
                    .testTag("splash_nx_logo"),
            )
            Spacer(Modifier.height(36.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .width(120.dp)
                    .height(2.dp)
                    .alpha(alphaAnim.value)
                    .clip(RoundedCornerShape(1.dp)),
                color = c.playhead,
                trackColor = Color(0xFF1A1E25),
            )
        }
    }
}
