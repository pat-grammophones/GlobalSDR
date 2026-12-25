/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.ServerBookmark
import kotlin.math.abs

private val StripNavy = Color(0xFF0E1521)
private val LabelOlive = Color(0xFFB9A24B)
private val LabelText = Color(0xFFFFFFFF)

private const val MAX_ROWS = 4
private val StripPadding = 4.dp
private val RowItemHeight = 23.dp
private val LabelHeight = 18.dp
private val TriangleHeight = 5.dp
private val PillHorizontalPadding = 6.dp
private val MaxLabelWidth = 110.dp
private val ChipWidth = 44.dp

internal val BookmarkStripHeightDp = StripPadding * 2 + RowItemHeight * MAX_ROWS

internal fun bookmarkStripHeightForRows(rows: Int): Dp =
    StripPadding * 2 + RowItemHeight * rows.coerceIn(1, MAX_ROWS)

private data class PlacedBookmark(
    val bookmark: ServerBookmark,
    val text: String,
    val centerPx: Float,
    val row: Int,
    val pillWidthPx: Float,
    val clamped: Boolean = false,
    val active: Boolean = false,
)

private data class BookmarkLayout(
    val placed: List<PlacedBookmark>,
    val hidden: List<ServerBookmark>,
)

private fun truncateLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    maxWidthPx: Int,
): String {
    if (text.isEmpty()) return text
    val full = measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(),
        maxLines = 1,
    ).size.width
    if (full <= maxWidthPx) return text
    var trimmed = text
    while (trimmed.length > 3) {
        trimmed = trimmed.dropLast(1)
        val candidate = "$trimmed..."
        val width = measurer.measure(
            text = candidate,
            style = style,
            constraints = Constraints(maxWidth = maxWidthPx),
            maxLines = 1,
        ).size.width
        if (width <= maxWidthPx) return candidate
    }
    return "..."
}

private fun computeLayout(
    bookmarks: List<ServerBookmark>,
    bandStartHz: Long,
    bandSpanHz: Long,
    widthPx: Int,
    maxTextPx: Int,
    gapPx: Float,
    padPx: Float,
    chipReservePx: Float,
    measurer: TextMeasurer,
    style: TextStyle,
    activeFrequencyHz: Long = 0L,
    activeMode: DemodMode? = null,
): BookmarkLayout {
    if (widthPx <= 0 || bandSpanHz <= 0L) return BookmarkLayout(emptyList(), emptyList())
    val available = widthPx - 2 * padPx - chipReservePx
    if (available <= 0f) return BookmarkLayout(emptyList(), emptyList())

    val items = bookmarks.map { bm ->
        val raw = bm.name.ifEmpty { bm.description }
        val text = truncateLabel(measurer, raw, style, maxTextPx)
        val textWidth = measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(maxWidth = maxTextPx),
            maxLines = 1,
        ).size.width
        val pillWidth = textWidth + 2 * padPx
        val center = if (bandSpanHz > 0L) {
            (bm.frequencyHz - bandStartHz).toFloat() / bandSpanHz * widthPx
        } else 0f
        val left = center - pillWidth / 2f
        val clamped = left < 0f || left + pillWidth > widthPx
        val active = activeFrequencyHz > 0L &&
            bm.frequencyHz == activeFrequencyHz &&
            (activeMode == null || bm.modulation == activeMode)
        PlacedBookmark(bm, text, center, 0, pillWidth, clamped, active)
    }
        .filter { it.centerPx + it.pillWidthPx / 2f >= 0f && it.centerPx - it.pillWidthPx / 2f <= widthPx }
        .sortedBy { it.centerPx }

    val rows = mutableListOf<MutableList<PlacedBookmark>>()
    val hidden = mutableListOf<ServerBookmark>()
    for (item in items) {
        val rowIndex = rows.indexOfFirst { row ->
            row.all { other ->
                abs(other.centerPx - item.centerPx) >
                    (other.pillWidthPx + item.pillWidthPx) / 2f + gapPx
            }
        }
        if (rowIndex >= 0) {
            rows[rowIndex].add(item)
        } else if (rows.size < MAX_ROWS) {
            rows.add(mutableListOf(item))
        } else {
            hidden.add(item.bookmark)
        }
    }
    val placed = rows.flatMapIndexed { rowIndex, row -> row.map { it.copy(row = rowIndex) } }
    return BookmarkLayout(placed, hidden)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkRow(
    bookmarks: List<ServerBookmark>,
    bandStartHz: Long,
    bandSpanHz: Long,
    onTune: (Long, DemodMode) -> Unit,
    alignBottom: Boolean = false,
    compactHeight: Boolean = false,
    onHeightChanged: (Int) -> Unit = {},
    activeFrequencyHz: Long = 0L,
    activeMode: DemodMode? = null,
    modifier: Modifier = Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    val measurer: TextMeasurer = rememberTextMeasurer()
    val style = remember {
        TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = LabelText)
    }
    val maxTextPx = with(density) { MaxLabelWidth.toPx().toInt() }
    val gapPx = with(density) { 3.dp.toPx() }
    val padPx = with(density) { 2 * PillHorizontalPadding.toPx() }
    val chipReservePx = with(density) { ChipWidth.toPx() }
    val rowItemPx = with(density) { RowItemHeight.toPx() }

    var details by remember { mutableStateOf<ServerBookmark?>(null) }
    var hiddenList by remember { mutableStateOf<List<ServerBookmark>>(emptyList()) }
    var showHidden by remember { mutableStateOf(false) }

    val layout = remember(
        bookmarks,
        bandStartHz,
        bandSpanHz,
        widthPx,
        maxTextPx,
        gapPx,
        measurer,
        style,
        activeFrequencyHz,
        activeMode,
    ) {
        val plain = computeLayout(
            bookmarks,
            bandStartHz,
            bandSpanHz,
            widthPx,
            maxTextPx,
            gapPx,
            padPx,
            0f,
            measurer,
            style,
            activeFrequencyHz,
            activeMode,
        )
        if (plain.hidden.isEmpty()) {
            plain
        } else {
            val withChip = computeLayout(
                bookmarks,
                bandStartHz,
                bandSpanHz,
                widthPx,
                maxTextPx,
                gapPx,
                padPx,
                chipReservePx,
                measurer,
                style,
                activeFrequencyHz,
                activeMode,
            )
            if (withChip.hidden.size < plain.hidden.size) withChip else plain
        }
    }

    val actualRows = (layout.placed.maxOfOrNull { it.row }?.plus(1) ?: 1).coerceAtMost(MAX_ROWS)
    val usedRows = if (compactHeight) actualRows else if (alignBottom) actualRows else MAX_ROWS
    val rowOffset = if (compactHeight) 0.dp else if (alignBottom) RowItemHeight * (MAX_ROWS - usedRows) else 0.dp
    val stripHeight = if (compactHeight) {
        StripPadding * 2 + RowItemHeight * usedRows
    } else BookmarkStripHeightDp

    LaunchedEffect(compactHeight, usedRows) {
        if (compactHeight) onHeightChanged(usedRows)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stripHeight)
            .onSizeChanged { widthPx = it.width }
            .background(StripNavy),
    ) {
        layout.placed.forEach { item ->
            val leftPx = (item.centerPx - item.pillWidthPx / 2f)
                .coerceIn(0f, (widthPx - item.pillWidthPx).coerceAtLeast(0f))
            val top = StripPadding + rowOffset + RowItemHeight * item.row
            BookmarkPill(
                text = item.text,
                pillWidthPx = item.pillWidthPx,
                active = item.active,
                modifier = Modifier
                    .offset(x = with(density) { leftPx.toDp() }, y = top)
                    .combinedClickable(
                        onClick = {
                            onTune(item.bookmark.frequencyHz, item.bookmark.modulation)
                        },
                        onLongClick = { details = item.bookmark },
                    ),
            )
        }

        Canvas(
            modifier = Modifier.fillMaxSize(),
            onDraw = {
                layout.placed.forEach { item ->
                    val x = item.centerPx
                    val baseY = size.height - 1f
                    val half = 3.dp.toPx()
                    drawPath(
                        Path().apply {
                            moveTo(x - half, baseY)
                            lineTo(x + half, baseY)
                            lineTo(x, baseY - 5.dp.toPx())
                            close()
                        },
                        color = if (item.active) Color.White else LabelOlive,
                    )
                    if (item.clamped) {
                        drawLine(
                            LabelOlive.copy(alpha = 0.45f),
                            Offset(x, baseY - 20.dp.toPx()),
                            Offset(x, baseY),
                            strokeWidth = 1f,
                        )
                    }
                }
            },
        )

        if (layout.hidden.isNotEmpty()) {
            val chipY = StripPadding + RowItemHeight * (MAX_ROWS - 1)
            Box(
                modifier = Modifier
                    .offset(
                        x = with(density) {
                            (widthPx - chipReservePx + 4.dp.toPx()).toDp()
                        },
                        y = chipY,
                    )
                    .size(width = ChipWidth, height = 18.dp)
                    .background(LabelOlive, RoundedCornerShape(3.dp))
                    .combinedClickable(
                        onClick = {
                            hiddenList = layout.hidden
                            showHidden = true
                        },
                        onLongClick = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+${layout.hidden.size}",
                    color = LabelText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    val bookmark = details
    if (bookmark != null) {
        AlertDialog(
            onDismissRequest = { details = null },
            title = { Text(bookmark.name) },
            text = {
                Column {
                    Text(formatFrequency(bookmark.frequencyHz))
                    Text(bookmark.modulation.name)
                    if (bookmark.description.isNotEmpty()) Text(bookmark.description)
                    if (bookmark.underlying.isNotEmpty()) Text("Underlying: ${bookmark.underlying}")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onTune(bookmark.frequencyHz, bookmark.modulation)
                    details = null
                }) { Text("Tune") }
            },
            dismissButton = {
                TextButton(onClick = { details = null }) { Text("Close") }
            },
        )
    }

    if (showHidden) {
        Dialog(onDismissRequest = { showHidden = false }) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF141B26),
                modifier = Modifier.fillMaxWidth(0.9f),
            ) {
                Column(
                    modifier = Modifier
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text("Hidden bookmarks", color = Color.White, fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    hiddenList.forEach { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onTune(bm.frequencyHz, bm.modulation)
                                    showHidden = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(bm.name, color = Color.White, modifier = Modifier.weight(1f))
                            Text(
                                text = formatFrequency(bm.frequencyHz),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 12.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { showHidden = false }) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun BookmarkPill(
    text: String,
    pillWidthPx: Float,
    active: Boolean = false,
    modifier: Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val widthDp = with(density) { pillWidthPx.toDp() }
    Box(
        modifier = modifier.size(width = widthDp, height = LabelHeight + TriangleHeight),
    ) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "bookmarkPill")
        Surface(
            color = if (pressed) Color(0xFFD6BE63) else LabelOlive,
            shape = RoundedCornerShape(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(LabelHeight)
                .scale(scale)
                .border(
                    width = if (active) 1.5.dp else 0.dp,
                    color = if (active) Color.White else Color.Transparent,
                    shape = RoundedCornerShape(3.dp),
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = PillHorizontalPadding, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    color = LabelText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.offset(y = (-3).dp),
                )
            }
        }
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = LabelHeight)
                .size(10.dp, TriangleHeight),
        ) {
            val w = size.width
            val h = size.height
            drawPath(
                Path().apply {
                    moveTo(w / 2f - 4.dp.toPx(), 0f)
                    lineTo(w / 2f + 4.dp.toPx(), 0f)
                    lineTo(w / 2f, h)
                    close()
                },
                color = LabelOlive,
            )
        }
    }
}

private fun formatFrequency(frequencyHz: Long): String {
    val mhz = frequencyHz / 1_000_000.0
    return if (mhz >= 1) String.format(java.util.Locale.US, "%.3f MHz", mhz)
    else String.format(java.util.Locale.US, "%.0f kHz", frequencyHz / 1000.0)
}