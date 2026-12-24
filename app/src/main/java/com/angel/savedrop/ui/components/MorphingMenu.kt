package com.angel.savedrop.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.angel.savedrop.ui.convx.backdrop.backdrops.rememberLayerBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.layerBackdrop
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.angel.savedrop.ui.motion.*
import com.angel.savedrop.ui.theme.LocalVisualSettings
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.VisualSettings
import com.angel.savedrop.ui.theme.backdropBlur
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

private val LocalMenuEnabled = compositionLocalOf { true }
private val LocalMenuAction = compositionLocalOf<((() -> Unit) -> Unit)> { { it() } }

/** Fixed options layout; only the single material changes bounds, never a full-size lens under a mask. */
@Composable
internal fun MorphingMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    button: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = rememberMotionValue(0f)
    val sourceLayer = rememberGraphicsLayer()
    val anchorBackdrop = rememberLayerBackdrop()
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var retained by remember { mutableStateOf(false) }
    var positioned by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(IntRect.Zero) }
    val present = expanded || retained
    // Same restrained spring family as Convx's pressure/release, shared in both directions.
    val enter = motionSpring<Float>(dampingRatio = 0.7f, stiffness = 450f)
    val exit = enter
    LaunchedEffect(expanded, enter, exit) {
        if (expanded) {
            retained = true
            snapshotFlow { positioned && origin.width > 0 && origin.height > 0 }.first { it }
            withFrameNanos { /* Let the material's capture coordinates settle before motion. */ }
        }
        progress.animateTo(if (expanded) 1f else 0f, if (expanded) enter else exit)
        if (!expanded) {
            retained = false
            positioned = false
            origin = IntRect.Zero
            val action = pendingAction
            pendingAction = null
            action?.invoke()
        }
    }
    val density = LocalDensity.current
    val insetPx = with(density) { 8.dp.roundToPx() }
    val provider = remember(insetPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize,
            ): IntOffset {
                val preferredX = if (layoutDirection == LayoutDirection.Ltr)
                    anchorBounds.right - popupContentSize.width else anchorBounds.left
                val x = preferredX.coerceIn(insetPx, (windowSize.width - popupContentSize.width - insetPx).coerceAtLeast(insetPx))
                val preferredY = if (anchorBounds.top + popupContentSize.height <= windowSize.height - insetPx)
                    anchorBounds.top else anchorBounds.bottom - popupContentSize.height
                val y = preferredY.coerceIn(insetPx, (windowSize.height - popupContentSize.height - insetPx).coerceAtLeast(insetPx))
                origin = IntRect(anchorBounds.left - x, anchorBounds.top - y, anchorBounds.right - x, anchorBounds.bottom - y)
                return IntOffset(x, y)
            }
        }
    }
    Box {
        // A sibling source avoids the ancestor-capture cycle. The closed button has a real
        // local material; its icon is recorded separately and travels into the popup material.
        Box(Modifier.matchParentSize().clip(CircleShape)
            .layerBackdrop(anchorBackdrop).background(MaterialTheme.colorScheme.surface))
        CompositionLocalProvider(LocalBackdropBlurState provides anchorBackdrop) {
            Box(Modifier.matchParentSize().drawWithContent {
                if (!present || !positioned) drawContent()
            }.backdropBlur(shape = CircleShape, blurRadius = 10.dp,
                glassEnabled = true, continuousSurface = true))
        }
        Box(Modifier.drawWithContent {
            sourceLayer.record { this@drawWithContent.drawContent() }
            if (!present || !positioned) drawLayer(sourceLayer)
        }) {
            // The anchor belongs to the source screen; only the separate Popup
            // may sample that screen's backdrop. Avoid capturing the source into itself.
            CompositionLocalProvider(LocalBackdropBlurState provides null) { button() }
        }
        if (present) {
            Popup(popupPositionProvider = provider, onDismissRequest = onDismissRequest,
                properties = PopupProperties(focusable = true)) {
                val configuration = LocalConfiguration.current
                val ready by remember(expanded) {
                    derivedStateOf { expanded && pendingAction == null && progress.value >= 0.97f }
                }
                val path = remember { Path() }
                val radius = with(density) { menuMorphRadius(origin.height.toFloat(), 20.dp.toPx(), progress.value).toDp() }
                Layout(
                    modifier = Modifier
                        .widthIn(max = (configuration.screenWidthDp - 16).coerceAtLeast(1).dp)
                        .width(280.dp)
                        .heightIn(max = (configuration.screenHeightDp - 32).coerceAtLeast(48).dp)
                        .onGloballyPositioned { positioned = origin.width > 0 }
                        .graphicsLayer { alpha = if (positioned) 1f else 0f },
                    content = {
                        Box(Modifier.backdropBlur(shape = RoundedCornerShape(radius), blurRadius = 10.dp,
                                glassEnabled = true, continuousSurface = true,
                                gesture = { (kotlin.math.abs(progress.velocity) / 10f).coerceIn(0f, 1f) },
                                flow = { (progress.velocity / 10f).coerceIn(-1f, 1f) }))
                        Column(
                            Modifier.drawWithContent {
                                val b = menuMorphBounds(origin.left.toFloat(), origin.top.toFloat(), origin.right.toFloat(), origin.bottom.toFloat(), size.width, size.height, progress.value, 6.dp.toPx())
                                path.reset()
                                path.addRoundRect(RoundRect(b.left, b.top, b.right, b.bottom,
                                    CornerRadius(menuMorphRadius(origin.height.toFloat(), 20.dp.toPx(), progress.value))))
                                clipPath(path) { this@drawWithContent.drawContent() }
                            }.graphicsLayer { alpha = ((progress.value - 0.24f) / 0.60f).coerceIn(0f, 1f) }
                                .verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        ) {
                            CompositionLocalProvider(LocalMenuEnabled provides ready, LocalMenuAction provides { action ->
                                if (pendingAction == null) { pendingAction = action; onDismissRequest() }
                            }) { content() }
                        }
                        Box(Modifier.graphicsLayer { alpha = (1f - progress.value / 0.18f).coerceIn(0f, 1f) }
                            .drawWithContent { drawLayer(sourceLayer) })
                    },
                ) { measurables, constraints ->
                    // Remeasure the surface, not the rows: their constraints remain unchanged.
                    val options = measurables[1].measure(constraints.copy(minHeight = 0))
                    val b = menuMorphBounds(origin.left.toFloat(), origin.top.toFloat(), origin.right.toFloat(), origin.bottom.toFloat(), options.width.toFloat(), options.height.toFloat(), progress.value, 6.dp.toPx())
                    val material = measurables[0].measure(Constraints.fixed(
                        (b.right - b.left).roundToInt().coerceAtLeast(1), (b.bottom - b.top).roundToInt().coerceAtLeast(1)))
                    val source = measurables[2].measure(Constraints.fixed(origin.width.coerceAtLeast(1), origin.height.coerceAtLeast(1)))
                    layout(options.width, options.height) {
                        material.place(b.left.roundToInt(), b.top.roundToInt())
                        options.place(0, 0)
                        source.place(origin.left, origin.top)
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiquidMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val dispatch = LocalMenuAction.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val active = enabled && LocalMenuEnabled.current
    val feedback = rememberMotionFloatAsState(if (active && (pressed || hovered)) 1f else 0f,
        motionSpring<Float>(dampingRatio = MotionTokens.PressDamping, stiffness = MotionTokens.PressStiffness))
    val scheme = MaterialTheme.colorScheme
    val settings = LocalVisualSettings.current ?: VisualSettings()
    // Inherit the parent capture: no stacked blur/lens passes, no discontinuities between rows.
    DropdownMenuItem(
        text = text, onClick = { dispatch(onClick) }, leadingIcon = leadingIcon,
        enabled = active, interactionSource = interaction,
        modifier = Modifier.padding(horizontal = 6.dp).graphicsLayer {
            scaleX = 1f - feedback.value * 0.025f
            scaleY = 1f + feedback.value * 0.018f
        }.drawWithContent {
            val level = feedback.value.coerceIn(0f, 1.1f)
            drawRoundRect(scheme.onSurface.copy(alpha = (0.025f + 0.055f * level) * (1.2f - settings.transparency)),
                cornerRadius = CornerRadius(12.dp.toPx()))
            drawContent()
        }.border(0.5.dp, scheme.onSurface.copy(alpha = 0.065f * settings.refraction), RoundedCornerShape(12.dp)),
    )
}
