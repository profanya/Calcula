package com.example.expressivecalculator

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun PillSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp
) {
    if (options.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val lastIndex = options.lastIndex
    val scope = rememberCoroutineScope()
    val design = LocalDesignStyle.current
    val glass = design == DesignStyle.Glass

    val safeSelected = selectedIndex.coerceIn(0, lastIndex)
    val pillFraction = remember { mutableFloatStateOf(safeSelected.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var pressed by remember { mutableStateOf(false) }
    val velocityTracker = remember { VelocityTracker() }
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(safeSelected) {
        if (!dragging && !settling) pillFraction.floatValue = safeSelected.toFloat()
    }

    val dragVisual by remember {
        derivedStateOf { pillFraction.floatValue.roundToInt().coerceIn(0, lastIndex) }
    }
    val activeIndex = if (dragging) dragVisual else safeSelected

    val pillScale by animateFloatAsState(
        targetValue = if (pressed || dragging || settling) 1.06f else 1f,
        animationSpec = spring(0.82f, Spring.StiffnessMediumLow),
        label = "pillSelScale"
    )

    val pillColor = cs.primary
    val activeTint = cs.onPrimary
    val inactiveTint = cs.onSurfaceVariant

    fun settleTo(idx: Int) {
        settleJob?.cancel()
        settling = true
        settleJob = scope.launch {
            currentOnSelect(idx)
            val anim = Animatable(pillFraction.floatValue)
            anim.animateTo(
                targetValue = idx.toFloat(),
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ) { pillFraction.floatValue = value }
            pillFraction.floatValue = idx.toFloat()
            settling = false
        }
    }

    val panelMod = modifier
        .height(height)
        .then(if (glass) Modifier.liquidGlass(pillShape, 1f) else Modifier)

    Surface(
        modifier = panelMod,
        shape = pillShape,
        color = if (glass) Color.Transparent else cs.surfaceContainerHigh,
        tonalElevation = 1.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelPadding = 6.dp
            val gap = 4.dp
            val itemWidth = ((maxWidth - panelPadding * 2 - gap * (options.size - 1)) / options.size).coerceAtLeast(1.dp)
            val stepPx = with(density) { (itemWidth + gap).toPx() }

            Box(
                Modifier
                    .fillMaxSize()
                    .padding(panelPadding)
                    .pointerInput(options.size, stepPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pressed = true
                            try {
                                val startX = down.position.x
                                val startFraction = pillFraction.floatValue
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
                                        settling = false
                                        dragging = true
                                    }
                                    if (started) {
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val slop = viewConfiguration.touchSlop
                                        val adjusted = rawDx - (if (rawDx > 0f) slop else -slop)
                                        pillFraction.floatValue =
                                            (startFraction + adjusted / stepPx).coerceIn(0f, lastIndex.toFloat())
                                    }
                                }
                                if (started) {
                                    val velocity = velocityTracker.calculateVelocity().x
                                    val currentFraction = pillFraction.floatValue
                                    val targetIdx = when {
                                        velocity > 900f -> floor(currentFraction).toInt() + 1
                                        velocity < -900f -> ceil(currentFraction).toInt() - 1
                                        else -> currentFraction.roundToInt()
                                    }.coerceIn(0, lastIndex)
                                    dragging = false
                                    if (targetIdx != safeSelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    settleTo(targetIdx)
                                } else {
                                    dragging = false
                                }
                            } finally {
                                dragging = false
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
                            translationX = pillFraction.floatValue * stepPx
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
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    options.forEachIndexed { idx, label ->
                        val active = idx == activeIndex
                        val tint = if (active) activeTint else inactiveTint
                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(interactionSource = interaction, indication = null) {
                                    val exact = idx == safeSelected && abs(pillFraction.floatValue - idx) < 0.001f && !settling
                                    if (!exact) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        settleTo(idx)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}