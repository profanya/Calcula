package com.example.expressivecalculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CalculatorApp() }
    }
}

data class AppTheme(val name: String, val hue: Float)

val APP_THEMES = listOf(
    AppTheme("Зелёная", 122f),
    AppTheme("Синяя", 210f),
    AppTheme("Фиолетовая", 270f),
    AppTheme("Розовая", 330f),
    AppTheme("Красная", 0f),
    AppTheme("Оранжевая", 28f),
    AppTheme("Янтарная", 45f),
    AppTheme("Бирюзовая", 185f),
)

fun buildThemeColors(hue: Float): ColorScheme {
    fun norm(h: Float): Float {
        val m = h % 360f
        return if (m < 0f) m + 360f else m
    }
    fun c(h: Float, s: Float, l: Float): Color = Color.hsl(norm(h), s, l)

    return darkColorScheme(
        primary = c(hue, 0.55f, 0.72f),
        onPrimary = c(hue, 0.65f, 0.12f),
        primaryContainer = c(hue, 0.55f, 0.30f),
        onPrimaryContainer = c(hue, 0.60f, 0.88f),
        secondary = c(hue, 0.40f, 0.75f),
        onSecondary = c(hue, 0.50f, 0.15f),
        secondaryContainer = c(hue, 0.45f, 0.28f),
        onSecondaryContainer = c(hue, 0.50f, 0.90f),
        tertiary = c(hue + 35f, 0.45f, 0.72f),
        onTertiary = c(hue + 35f, 0.50f, 0.15f),
        tertiaryContainer = c(hue + 35f, 0.42f, 0.30f),
        onTertiaryContainer = c(hue + 35f, 0.50f, 0.90f),
        background = c(hue, 0.35f, 0.07f),
        onBackground = c(hue, 0.30f, 0.88f),
        surface = c(hue, 0.35f, 0.07f),
        onSurface = c(hue, 0.30f, 0.88f),
        surfaceVariant = c(hue, 0.25f, 0.20f),
        onSurfaceVariant = c(hue, 0.22f, 0.78f),
        outline = c(hue, 0.20f, 0.55f),
        outlineVariant = c(hue, 0.20f, 0.35f),
        error = Color(0xFFEF9A9A),
        onError = Color(0xFF4A0000),
        errorContainer = Color(0xFF8B0000),
        onErrorContainer = Color(0xFFFFCDD2),
        surfaceContainerLowest = c(hue, 0.35f, 0.04f),
        surfaceContainerLow = c(hue, 0.30f, 0.10f),
        surfaceContainer = c(hue, 0.30f, 0.13f),
        surfaceContainerHigh = c(hue, 0.28f, 0.17f),
        surfaceContainerHighest = c(hue, 0.28f, 0.21f),
    )
}

@Composable
fun CalculatorApp() {
    var themeIndex by rememberSaveable { mutableStateOf(0) }
    val scheme = remember(themeIndex) { buildThemeColors(APP_THEMES[themeIndex].hue) }

    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            CalculatorScreen(
                themeIndex = themeIndex,
                onThemeSelect = { themeIndex = it }
            )
        }
    }
}