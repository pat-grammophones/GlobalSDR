/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Control-menu palette: dark navy panels, blue buttons, yellow active text. */
val RadioNavy = Color(0xFF1A1A5E)
val RadioNavyLight = Color(0xFF26266E)
val RadioNavyDeep = Color(0xFF101038)
val MenuActiveBlue = Color(0xFF2F6BFF)
val MenuActiveYellow = Color(0xFFFFD93B)

/**
     * Hardware-key style used by the receiver panels: compact, uniform height,
     * rectangular key with a thin bezel, uppercase label and a yellow active
     * state. This follows the FT-450D front-panel key language while staying
     * smaller than the physical keys so the waterfall keeps the screen.
     */
@Composable
fun RadioKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    fontSize: TextUnit = 9.sp,
) {
    val backgroundModifier =
        if (selected) Modifier.background(MenuActiveBlue) else Modifier.background(brushNavyButton())
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .then(backgroundModifier)
            .border(
                1.dp,
                if (selected) MenuActiveYellow else Color(0xFF3A3A8C),
                RoundedCornerShape(4.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            color = when {
                !enabled -> Color(0xFF7A7AAA)
                selected -> MenuActiveYellow
                else -> Color.White
            },
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun MenuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    fontSize: TextUnit = 9.sp,
) {
    RadioKey(
        text = text,
        onClick = onClick,
        modifier = modifier,
        selected = selected,
        enabled = enabled,
        fontSize = fontSize,
    )
}

private fun brushNavyButton() =
    androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(RadioNavyLight, RadioNavyDeep),
    )

@Composable
fun MenuSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    accent: Color = RadioAmber,
    subtitle: String? = null,
    contentModifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(brushNavyPanel())
            .border(1.dp, Color(0xFF3A3A8C), RoundedCornerShape(18.dp))
            .padding(10.dp),
    ) {
        Row(
            modifier = if (onToggle != null) Modifier.fillMaxWidth().clickable { onToggle() } else Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 5.dp, height = 22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Text(
                text = title.uppercase(),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.weight(1f),
            )
            if (onToggle != null) {
                Text(
                    text = if (expanded) "▾" else "▸",
                    color = MenuActiveYellow,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        subtitle?.let {
            Text(it, color = Color(0xFFB9B9E0), fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp, start = 14.dp))
        }
        if (expanded && onToggle != null) {
            // Padding so the content does not touch the header when collapsed.
        }
        if (expanded) {
            Column(Modifier.padding(top = 6.dp).then(contentModifier)) { content() }
        }
    }
}

private fun brushNavyPanel() =
    androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(Color(0xFF20205F), Color(0xFF101038)),
    )