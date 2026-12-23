/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PanelGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF1D2530), Color(0xFF0E1218), Color(0xFF181E26)),
    start = Offset(0f, 0f),
    end = Offset(640f, 420f),
)

val PanelGradientSoft = Brush.linearGradient(
    colors = listOf(Color(0xFF171E27), Color(0xFF0B0E13)),
)

val KnobGradient = Brush.radialGradient(
    colors = listOf(Color(0xFF4C5866), Color(0xFF20272F), Color(0xFF0A0D11)),
    center = Offset(0.38f, 0.32f),
    radius = 1.1f,
)

val AmberGlow = Brush.linearGradient(
    colors = listOf(Color(0xFFFFD98A), Color(0xFFF2A71B), Color(0xFFB86F08)),
)

fun Modifier.radioCard(
    fill: Brush = PanelGradient,
    borderColor: Color = RadioBorder,
    radius: RoundedCornerShape = RoundedCornerShape(18.dp),
): Modifier = this
    .clip(radius)
    .background(fill, radius)
    .border(1.dp, borderColor, radius)
    .shadow(14.dp)

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = RadioAmber,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 4.dp, height = 20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Text(
                text = title.uppercase(),
                color = RadioText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        subtitle?.let {
            Text(it, color = RadioTextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp, start = 12.dp))
        }
    }
}

@Composable
fun Led(
    active: Boolean,
    color: Color = RadioGreen,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (active) color else Color(0xFF1B2129)),
        )
        if (label != null) {
            Text(label, color = if (active) color else RadioFaint, fontSize = 8.sp, letterSpacing = 0.8.sp)
        }
    }
}

@Composable
fun PhysicalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    color: Color = RadioBlue,
    enabled: Boolean = true,
) {
    val background = if (selected) {
        Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.45f)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF2A3440), Color(0xFF11161C)))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(1.dp, if (selected) color.copy(alpha = 0.9f) else RadioBorderBright, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) if (selected) Color.White else color else RadioFaint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
    }
}

val DigitalText = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    letterSpacing = 1.sp,
)