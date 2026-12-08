package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay

object NamaoMotion {
    val SpatialSpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 380f,
    )

    val MicroSpring = spring<Float>(
        dampingRatio = 0.76f,
        stiffness = 520f,
    )

    val PillSpring = spring<Float>(
        dampingRatio = 0.74f,
        stiffness = Spring.StiffnessMediumLow,
    )
}

fun Modifier.bounceClick(
    enabled: Boolean = true,
    reduceAnimations: Boolean = false,
    hapticOnClick: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceAnimations) 0.955f else 1f,
        animationSpec = NamaoMotion.MicroSpring,
        label = "bounce_scale",
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (hapticOnClick) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        )
}

@Composable
fun StaggeredEntrance(
    index: Int,
    reduceAnimations: Boolean,
    content: @Composable () -> Unit,
) {
    if (reduceAnimations) {
        content()
        return
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(8) * 35L))
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = NamaoMotion.SpatialSpring,
        label = "stagger_alpha",
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 22f,
        animationSpec = NamaoMotion.SpatialSpring,
        label = "stagger_offset",
    )
    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = offsetY
        },
    ) {
        content()
    }
}
