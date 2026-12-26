@file:Suppress("UNNECESSARY_SAFE_CALL")
package com.example.expressivecalculator

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Immutable
data class BottomBarItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun FloatingBottomBar(
    modifier: Modifier = Modifier,
    items: List<BottomBarItem>,
    pagerState: PagerState? = null,
    activeIndexFallback: Int = 0,
    onSelect: (Int) -> Unit,
) {
    if (items.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val lastIndex = items.lastIndex
    val scope = rememberCoroutineScope()

    val itemHeight = 52.dp
    val panelPadding = 6.dp
    val itemGap = 4.dp
    val panelHeight = itemHeight + panelPadding * 2

    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentPager by rememberUpdatedState(pagerState)

    val pillFraction = remember {
        mutableFloatStateOf((pagerState?.currentPage ?: activeIndexFallback).toFloat())
    }
    var barActive by remember { mutableStateOf(false) }
    var barDragging by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val velocityTracker = remember { VelocityTracker() }
    val pillShape = remember { RoundedCornerShape(percent = 50) }

    val pagerPage = pagerState?.currentPage ?: activeIndexFallback
    val pagerScrolling = pagerState?.isScrollInProgress ?: false

    LaunchedEffect(pagerPage, pagerScrolling, barActive, barDragging) {
        if (!barActive && !barDragging) {
            pillFraction.floatValue = pagerPage.toFloat()
        }
    }

    val dragVisualIndex by remember {
        derivedStateOf { pillFraction.floatValue.roundToInt().coerceIn(0, lastIndex) }
    }
    val selectedIndex = when {
        barActive -> dragVisualIndex
        pagerScrolling -> (pagerState?.targetPage ?: pagerPage).coerceIn(0, lastIndex)
        else -> pagerPage.coerceIn(0, lastIndex)
    }

    val pillScale by animateFloatAsState(
        targetValue = if (pressed || barDragging) 1.08f else 1f,
        animationSpec = spring(0.82f, Spring.StiffnessMediumLow),
        label = "pillScale"
    )

    val pillColor = cs.primary
    val selectedTint = cs.onPrimary
    val inactiveTint = cs.onSurfaceVariant

    fun settleTo(targetIdx: Int) {
        settleJob?.cancel()
        barActive = true
        settleJob = scope.launch {
            currentOnSelect(targetIdx)
            val anim = Animatable(pillFraction.floatValue)
            anim.animateTo(
                targetValue = targetIdx.toFloat(),
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
            ) { pillFraction.floatValue = value }
            val ps = currentPager
            if (ps != null) {
                snapshotFlow { ps.currentPage to ps.isScrollInProgress }
                    .first { (page, scrolling) -> !scrolling && page == targetIdx }
            }
            pillFraction.floatValue = (currentPager?.currentPage ?: targetIdx).toFloat()
            barActive = false
            barDragging = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(panelHeight),
            shape = pillShape,
            color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
            tonalElevation = 2.dp
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val itemWidth = ((maxWidth - panelPadding * 2 - itemGap * (items.size - 1)) / items.size)
                    .coerceAtLeast(1.dp)
                val stepPx = with(density) { (itemWidth + itemGap).toPx() }
                val shadowPx = with(density) { 5.dp.toPx() }

                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(panelPadding)
                        .pointerInput(items.size, stepPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                pressed = true
                                val startX = down.position.x
                                val startFraction = if (barActive) {
                                    pillFraction.floatValue
                                } else {
                                    val ps = currentPager
                                    if (ps != null) {
                                        (ps.currentPage + ps.currentPageOffsetFraction)
                                            .coerceIn(0f, lastIndex.toFloat())
                                    } else pillFraction.floatValue
                                }
                                var rawDx = 0f
                                var started = false
                                velocityTracker.resetTracking()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    rawDx = change.position.x - startX
                                    if (!started && abs(rawDx) > viewConfiguration.touchSlop) {
                                        started = true
                                        settleJob?.cancel()
                                        barActive = true
                                        barDragging = true
                                        pillFraction.floatValue = startFraction
                                    }
                                    if (started) {
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val slop = viewConfiguration.touchSlop
                                        val adjusted = rawDx - (if (rawDx > 0f) slop else -slop)
                                        val newFraction = (startFraction + adjusted / stepPx)
                                            .coerceIn(0f, lastIndex.toFloat())
                                        pillFraction.floatValue = newFraction
                                    }
                                }
                                if (started) {
                                    val velocity = velocityTracker.calculateVelocity().x
                                    val currentFraction = pillFraction.floatValue
                                    val ps = currentPager
                                    val pageNow = ps?.currentPage ?: activeIndexFallback
                                    val targetIdx = when {
                                        velocity > 900f -> floor(currentFraction).toInt() + 1
                                        velocity < -900f -> ceil(currentFraction).toInt() - 1
                                        else -> currentFraction.roundToInt()
                                    }.coerceIn(0, lastIndex)
                                    barDragging = false
                                    if (targetIdx != pageNow) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    settleTo(targetIdx)
                                } else {
                                    barDragging = false
                                }
                                pressed = false
                            }
                        }
                ) {
                    Box(
                        Modifier
                            .width(itemWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val fraction = if (barActive) {
                                    pillFraction.floatValue
                                } else {
                                    val ps = pagerState
                                    if (ps != null) {
                                        (ps.currentPage + ps.currentPageOffsetFraction)
                                            .coerceIn(0f, lastIndex.toFloat())
                                    } else pillFraction.floatValue
                                }
                                translationX = fraction * stepPx
                                scaleX = pillScale
                                scaleY = pillScale
                                shape = pillShape
                                clip = true
                                shadowElevation = shadowPx
                            }
                            .background(pillColor)
                    )

                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(itemGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { idx, item ->
                            NavItemView(
                                item = item,
                                selected = idx == selectedIndex,
                                selectedTint = selectedTint,
                                inactiveTint = inactiveTint,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = {
                                    if (idx != selectedIndex) {
                                        settleJob?.cancel()
                                        barActive = false
                                        barDragging = false
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentOnSelect(idx)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingVerticalBar(
    modifier: Modifier = Modifier,
    items: List<BottomBarItem>,
    pagerState: PagerState? = null,
    activeIndexFallback: Int = 0,
    onSelect: (Int) -> Unit,
) {
    if (items.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val lastIndex = items.lastIndex
    val scope = rememberCoroutineScope()

    val panelPadding = 6.dp
    val itemGap = 4.dp
    val pillShape = remember { RoundedCornerShape(percent = 50) }

    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentPager by rememberUpdatedState(pagerState)

    val pagerPage = pagerState?.currentPage ?: activeIndexFallback
    val pagerScrolling = pagerState?.isScrollInProgress ?: false

    val pillFraction = remember { mutableFloatStateOf(pagerPage.toFloat()) }
    var barActive by remember { mutableStateOf(false) }
    var barDragging by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val velocityTracker = remember { VelocityTracker() }

    LaunchedEffect(pagerPage, pagerScrolling, barActive, barDragging) {
        if (!barActive && !barDragging) pillFraction.floatValue = pagerPage.toFloat()
    }

    val dragVisualIndex by remember {
        derivedStateOf { pillFraction.floatValue.roundToInt().coerceIn(0, lastIndex) }
    }
    val selectedIndex = when {
        barActive -> dragVisualIndex
        pagerScrolling -> (pagerState?.targetPage ?: pagerPage).coerceIn(0, lastIndex)
        else -> pagerPage.coerceIn(0, lastIndex)
    }

    val pillScale by animateFloatAsState(
        targetValue = if (pressed || barDragging) 1.06f else 1f,
        animationSpec = spring(0.82f, Spring.StiffnessMediumLow),
        label = "vPillScale"
    )

    val selectedTint = cs.onPrimary
    val inactiveTint = cs.onSurfaceVariant

    fun settleTo(targetIdx: Int) {
        settleJob?.cancel()
        barActive = true
        settleJob = scope.launch {
            currentOnSelect(targetIdx)
            val anim = Animatable(pillFraction.floatValue)
            anim.animateTo(
                targetValue = targetIdx.toFloat(),
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
            ) { pillFraction.floatValue = value }
            val ps = currentPager
            if (ps != null) {
                snapshotFlow { ps.currentPage to ps.isScrollInProgress }
                    .first { (page, scrolling) -> !scrolling && page == targetIdx }
            }
            pillFraction.floatValue = (currentPager?.currentPage ?: targetIdx).toFloat()
            barActive = false
            barDragging = false
        }
    }

    Surface(
        modifier = modifier.width(96.dp).fillMaxHeight(),
        shape = pillShape,
        color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
        shadowElevation = 8.dp,
        tonalElevation = 2.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val itemHeight = ((maxHeight - panelPadding * 2 - itemGap * (items.size - 1)) / items.size)
                .coerceAtLeast(1.dp)
            val stepPx = with(density) { (itemHeight + itemGap).toPx() }
            val shadowPx = with(density) { 5.dp.toPx() }

            Box(
                Modifier
                    .fillMaxSize()
                    .padding(panelPadding)
                    .pointerInput(items.size, stepPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            pressed = true
                            val startY = down.position.y
                            val startFraction = if (barActive) {
                                pillFraction.floatValue
                            } else {
                                val ps = currentPager
                                if (ps != null) {
                                    (ps.currentPage + ps.currentPageOffsetFraction)
                                        .coerceIn(0f, lastIndex.toFloat())
                                } else pillFraction.floatValue
                            }
                            var rawDy = 0f
                            var started = false
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                rawDy = change.position.y - startY
                                if (!started && abs(rawDy) > viewConfiguration.touchSlop) {
                                    started = true
                                    settleJob?.cancel()
                                    barActive = true
                                    barDragging = true
                                    pillFraction.floatValue = startFraction
                                }
                                if (started) {
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val slop = viewConfiguration.touchSlop
                                    val adjusted = rawDy - (if (rawDy > 0f) slop else -slop)
                                    val newFraction = (startFraction + adjusted / stepPx)
                                        .coerceIn(0f, lastIndex.toFloat())
                                    pillFraction.floatValue = newFraction
                                }
                            }
                            if (started) {
                                val velocity = velocityTracker.calculateVelocity().y
                                val currentFraction = pillFraction.floatValue
                                val ps = currentPager
                                val pageNow = ps?.currentPage ?: activeIndexFallback
                                val targetIdx = when {
                                    velocity > 900f -> floor(currentFraction).toInt() + 1
                                    velocity < -900f -> ceil(currentFraction).toInt() - 1
                                    else -> currentFraction.roundToInt()
                                }.coerceIn(0, lastIndex)
                                barDragging = false
                                if (targetIdx != pageNow) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                settleTo(targetIdx)
                            } else {
                                barDragging = false
                            }
                            pressed = false
                        }
                    }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            val fraction = if (barActive) {
                                pillFraction.floatValue
                            } else {
                                val ps = pagerState
                                if (ps != null) {
                                    (ps.currentPage + ps.currentPageOffsetFraction)
                                        .coerceIn(0f, lastIndex.toFloat())
                                } else pillFraction.floatValue
                            }
                            translationY = fraction * stepPx
                            scaleX = pillScale
                            scaleY = pillScale
                            shape = pillShape
                            clip = true
                            shadowElevation = shadowPx
                        }
                        .background(cs.primary)
                )

                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(itemGap)
                ) {
                    items.forEachIndexed { idx, item ->
                        NavItemViewVertical(
                            item = item,
                            selected = idx == selectedIndex,
                            selectedTint = selectedTint,
                            inactiveTint = inactiveTint,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            onClick = {
                                if (idx != selectedIndex) {
                                    settleJob?.cancel()
                                    barActive = false
                                    barDragging = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(idx)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItemView(
    item: BottomBarItem,
    selected: Boolean,
    selectedTint: Color,
    inactiveTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val itemShape = remember { RoundedCornerShape(percent = 50) }
    val tint by animateColorAsState(
        targetValue = if (selected) selectedTint else inactiveTint,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "navTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(0.7f, Spring.StiffnessMediumLow),
        label = "iconScale"
    )

    Box(
        modifier = modifier
            .graphicsLayer { shape = itemShape; clip = true }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier.size(22.dp).graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NavItemViewVertical(
    item: BottomBarItem,
    selected: Boolean,
    selectedTint: Color,
    inactiveTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val itemShape = remember { RoundedCornerShape(percent = 50) }
    val tint by animateColorAsState(
        targetValue = if (selected) selectedTint else inactiveTint,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "vNavTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(0.7f, Spring.StiffnessMediumLow),
        label = "vIconScale"
    )

    Box(
        modifier = modifier
            .graphicsLayer { shape = itemShape; clip = true }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier.size(20.dp).graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
