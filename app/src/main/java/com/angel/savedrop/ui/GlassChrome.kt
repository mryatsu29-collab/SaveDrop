package com.angel.savedrop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.theme.BackdropBlurDefaults
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.LocalGlassQuality
import com.angel.savedrop.ui.theme.LocalVisualSettings
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.glassBudget
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.MochiItem
import kotlin.math.roundToInt

@Composable
internal fun ProductBottomNavigation(
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = AppDestination.entries
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val direction = LocalLayoutDirection.current
    val rtl = direction == LayoutDirection.Rtl
    val motion = LocalVisualSettings.current?.motionPreference ?: MotionPreference.FULL
    val reduced = mochiReduceMotion()
    val reduceMotion by rememberUpdatedState(reduced)
    val disableMotion by rememberUpdatedState(motion == MotionPreference.OFF)
    val currentSelection by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelected)
    val indicator = remember(scope) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = selected.toFloat(),
            valueRange = 0f..pages.lastIndex.toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.05f,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> },
            velocityDampingRatio = 1f,
            reducedMotion = { reduceMotion },
            disableMotion = { disableMotion },
        )
    }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(selected, reduced) {
        val target = selected.toFloat()
        if (!dragging && target != indicator.targetValue) {
            if (reduced) indicator.snapValue(target) else indicator.updateValue(target)
        }
    }

    val pageInMotion = LocalChromeInMotion.current
    val freezeIndicator = remember(pageInMotion) { { dragging || pageInMotion() } }

    fun commit(page: Int) {
        if (page != currentSelection) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            select(page)
        }
    }

    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier = modifier
            .width(276.dp)
            .height(64.dp)
            .chromeGlass(CircleShape, tintAlpha = 0.4f, frozen = pageInMotion)
            .selectableGroup(),
    ) {
        val inset = 5.dp
        val cellWidth = (maxWidth - inset * 2) / pages.size
        val density = LocalDensity.current
        val cellPx = with(density) { cellWidth.toPx() }
        val insetPx = with(density) { inset.toPx() }
        val navigate by rememberUpdatedState(::commit)
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(indicator, rtl, cellPx, insetPx) {
                    fun animateToFinger(x: Float) {
                        if (cellPx <= 0f) return
                        val edge = if (rtl) size.width - x else x
                        indicator.dragTo((edge - insetPx) / cellPx - 0.5f)
                    }

                    detectHorizontalDragGestures(
                        onDragStart = { position ->
                            dragging = true
                            indicator.press()
                            animateToFinger(position.x)
                        },
                        onDragEnd = {
                            val page = indicator.value.roundToInt().coerceIn(0, pages.lastIndex)
                            dragging = false
                            indicator.updateValue(page.toFloat())
                            indicator.release()
                            navigate(page)
                        },
                        onDragCancel = {
                            dragging = false
                            indicator.updateValue(currentSelection.toFloat())
                            indicator.release()
                        },
                    ) { change, _ -> animateToFinger(change.position.x) }
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(inset)
                    .width(cellWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val translation = (indicator.value + indicator.overscroll) * cellPx
                        translationX = if (rtl) -translation else translation
                        scaleX = indicator.scaleX
                        scaleY = indicator.scaleY
                    }
                    .chromeGlass(
                        CircleShape,
                        tintAlpha = 0.42f,
                        selected = true,
                        frozen = freezeIndicator,
                    ),
            )
            Row(
                Modifier.fillMaxSize().padding(inset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pages.forEachIndexed { index, destination ->
                    val isSelected = index == selected
                    val color = if (isSelected) colors.primary else colors.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                onClick = { commit(index) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Icon(destination.icon, contentDescription = null, Modifier.size(21.dp), tint = color)
                        Text(
                            destination.label,
                            color = color,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassIconMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<MochiItem>,
    onItemClick: (Int) -> Unit,
    menuWidth: Dp,
    icon: @Composable () -> Unit,
) {
    val backdrop = LocalChromeBackdrop.current ?: LocalBackdropBlurState.current
    val shadowSpace = 12.dp
    val shadowSpacePx = with(LocalDensity.current) { shadowSpace.roundToPx() }
    val position = remember(shadowSpacePx) { GlassMenuPosition(shadowSpacePx) }
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = expanded
    val shape = remember { RoundedCornerShape(24.dp) }
    val freezeWhileAnimating = remember(visibility) { { !visibility.isIdle } }
    Box {
        IconButton(onClick = { onExpandedChange(!expanded) }, content = icon)
        if (visibility.currentState || visibility.targetState) {
            Popup(
                popupPositionProvider = position,
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = true),
            ) {
                AnimatedVisibility(
                    visibleState = visibility,
                    enter = fadeIn(motionTween(145)) + scaleIn(motionTween(180), initialScale = 0.94f),
                    exit = fadeOut(motionTween(115)) + scaleOut(motionTween(140), targetScale = 0.94f),
                ) {
                    CompositionLocalProvider(LocalBackdropBlurState provides backdrop) {
                        Column(
                            Modifier
                                .padding(shadowSpace)
                                .width(menuWidth)
                                .chromeGlass(shape, tintAlpha = 0.55f, frozen = freezeWhileAnimating)
                                .padding(vertical = 6.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            items.forEachIndexed { index, entry ->
                                val color = if (entry.destructive) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurface
                                DropdownMenuItem(
                                    text = { Text(entry.label, color = color) },
                                    onClick = { onItemClick(index) },
                                    leadingIcon = entry.icon?.let { iconContent -> { iconContent(color) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.chromeGlass(
    shape: Shape,
    tintAlpha: Float,
    frozen: () -> Boolean = { false },
    selected: Boolean = false,
): Modifier {
    val style = BackdropBlurDefaults.themed(selected = selected, tintAlpha = tintAlpha)
    val tint = MaterialTheme.colorScheme.primaryContainer
    return backdropBlur(
        shape = shape,
        selected = selected,
        blurRadius = glassBudget(LocalGlassQuality.current).blurCap.dp,
        style = if (selected) style.copy(tintColor = tint, fallbackTintColor = tint) else style,
        glassEnabled = true,
        continuousSurface = true,
        frozen = frozen,
    )
}

private class GlassMenuPosition(private val shadowSpace: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val width = popupContentSize.width
        val height = popupContentSize.height
        val x = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right + shadowSpace - width
        } else {
            anchorBounds.left - shadowSpace
        }
        val anchorTop = anchorBounds.top - shadowSpace
        val y = if (anchorTop + height <= windowSize.height) {
            anchorTop
        } else {
            anchorBounds.bottom + shadowSpace - height
        }
        return IntOffset(
            x = x.coerceIn(0, (windowSize.width - width).coerceAtLeast(0)),
            y = y.coerceIn(0, (windowSize.height - height).coerceAtLeast(0)),
        )
    }
}
