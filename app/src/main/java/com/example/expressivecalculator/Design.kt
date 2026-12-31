package com.example.expressivecalculator

import androidx.compose.runtime.staticCompositionLocalOf

enum class DesignStyle { Regular, Glass }

val LocalDesignStyle = staticCompositionLocalOf { DesignStyle.Regular }