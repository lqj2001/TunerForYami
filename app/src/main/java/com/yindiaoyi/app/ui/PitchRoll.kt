package com.yindiaoyi.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yindiaoyi.app.model.NoteNaming
import com.yindiaoyi.app.model.Notes
import com.yindiaoyi.app.tuner.NoteBlock
import com.yindiaoyi.app.tuner.TunerUiState
import com.yindiaoyi.app.ui.theme.TintBlue
import com.yindiaoyi.app.ui.theme.TintGreen
import com.yindiaoyi.app.ui.theme.TuneAccurate
import com.yindiaoyi.app.ui.theme.TuneFlat
import com.yindiaoyi.app.ui.theme.TuneSharp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SPAN_SEMITONES = 18f
private const val WINDOW_SECONDS = 6f

/**
 * 钢琴卷帘式音高轨迹：横轴时间，纵轴音高。
 * 右侧是简谱/音名刻度，可上下拖动切换音区。
 */
@Composable
fun PitchRoll(
    state: TunerUiState,
    naming: NoteNaming,
    lockRange: Boolean,
    onPitchClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    var topMidi by remember { mutableFloatStateOf(69.5f) }
    var userDragging by remember { mutableStateOf(false) }
    val currentReading by rememberUpdatedState(state.reading)

    val naturalLane = MaterialTheme.colorScheme.surface
    val blackLane = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val currentOnPitchClick by rememberUpdatedState(onPitchClick)
    val keyboardWidth = 54.dp

    LaunchedEffect(lockRange) {
        while (true) {
            delay(120L)
            if (!lockRange && !userDragging) {
                val midi = currentReading?.midi ?: continue
                val top = topMidi
                val offset = top - midi
                val targetTop = when {
                    offset < 3.5f -> top + (3.5f - offset)
                    offset > 14f -> top - (offset - 14f)
                    else -> top
                }
                if (targetTop != top) {
                    val step = (targetTop - top).coerceIn(-0.4f, 0.4f)
                    topMidi = (top + step).coerceIn(
                        Notes.MIN_MIDI - 0.5f + SPAN_SEMITONES,
                        Notes.MAX_MIDI + 0.5f
                    )
                }
            }
        }
    }

    fun colorFor(cents: Float): Color = when {
        abs(cents) <= 25f -> TuneAccurate
        cents > 0f -> TuneSharp
        else -> TuneFlat
    }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val inRoll = down.position.x < size.width - keyboardWidth.toPx()
                    var dragging = false
                    while (true) {
                        val change = awaitPointerEvent().changes
                            .firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (inRoll && !dragging && change.changedToUp()) {
                                val laneHeight = size.height / SPAN_SEMITONES
                                if (laneHeight > 0f) {
                                    val midi = (topMidi - change.position.y / laneHeight)
                                        .roundToInt()
                                        .coerceIn(Notes.MIN_MIDI, Notes.MAX_MIDI)
                                    currentOnPitchClick(midi)
                                }
                            }
                            userDragging = false
                            break
                        }

                        val dragAmount = change.position.y - change.previousPosition.y
                        if (!dragging &&
                            abs(change.position.y - down.position.y) > viewConfiguration.touchSlop
                        ) {
                            dragging = true
                            userDragging = true
                        }
                        if (dragging) {
                            val laneHeight = size.height / SPAN_SEMITONES
                            if (laneHeight > 0f) {
                                topMidi = (topMidi + dragAmount / laneHeight)
                                    .coerceIn(
                                        Notes.MIN_MIDI - 0.5f + SPAN_SEMITONES,
                                        Notes.MAX_MIDI + 0.5f
                                    )
                            }
                            change.consume()
                        }
                    }
                }
            }
    ) {
        val laneHeightDp = maxHeight / SPAN_SEMITONES
        val labelAnchor = floor(topMidi - 0.5f).toInt()

        Canvas(modifier = Modifier.fillMaxSize()) {
        val keyboardWidth = 44.dp.toPx()
        val rollWidth = size.width - keyboardWidth
        if (rollWidth <= 0f) return@Canvas
        val laneHeight = size.height / SPAN_SEMITONES
        val blockRadius = CornerRadius(3.dp.toPx())

        // 音高泳道
        val anchor = floor(topMidi - 0.5f).toInt()
        for (i in 0 until SPAN_SEMITONES.toInt()) {
            val midi = anchor - i
            val top = (topMidi - midi - 0.5f) * laneHeight
            val color = if (Notes.isBlack(midi)) blackLane else naturalLane
            drawRect(color, Offset(0f, top), Size(rollWidth, laneHeight))
            drawLine(
                color = ink.copy(alpha = 0.04f),
                start = Offset(0f, top),
                end = Offset(rollWidth, top),
                strokeWidth = 1f
            )
        }

        // 秒格
        val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))
        for (second in 1 until WINDOW_SECONDS.toInt()) {
            val x = rollWidth * (1f - second / WINDOW_SECONDS)
            drawLine(
                color = Color.White.copy(alpha = 0.75f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = dash
            )
        }

        // 右侧刻度键盘
        drawRect(
            brush = Brush.verticalGradient(listOf(TintGreen, TintBlue), 0f, size.height),
            topLeft = Offset(rollWidth, 0f),
            size = Size(keyboardWidth, size.height)
        )
        for (i in 0 until SPAN_SEMITONES.toInt()) {
            val midi = anchor - i
            val top = (topMidi - midi - 0.5f) * laneHeight
            if (Notes.isBlack(midi)) {
                drawRoundRect(
                    color = Color(0xFF2E2A27).copy(alpha = 0.85f),
                    topLeft = Offset(rollWidth + 3.dp.toPx(), top + laneHeight * 0.12f),
                    size = Size(keyboardWidth - 6.dp.toPx(), laneHeight * 0.76f),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
        }
        drawLine(
            color = ink.copy(alpha = 0.25f),
            start = Offset(rollWidth, 0f),
            end = Offset(rollWidth, size.height),
            strokeWidth = 1.5.dp.toPx()
        )

        // 已完成的音块
        val nowSec = state.elapsedMs / 1000f
        val visibleTop = topMidi
        val visibleBottom = topMidi - SPAN_SEMITONES

        fun xOf(timeSec: Float): Float {
            return rollWidth * (1f - (nowSec - timeSec) / WINDOW_SECONDS)
        }

        fun drawBlock(block: NoteBlock, alpha: Float) {
            val high = min(block.highMidi, visibleTop - 0.5f)
            val low = max(block.lowMidi, visibleBottom + 0.5f)
            if (high < low - 0.01f) return
            val left = max(0f, xOf(block.startSec))
            val right = min(rollWidth, xOf(block.endSec))
            if (right - left < 1f) return

            val blockTop = (visibleTop - (high + 0.5f)) * laneHeight
            var blockBottom = (visibleTop - (low - 0.5f)) * laneHeight
            if (blockBottom - blockTop < laneHeight * 0.7f) {
                blockBottom = blockTop + laneHeight * 0.7f
            }
            blockBottom = min(blockBottom, size.height)

            drawRoundRect(
                color = colorFor(block.avgCents).copy(alpha = alpha),
                topLeft = Offset(left, blockTop),
                size = Size(right - left, max(1f, blockBottom - blockTop)),
                cornerRadius = blockRadius
            )

            val centerY = (blockTop + blockBottom) / 2f
            val amplitude = min(laneHeight * 0.18f, 2.dp.toPx())
            val startX = left + 3.dp.toPx()
            val endX = right - 3.dp.toPx()
            if (endX > startX) {
                val path = Path()
                path.moveTo(startX, centerY)
                var x = startX
                var phase = 0f
                while (x <= endX) {
                    path.lineTo(x, centerY + sin(phase) * amplitude)
                    x += 3.dp.toPx()
                    phase += PI.toFloat() * 0.8f
                }
                drawPath(
                    path = path,
                    color = onAccent.copy(alpha = 0.75f),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }

        state.blocks.forEach { drawBlock(it, 0.85f) }

        state.active?.let { active ->
            drawBlock(
                NoteBlock(
                    startSec = active.startSec,
                    endSec = nowSec,
                    midi = active.midi,
                    lowMidi = active.lowMidi,
                    highMidi = active.highMidi,
                    avgCents = active.cents
                ),
                alpha = 0.45f
            )
        }

        // 实时音高指示线
        state.reading?.let { reading ->
            val liveColor = colorFor(reading.deviationCents)
            val y = (visibleTop - reading.midi) * laneHeight
            if (y in 0f..size.height) {
                drawLine(
                    color = liveColor.copy(alpha = 0.5f),
                    start = Offset(0f, y),
                    end = Offset(rollWidth, y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(6.dp.toPx(), 5.dp.toPx())
                    )
                )
            }

            val cents = reading.deviationCents.roundToInt()
            val sign = if (cents >= 0) "+" else ""
            val layout = textMeasurer.measure(
                text = "${Notes.displayName(reading.midiNote, naming)}  $sign${cents}¢",
                style = TextStyle(
                    fontSize = 13.sp,
                    color = onAccent,
                    fontWeight = FontWeight.Bold
                )
            )
            val padding = 6.dp.toPx()
            val labelWidth = layout.size.width + padding * 2
            val labelHeight = layout.size.height + padding
            val labelY = (y - labelHeight / 2f)
                .coerceIn(2.dp.toPx(), size.height - labelHeight - 2.dp.toPx())
            val labelX = (rollWidth - labelWidth - 6.dp.toPx())
                .coerceAtLeast(4.dp.toPx())
            drawRoundRect(
                color = liveColor,
                topLeft = Offset(labelX, labelY),
                size = Size(labelWidth, labelHeight),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawText(layout, topLeft = Offset(labelX + padding, labelY + padding / 2f))
        }

        // 播放头
        val playhead = Path().apply {
            moveTo(rollWidth - 16.dp.toPx(), 0f)
            lineTo(rollWidth, 0f)
            lineTo(rollWidth - 8.dp.toPx(), 11.dp.toPx())
            close()
        }
        drawPath(playhead, accent)

        // 状态提示
        if (lockRange) {
            val layout = textMeasurer.measure(
                text = "音区已锁定",
                style = TextStyle(fontSize = 11.sp, color = muted)
            )
            drawText(layout, topLeft = Offset(8.dp.toPx(), 6.dp.toPx()))
        }
        if (state.outOfRange) {
            val layout = textMeasurer.measure(
                text = "超出 C3–B5 范围",
                style = TextStyle(fontSize = 12.sp, color = muted)
            )
            drawRoundRect(
                color = naturalLane.copy(alpha = 0.9f),
                topLeft = Offset(
                    (rollWidth - layout.size.width) / 2f - 8.dp.toPx(),
                    8.dp.toPx()
                ),
                size = Size(
                    layout.size.width + 16.dp.toPx(),
                    layout.size.height + 10.dp.toPx()
                ),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawText(
                layout,
                topLeft = Offset((rollWidth - layout.size.width) / 2f, 13.dp.toPx())
            )
        } else if (!state.running && state.blocks.isEmpty()) {
            val layout = textMeasurer.measure(
                text = "点击下方按钮开始检测",
                style = TextStyle(fontSize = 13.sp, color = muted)
            )
            drawText(
                layout,
                topLeft = Offset(
                    (rollWidth - layout.size.width) / 2f,
                    (size.height - layout.size.height) / 2f
                )
            )
        }
        }

        for (i in 0 until SPAN_SEMITONES.toInt()) {
            val midi = labelAnchor - i
            val black = Notes.isBlack(midi)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = laneHeightDp * (topMidi - midi - 0.5f))
                    .width(keyboardWidth)
                    .height(laneHeightDp)
                    .clickable { currentOnPitchClick(midi) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = Notes.displayName(midi, NoteNaming.CDE),
                    fontSize = 12.sp,
                    color = if (black) Color.White else ink,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
