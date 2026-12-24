package com.angel.savedrop.ui

import com.angel.savedrop.i18n.tr

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.motion.MotionTokens
import com.angel.savedrop.ui.motion.motionSpring
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.theme.backdropBlur

/** The same rotation, scale and icon transition in Home and History. */
@Composable
internal fun ThemeToggleButton(dark: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed = interaction.collectIsPressedAsState()
    val rotation = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (dark) 180f else 0f,
        animationSpec = motionSpring<Float>(),
        label = "themeIconRotation",
    )
    val scale = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed.value) 0.94f else 1f,
        animationSpec = motionSpring<Float>(snappy = true),
        label = "themeIconPress",
    )
    IconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier.backdropBlur(shape = CircleShape, blurRadius = 10.dp,
            glassEnabled = true, interactionSource = interaction),
    ) {
        Box(Modifier.graphicsLayer { rotationZ = rotation.value; scaleX = scale.value; scaleY = scale.value }, contentAlignment = Alignment.Center) {
            androidx.compose.animation.Crossfade(
                targetState = dark,
                animationSpec = motionTween(MotionTokens.Standard),
                label = "themeIcon",
            ) {
                Icon(
                    if (it) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = if (it) tr("Usar tema claro") else tr("Usar tema oscuro"),
                )
            }
        }
    }
}
