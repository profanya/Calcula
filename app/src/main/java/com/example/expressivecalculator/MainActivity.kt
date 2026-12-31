package com.example.expressivecalculator

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        val initialPage = intent?.data
            ?.takeIf { it.scheme == "calcula" }
            ?.lastPathSegment
            ?.toIntOrNull()
            ?: 0
        setContent { CalculatorApp(initialPage) }
    }
}

data class AppTheme(val hue: Float)

val APP_THEMES = listOf(
    AppTheme(122f),
    AppTheme(210f),
    AppTheme(270f),
    AppTheme(330f),
    AppTheme(0f),
    AppTheme(28f),
    AppTheme(45f),
    AppTheme(185f),
    AppTheme(-1f)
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
        surfaceContainerHighest = c(hue, 0.28f, 0.21f)
    )
}

@Composable
fun CalculatorApp(initialPage: Int = 0) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("calc_prefs", Context.MODE_PRIVATE) }

    var onboarded by rememberSaveable { mutableStateOf(prefs.getBoolean("onboarded", false)) }
    var lang by rememberSaveable { mutableStateOf(prefs.getString("lang", "ru") ?: "ru") }
    var designIndex by rememberSaveable { mutableStateOf(prefs.getInt("design_style", 0).coerceIn(0, 1)) }
    var autoUpdate by rememberSaveable { mutableStateOf(prefs.getBoolean("auto_update", true)) }
    var beta by rememberSaveable { mutableStateOf(prefs.getBoolean("beta", false)) }
    var themeIndex by rememberSaveable {
        mutableStateOf(prefs.getInt("theme_index", 0).coerceIn(0, APP_THEMES.lastIndex))
    }

    val strings = remember(lang) { if (lang == "en") EnStrings else RuStrings }
    val design = if (designIndex == 1) DesignStyle.Glass else DesignStyle.Regular
    val hue = APP_THEMES[themeIndex].hue
    val scheme = remember(themeIndex) {
        if (hue < 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(ctx)
        } else {
            buildThemeColors(if (hue < 0f) 122f else hue)
        }
    }

    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalDesignStyle provides design
    ) {
        MaterialTheme(colorScheme = scheme) {
            val content: @Composable () -> Unit = {
                if (!onboarded) {
                    OnboardingScreen(
                        lang = lang,
                        onLangChange = { lang = it },
                        designIndex = designIndex,
                        onDesignChange = { designIndex = it },
                        autoUpdate = autoUpdate,
                        onAutoUpdateChange = { autoUpdate = it },
                        onDone = {
                            prefs.edit()
                                .putString("lang", lang)
                                .putInt("design_style", designIndex)
                                .putBoolean("auto_update", autoUpdate)
                                .putBoolean("onboarded", true)
                                .apply()
                            onboarded = true
                            if (autoUpdate && !UpdateChecker.hasInstallPermission(ctx)) {
                                UpdateChecker.requestInstallPermission(ctx)
                            }
                        }
                    )
                } else {
                    CalculatorScreen(
                        themeIndex = themeIndex,
                        onThemeSelect = {
                            themeIndex = it
                            prefs.edit().putInt("theme_index", it).apply()
                        },
                        initialPage = initialPage,
                        lang = lang,
                        onLangSelect = {
                            lang = it
                            prefs.edit().putString("lang", it).apply()
                        },
                        autoUpdate = autoUpdate,
                        onAutoUpdateChange = {
                            autoUpdate = it
                            prefs.edit().putBoolean("auto_update", it).apply()
                        },
                        beta = beta,
                        onBetaChange = {
                            beta = it
                            prefs.edit().putBoolean("beta", it).apply()
                        },
                        onDesignSelect = {
                            designIndex = it
                            prefs.edit().putInt("design_style", it).apply()
                        }
                    )
                }
            }

            if (design == DesignStyle.Glass) {
                Box(Modifier.fillMaxSize()) {
                    GlassBackground(Modifier.fillMaxSize())
                    Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
                        content()
                    }
                }
            } else {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    content()
                }
            }
        }
    }
}