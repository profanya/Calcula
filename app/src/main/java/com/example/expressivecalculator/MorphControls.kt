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
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Анимация «круг <-> квадрат» на нажатие для любого элемента:
 * в покое 50% (круг/капсула), при нажатии 16% (скруглённый квадрат),
 * плюс короткий импульс при сверхбыстром тапе.
 */
@Composable
fun MorphPressContainer(
    modifier: Modifier = Modifier,
    restCorner: Float = 50f,
    pressedCorner: Float = 16f,
    pressedColor: Color,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scope = rememberCoroutineScope()
    val corner = remember { Animatable(restCorner) }
    var pulse by remember { mutableStateOf(false) }

    LaunchedEffect(pressed, pulse) {
        if (pressed || pulse) {
            corner.animateTo(pressedCorner, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium))
        } else {
            corner.animateTo(restCorner, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
        }
    }

    val active = pressed || pulse
    val bg by animateColorAsState(
        targetValue = if (active) pressedColor else Color.Transparent,
        animationSpec = tween(120),
        label = "pressBg"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                shape = RoundedCornerShape(percent = corner.value.roundToInt())
                clip = true
            }
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) {
                onClick()
                val distRest = abs(corner.value - restCorner)
                val distPressed = abs(corner.value - pressedCorner)
                if (distRest <= distPressed) {
                    scope.launch {
                        pulse = true
                        delay(90)
                        pulse = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Сегментная панель с пилюлей: активный сегмент подсвечен пилюлей,
 * пилюля плавно едет при тапе и при горизонтальном драге.
 * Каждый сегмент также даёт морфинг «круг <-> квадрат» при нажатии.
 */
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

    val safeSelected = selectedIndex.coerceIn(0, lastIndex)
    val pillFraction = remember { mutableFloatStateOf(safeSelected.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val velocityTracker = remember { VelocityTracker() }
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(safeSelected, dragging, settling) {
        if (!dragging && !settling) {
            pillFraction.floatValue = safeSelected.toFloat()
        }
    }

    val dragVisual by remember {
        derivedStateOf { pillFraction.floatValue.roundToInt().coerceIn(0, lastIndex) }
    }
    val activeIndex = if (dragging) dragVisual else safeSelected

    val pillScale by animateFloatAsState(
        targetValue = if (pressed || dragging) 1.05f else 1f,
        animationSpec = spring(0.82f, Spring.StiffnessMediumLow),
        label = "pillSelScale"
    )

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

    Surface(
        modifier = modifier.height(height),
        shape = pillShape,
        color = cs.surfaceContainerHigh,
        tonalElevation = 1.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelPadding = 6.dp
            val itemWidth = ((maxWidth - panelPadding * 2) / options.size).coerceAtLeast(1.dp)
            val stepPx = with(density) { itemWidth.toPx() }

            Box(
                Modifier
                    .fillMaxSize()
                    .padding(panelPadding)
                    .pointerInput(options.size, stepPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pressed = true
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
                            pressed = false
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
                            clip = true
                        }
                        .background(cs.primary)
                )

                Row(Modifier.fillMaxSize()) {
                    options.forEachIndexed { idx, label ->
                        val active = idx == activeIndex
                        val tint by animateColorAsState(
                            targetValue = if (active) cs.onPrimary else cs.onSurfaceVariant,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "pillSelTint$idx"
                        )
                        MorphPressContainer(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            pressedColor = if (active) cs.onPrimary.copy(alpha = 0.18f)
                                           else cs.primaryContainer.copy(alpha = 0.5f),
                            onClick = {
                                if (idx != safeSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    settleTo(idx)
                                }
                            }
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