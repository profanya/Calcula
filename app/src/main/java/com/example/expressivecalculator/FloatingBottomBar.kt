@file:Suppress("UNNECESSARY_SAFE_CALL")

package com.example.expressivecalculator

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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

private fun pagerFractionOf(ps: PagerState?): Float =
    if (ps != null) ps.currentPage + ps.currentPageOffsetFraction else 0f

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
    val currentPager by rememberUpdatedState(pagerState)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val velocityTracker = remember { VelocityTracker() }
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val design = LocalDesignStyle.current
    val glass = design == DesignStyle.Glass

    val initialFraction = (pagerState?.currentPage ?: activeIndexFallback).toFloat()
    var dragFraction by remember { mutableFloatStateOf(initialFraction) }
    var barDragging by remember { mutableStateOf(false) }
    var pendingTarget by remember { mutableStateOf<Int?>(null) }
    var pressed by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val pagerPage = pagerState?.currentPage ?: activeIndexFallback
    val pagerScrolling = pagerState?.isScrollInProgress ?: false

    LaunchedEffect(pagerPage, pagerScrolling, pendingTarget) {
        val target = pendingTarget
        if (!barDragging && target != null && pagerState != null && !pagerScrolling && pagerPage == target) {
            dragFraction = target.toFloat()
            pendingTarget = null
        }
    }

    val selectedPage by remember(pagerState) {
        derivedStateOf {
            pagerState?.currentPage?.coerceIn(0, lastIndex) ?: activeIndexFallback.coerceIn(0, lastIndex)
        }
    }
    val dragIndex by remember {
        derivedStateOf { dragFraction.roundToInt().coerceIn(0, lastIndex) }
    }
    val activeIndex by remember {
        derivedStateOf {
            when {
                barDragging -> dragIndex
                pendingTarget != null -> pendingTarget!!
                else -> selectedPage
            }
        }
    }

    val pillScale by animateFloatAsState(
        targetValue = if (pressed || barDragging) 1.08f else 1f,
        animationSpec = spring(0.82f, Spring.StiffnessMediumLow),
        label = "pillScale"
    )

    val pillColor = cs.primary
    val activeTint = cs.onPrimary
    val inactiveTint = cs.onSurfaceVariant

    fun finishDrag(targetIdx: Int) {
        val target = targetIdx.coerceIn(0, lastIndex)
        settleJob?.cancel()
        pendingTarget = target
        settleJob = scope.launch {
            val anim = androidx.compose.animation.core.Animatable(dragFraction)
            anim.animateTo(target.toFloat(), spring(0.82f, Spring.StiffnessMediumLow)) { dragFraction = value }
            val ps = currentPager
            if (ps != null) {
                snapshotFlow { ps.currentPage to ps.isScrollInProgress }
                    .first { (page, scrolling) -> !scrolling && page == target }
            }
            dragFraction = target.toFloat()
            pendingTarget = null
        }
    }

    val itemHeight = 52.dp
    val panelPadding = 6.dp
    val itemGap = 4.dp
    val panelHeight = itemHeight + panelPadding * 2

    val panelMod = Modifier
        .fillMaxWidth()
        .height(panelHeight)
        .then(if (glass) Modifier.liquidGlass(pillShape, 1f) else Modifier)

    Box(
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = panelMod,
            shape = pillShape,
            color = if (glass) Color.Transparent else cs.surfaceContainerHigh.copy(alpha = 0.96f),
            shadowElevation = if (glass) 0.dp else 8.dp,
            tonalElevation = 2.dp
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val itemWidth = ((maxWidth - panelPadding * 2 - itemGap * (items.size - 1)) / items.size).coerceAtLeast(1.dp)
                val stepPx = with(density) { (itemWidth + itemGap).toPx() }

                Box(
                    Modifier.fillMaxSize().padding(panelPadding).pointerInput(items.size, stepPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pressed = true
                            try {
                                val startX = down.position.x
                                val startFraction = if (barDragging || pendingTarget != null) dragFraction
                                                    else pagerFractionOf(currentPager).coerceIn(0f, lastIndex.toFloat())
                                dragFraction = startFraction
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
                                        pendingTarget = null
                                        barDragging = true
                                    }
                                    if (started) {
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val slop = viewConfiguration.touchSlop
                                        val adjusted = rawDx - if (rawDx > 0f) slop else -slop
                                        dragFraction = (startFraction + adjusted / stepPx).coerceIn(0f, lastIndex.toFloat())
                                    }
                                }
                                if (started) {
                                    val velocity = velocityTracker.calculateVelocity().x
                                    val cur = dragFraction
                                    val target = when {
                                        velocity > 900f -> floor(cur).toInt() + 1
                                        velocity < -900f -> ceil(cur).toInt() - 1
                                        else -> cur.roundToInt()
                                    }.coerceIn(0, lastIndex)
                                    barDragging = false
                                    val psPage = currentPager?.currentPage ?: activeIndexFallback
                                    if (target != psPage) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    currentOnSelect(target)
                                    finishDrag(target)
                                } else {
                                    barDragging = false
                                }
                            } finally {
                                barDragging = false
                                pressed = false
                            }
                        }
                    }
                ) {
                    Box(
                        Modifier
                            .width(itemWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val frac = if (barDragging || pendingTarget != null) dragFraction
                                           else pagerFractionOf(pagerState).coerceIn(0f, lastIndex.toFloat())
                                translationX = frac * stepPx
                                scaleX = pillScale
                                scaleY = pillScale
                                shape = pillShape
                                clip = !glass
                            }
                            .then(
                                if (glass) Modifier.liquidGlassPill(pillShape, pillColor)
                                else Modifier.background(pillColor)
                            )
                    )

                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(itemGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { idx, item ->
                            NavItemView(
                                item = item,
                                selected = idx == activeIndex,
                                selectedTint = activeTint,
                                inactiveTint = inactiveTint,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = {
                                    if (idx != activeIndex) {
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
    val currentPager by rememberUpdatedState(pagerState)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val velocityTracker = remember { VelocityTracker() }
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val design = LocalDesignStyle.current
    val glass = design == DesignStyle.Glass

    val initialFraction = (pagerState?.currentPage ?: activeIndexFallback).toFloat()
    var dragFraction by remember { mutableFloatStateOf(initialFraction) }
    var barDragging by remember { mutableStateOf(false) }
    var pendingTarget by remember { mutableStateOf<Int?>(null) }
    var pressed by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val pagerPage = pagerState?.currentPage ?: activeIndexFallback
    val pagerScrolling = pagerState?.isScrollInProgress ?: false

    LaunchedEffect(pagerPage, pagerScrolling, pendingTarget) {
        val target = pendingTarget
        if (!barDragging && target != null && pagerState != null && !pagerScrolling && pagerPage == target) {
            dragFraction = target.toFloat()
            pendingTarget = null
        }
    }

    val selectedPage by remember(pagerState) {
        derivedStateOf {
            pagerState?.currentPage?.coerceIn(0, lastIndex) ?: activeIndexFallback.coerceIn(0, lastIndex)
        }
    }
    val dragIndex by remember {
        derivedStateOf { dragFraction.roundToInt().coerceIn(0, lastIndex) }
    }
    val activeIndex by remember {
        derivedStateOf {
            when {
                barDragging -> dragIndex
                pendingTarget != null -> pendingTarget!!
                else -> selectedPage
            }
        }
    }

    val pillScale by animateFloatAsState(
        targetValue = if (pressed || barDragging) 1.06f else 1f,
        animationSpec = spring(0.82f, Spring.StiffnessMediumLow),
        label = "vPillScale"
    )

    val pillColor = cs.primary
    val activeTint = cs.onPrimary
    val inactiveTint = cs.onSurfaceVariant

    fun finishDrag(targetIdx: Int) {
        val target = targetIdx.coerceIn(0, lastIndex)
        settleJob?.cancel()
        pendingTarget = target
        settleJob = scope.launch {
            val anim = androidx.compose.animation.core.Animatable(dragFraction)
            anim.animateTo(target.toFloat(), spring(0.82f, Spring.StiffnessMediumLow)) { dragFraction = value }
            val ps = currentPager
            if (ps != null) {
                snapshotFlow { ps.currentPage to ps.isScrollInProgress }
                    .first { (page, scrolling) -> !scrolling && page == target }
            }
            dragFraction = target.toFloat()
            pendingTarget = null
        }
    }

    val itemSize = 44.dp
    val panelPadding = 6.dp
    val itemGap = 4.dp
    val totalHeight = itemSize * items.size + itemGap * (items.size - 1) + panelPadding * 2

    val panelMod = Modifier
        .width(56.dp)
        .height(totalHeight)
        .then(if (glass) Modifier.liquidGlass(pillShape, 1f) else Modifier)

    Surface(
        modifier = panelMod,
        shape = pillShape,
        color = if (glass) Color.Transparent else cs.surfaceContainerHigh.copy(alpha = 0.95f),
        shadowElevation = if (glass) 0.dp else 10.dp,
        tonalElevation = 2.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val stepPx = with(density) { (itemSize + itemGap).toPx() }

            Box(
                Modifier.fillMaxSize().padding(panelPadding).pointerInput(items.size, stepPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        pressed = true
                        try {
                            val startY = down.position.y
                            val startFraction = if (barDragging || pendingTarget != null) dragFraction
                                                else pagerFractionOf(currentPager).coerceIn(0f, lastIndex.toFloat())
                            dragFraction = startFraction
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
                                    pendingTarget = null
                                    barDragging = true
                                }
                                if (started) {
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val slop = viewConfiguration.touchSlop
                                    val adjusted = rawDy - if (rawDy > 0f) slop else -slop
                                    dragFraction = (startFraction + adjusted / stepPx).coerceIn(0f, lastIndex.toFloat())
                                }
                            }
                            if (started) {
                                val velocity = velocityTracker.calculateVelocity().y
                                val cur = dragFraction
                                val target = when {
                                    velocity > 900f -> floor(cur).toInt() + 1
                                    velocity < -900f -> ceil(cur).toInt() - 1
                                    else -> cur.roundToInt()
                                }.coerceIn(0, lastIndex)
                                barDragging = false
                                val psPage = currentPager?.currentPage ?: activeIndexFallback
                                if (target != psPage) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                currentOnSelect(target)
                                finishDrag(target)
                            } else {
                                barDragging = false
                            }
                        } finally {
                            barDragging = false
                            pressed = false
                        }
                    }
                }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemSize)
                        .graphicsLayer {
                            val frac = if (barDragging || pendingTarget != null) dragFraction
                                       else pagerFractionOf(pagerState).coerceIn(0f, lastIndex.toFloat())
                            translationY = frac * stepPx
                            scaleX = pillScale
                            scaleY = pillScale
                            shape = pillShape
                            clip = !glass
                        }
                        .then(
                            if (glass) Modifier.liquidGlassPill(pillShape, pillColor)
                            else Modifier.background(pillColor)
                        )
                )

                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(itemGap)) {
                    items.forEachIndexed { idx, item ->
                        NavItemViewVerticalIcon(
                            item = item,
                            selected = idx == activeIndex,
                            selectedTint = activeTint,
                            inactiveTint = inactiveTint,
                            modifier = Modifier.fillMaxWidth().height(itemSize),
                            onClick = {
                                if (idx != activeIndex) {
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
    Box(
        modifier = modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(item.icon, item.label, tint = if (selected) selectedTint else inactiveTint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(1.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) selectedTint else inactiveTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NavItemViewVerticalIcon(
    item: BottomBarItem,
    selected: Boolean,
    selectedTint: Color,
    inactiveTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(item.icon, item.label, tint = if (selected) selectedTint else inactiveTint, modifier = Modifier.size(22.dp))
    }
}