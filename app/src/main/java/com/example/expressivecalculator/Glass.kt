package com.example.expressivecalculator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.unit.dp

fun Modifier.liquidGlass(shape: Shape, strength: Float = 1f): Modifier = this
    .shadow(
        18.dp, shape, clip = false,
        ambientColor = Color.Black.copy(alpha = 0.55f),
        spotColor = Color.Black.copy(alpha = 0.55f)
    )
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f * strength),
                Color.White.copy(alpha = 0.03f * strength),
                Color.White.copy(alpha = 0.08f * strength)
            )
        )
    )
    .drawWithCache {
        val path = Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }
        val gloss = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.30f * strength), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.55f
        )
        val shade = Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f * strength)),
            startY = size.height * 0.5f,
            endY = size.height
        )
        onDrawBehind {
            drawPath(path, gloss)
            drawPath(path, shade)
        }
    }
    .border(
        width = 1.2.dp,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.70f * strength),
                Color.White.copy(alpha = 0.10f * strength),
                Color.White.copy(alpha = 0.40f * strength)
            )
        ),
        shape = shape
    )

fun Modifier.liquidGlassPill(shape: Shape, tint: Color, strength: Float = 1f): Modifier = this
    .shadow(
        10.dp, shape, clip = false,
        ambientColor = Color.Black.copy(alpha = 0.5f),
        spotColor = Color.Black.copy(alpha = 0.5f)
    )
    .clip(shape)
    .background(
        Brush.verticalGradient(
            0f to tint.copy(alpha = 0.96f),
            0.5f to tint.copy(alpha = 0.82f),
            1f to tint.copy(alpha = 0.62f)
        )
    )
    .drawWithCache {
        val path = Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }
        val gloss = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.55f * strength), Color.White.copy(alpha = 0.0f)),
            startY = 0f,
            endY = size.height * 0.48f
        )
        val shade = Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.25f * strength)),
            startY = size.height * 0.55f,
            endY = size.height
        )
        val edges = Brush.horizontalGradient(
            listOf(
                Color.White.copy(alpha = 0.20f * strength),
                Color.Transparent,
                Color.Transparent,
                Color.White.copy(alpha = 0.20f * strength)
            )
        )
        onDrawBehind {
            drawPath(path, gloss)
            drawPath(path, shade)
            drawRect(edges)
        }
    }
    .border(
        width = 1.3.dp,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.90f * strength),
                Color.White.copy(alpha = 0.15f * strength),
                Color.White.copy(alpha = 0.50f * strength)
            )
        ),
        shape = shape
    )