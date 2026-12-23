/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Icom IC-7300 Mk2-inspired palette, kept generic to GlobalSDR.
val RadioBlack = Color(0xFF07090C)
val RadioPanel = Color(0xFF11161D)
val RadioPanelHigh = Color(0xFF1A212A)
val RadioPanelLow = Color(0xFF0B0E13)
val RadioBorder = Color(0xFF2B3440)
val RadioBorderBright = Color(0xFF3E4A58)
val RadioText = Color(0xFFE9EFF5)
val RadioTextDim = Color(0xFF9BA8B4)
val RadioFaint = Color(0xFF63707D)
val RadioAmber = Color(0xFFFFC857)
val RadioAmberHot = Color(0xFFFFE2A0)
val RadioAmberDim = Color(0xFFB8862E)
val RadioBlue = Color(0xFF4CC9FF)
val RadioBlueBright = Color(0xFF9BE9FF)
val RadioBlueDim = Color(0xFF1B6F93)
val RadioGreen = Color(0xFF38FF8A)
val RadioGreenDim = Color(0xFF1B8F5B)
val RadioRed = Color(0xFFFF5A5A)
val RadioRedDim = Color(0xFF8F2B2B)

private val RadioColors = darkColorScheme(
    primary = RadioBlue,
    onPrimary = Color(0xFF00131F),
    secondary = RadioGreen,
    onSecondary = Color(0xFF00140A),
    tertiary = RadioAmber,
    background = RadioBlack,
    surface = RadioPanel,
    surfaceVariant = RadioPanelHigh,
    onError = RadioRed,
    error = RadioRed,
    outline = RadioBorder,
)

@Composable
fun GlobalSdrTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    // The radio face is dark by design; dynamic colour would fight the
    // instrument palette, so it stays off unless a caller explicitly opts in.
    MaterialTheme(
        colorScheme = RadioColors,
        content = content,
    )
}