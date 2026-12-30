
package com.example.resolver.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private data class DockTabItem(
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
)

private val dockTabs = listOf(
    DockTabItem("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    DockTabItem("Explore", Icons.Rounded.Explore, Icons.Outlined.Explore),
    DockTabItem("Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    DockTabItem("Search", Icons.Rounded.Search, Icons.Outlined.Search),
)

private val LiquidWhite = Color(0xFFF9FAFC)
private val LiquidMuted = Color(0xFFB3B8C2)

/* -------------------------------------------------------
   OUTER LIQUID GLASS BODY
------------------------------------------------------- */

@Composable
private fun LiquidGlassDockSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(34.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xAFFFFFFF),
                        Color(0x552B3441),
                        Color(0x773E4654),
                        Color(0xAA11151D),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.62f),
                        Color.White.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.25f),
                    ),
                ),
                shape = shape,
            ),
    ) {
        // Inner transparent glass layer
        Box(
            Modifier
                .fillMaxSize()
                .padding(1.dp)
                .clip(RoundedCornerShape(33.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x663C4655),
                            Color(0x441D2430),
                            Color(0x77343B48),
                        ),
                    ),
                ),
        )

        // Top specular reflection
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.72f)
                .padding(top = 1.dp)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.70f),
                            Color.White.copy(alpha = 0.30f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        content()
    }
}

/* -------------------------------------------------------
   MOVING WATER-LIKE SELECTION LENS
------------------------------------------------------- */

@Composable
private fun LiquidSelectionLens(
    modifier: Modifier = Modifier,
    isDragging: Boolean,
) {
    val stretchX by animateFloatAsState(
        targetValue = if (isDragging) 1.10f else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "lensStretchX",
    )

    val squashY by animateFloatAsState(
        targetValue = if (isDragging) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "lensSquashY",
    )

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = stretchX
            scaleY = squashY
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val corner = CornerRadius(h * 0.42f)

            // Main translucent lens
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.38f),
                        Color(0xFFE5F0FF).copy(alpha = 0.19f),
                        Color(0xFF9AAEC9).copy(alpha = 0.12f),
                        Color.White.copy(alpha = 0.19f),
                    ),
                ),
                cornerRadius = corner,
            )

            // Soft internal light refraction
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color(0xFFB9D5F3).copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
                cornerRadius = corner,
            )

            // Top water highlight
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.52f),
                        Color.White.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    endY = h * 0.52f,
                ),
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(w - 2.dp.toPx(), h * 0.52f),
                cornerRadius = corner,
            )

            // Bottom reflected light
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.12f),
                    ),
                    startY = h * 0.68f,
                ),
                cornerRadius = corner,
            )

            // Glass rim
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.78f),
                        Color.White.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.36f),
                    ),
                ),
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx()),
            )

            // Tiny upper specular streak
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.60f),
                        Color.White.copy(alpha = 0.25f),
                        Color.Transparent,
                    ),
                ),
                start = Offset(w * 0.24f, 2.dp.toPx()),
                end = Offset(w * 0.76f, 2.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/* -------------------------------------------------------
   GLASS BOTTOM DOCK
------------------------------------------------------- */

@Composable
fun GlassBottomDock(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val safeIndex = selectedTab.coerceIn(0, dockTabs.lastIndex)

    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 17.dp, vertical = 10.dp),
        color = Color.Transparent,
        shape = RoundedCornerShape(34.dp),
        shadowElevation = 20.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp),
        ) {
            val tabWidth = maxWidth / dockTabs.size
            val tabWidthPx = with(density) { tabWidth.toPx() }

            val lensWidth = tabWidth - 7.dp
            val lensHeight = 64.dp

            val restingOffset by animateDpAsState(
                targetValue = tabWidth * safeIndex +
                    (tabWidth - lensWidth) / 2f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = 0.5.dp,
                ),
                label = "liquidLensMovement",
            )

            val dragDp = with(density) { dragOffsetPx.toDp() }
            val minOffset = (tabWidth - lensWidth) / 2f
            val maxOffset =
                tabWidth * (dockTabs.lastIndex) + minOffset

            val lensOffset = (restingOffset + dragDp)
                .coerceIn(minOffset, maxOffset)

            LiquidGlassDockSurface(
                modifier = Modifier.fillMaxSize(),
            ) {
                // Moving glass lens
                LiquidSelectionLens(
                    isDragging = isDragging,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = lensOffset)
                        .width(lensWidth)
                        .height(lensHeight),
                )

                // Navigation controls
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(safeIndex, tabWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                },
                                onDragEnd = {
                                    val deltaTabs =
                                        (dragOffsetPx / tabWidthPx).roundToInt()

                                    val target = (safeIndex + deltaTabs)
                                        .coerceIn(0, dockTabs.lastIndex)

                                    dragOffsetPx = 0f
                                    isDragging = false

                                    if (target != safeIndex) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                        onSelect(target)
                                    }
                                },
                                onDragCancel = {
                                    dragOffsetPx = 0f
                                    isDragging = false
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()

                                    val minDelta = -safeIndex * tabWidthPx
                                    val maxDelta =
                                        (dockTabs.lastIndex - safeIndex) * tabWidthPx

                                    dragOffsetPx = (
                                        dragOffsetPx + dragAmount
                                    ).coerceIn(minDelta, maxDelta)
                                },
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dockTabs.forEachIndexed { index, item ->
                        val selected = safeIndex == index

                        val tint by animateColorAsState(
                            targetValue = if (selected) {
                                LiquidWhite
                            } else {
                                LiquidMuted.copy(alpha = 0.78f)
                            },
                            animationSpec = tween(
                                durationMillis = 280,
                                easing = FastOutSlowInEasing,
                            ),
                            label = "liquidIconColor",
                        )

                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.16f else 0.94f,
                            animationSpec = spring(
                                dampingRatio = 0.55f,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "liquidIconScale",
                        )

                        val iconLift by animateDpAsState(
                            targetValue = if (selected) (-2).dp else 0.dp,
                            animationSpec = spring(
                                dampingRatio = 0.65f,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "liquidIconLift",
                        )

                        val labelAlpha by animateFloatAsState(
                            targetValue = if (selected) 1f else 0.70f,
                            animationSpec = tween(240),
                            label = "liquidLabelAlpha",
                        )

                        Column(
                            modifier = Modifier
                                .width(tabWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(
                                    interactionSource = remember {
                                        MutableInteractionSource()
                                    },
                                    indication = null,
                                ) {
                                    if (safeIndex != index) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                        onSelect(index)
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(29.dp)
                                    .offset(y = iconLift)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedContent(
                                    targetState = selected,
                                    transitionSpec = {
                                        (
                                            fadeIn(
                                                tween(
                                                    200,
                                                    easing = FastOutSlowInEasing,
                                                ),
                                            ) +
                                                scaleIn(
                                                    initialScale = 0.68f,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.58f,
                                                        stiffness = Spring.StiffnessMedium,
                                                    ),
                                                )
                                        ) togetherWith (
                                            fadeOut(tween(110)) +
                                                scaleOut(
                                                    targetScale = 0.78f,
                                                    animationSpec = tween(130),
                                                )
                                        )
                                    },
                                    label = "liquidSmartIcon",
                                ) { isSelected ->
                                    Icon(
                                        imageVector = if (isSelected) {
                                            item.selectedIcon
                                        } else {
                                            item.unselectedIcon
                                        },
                                        contentDescription = item.label,
                                        tint = tint,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            Text(
                                text = item.label,
                                color = tint.copy(alpha = labelAlpha),
                                fontSize = 10.sp,
                                fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Medium
                                },
                                letterSpacing = 0.12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
