package com.yindiaoyi.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yindiaoyi.app.model.NoteNaming
import com.yindiaoyi.app.model.Notes
import com.yindiaoyi.app.tuner.TunerUiState
import com.yindiaoyi.app.ui.theme.TuneAccurate
import com.yindiaoyi.app.ui.theme.TuneFlat
import com.yindiaoyi.app.ui.theme.TuneSharp
import kotlin.math.abs
import kotlin.math.min

private const val STAFF_WINDOW_SECONDS = 12f
private const val STAFF_LOW_STEP = 30
private const val STAFF_HIGH_STEP = 38

/**
 * 五线谱实时视图：高音谱表上以音符头展示检测到的音高，
 * 纵向偏移体现音分偏差，底部提供当前八度的音名映射。
 */
@Composable
fun StaffRoll(
    state: TunerUiState,
    naming: NoteNaming,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val paper = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val barBackground = MaterialTheme.colorScheme.surfaceVariant

    fun colorFor(cents: Float): Color = when {
        abs(cents) <= 25f -> TuneAccurate
        cents > 0f -> TuneSharp
        else -> TuneFlat
    }

    Canvas(modifier = modifier) {
        drawRect(paper)

        val gutter = 36.dp.toPx()
        val bottomBar = 46.dp.toPx()
        val contentHeight = size.height - bottomBar
        val staffTop = contentHeight * 0.40f
        val lineGap = min(contentHeight * 0.045f, 18.dp.toPx()).coerceAtLeast(7.dp.toPx())
        val right = size.width

        fun yOfStep(step: Int): Float =
            staffTop + (STAFF_HIGH_STEP - step) * lineGap / 2f

        // 五条谱线
        for (i in 0 until 5) {
            val y = staffTop + i * lineGap
            drawLine(
                color = ink.copy(alpha = 0.38f),
                start = Offset(gutter, y),
                end = Offset(right, y),
                strokeWidth = 1.1.dp.toPx()
            )
        }

        // 谱号提示
        val clefLayout = textMeasurer.measure(
            text = "高音",
            style = TextStyle(fontSize = 10.sp, color = muted)
        )
        drawText(
            clefLayout,
            topLeft = Offset(
                6.dp.toPx(),
                staffTop + lineGap * 1.4f
            )
        )
        val clefLayout2 = textMeasurer.measure(
            text = "谱表",
            style = TextStyle(fontSize = 10.sp, color = muted)
        )
        drawText(
            clefLayout2,
            topLeft = Offset(6.dp.toPx(), staffTop + lineGap * 2.6f)
        )

        val nowSec = state.elapsedMs / 1000f

        fun xOf(timeSec: Float): Float {
            val ratio = (1f - (nowSec - timeSec) / STAFF_WINDOW_SECONDS).coerceIn(0f, 1f)
            return gutter + (right - gutter) * ratio
        }

        fun drawLedger(step: Int, x: Float) {
            if (step in STAFF_LOW_STEP..STAFF_HIGH_STEP) return
            val y = yOfStep(step)
            drawLine(
                color = ink.copy(alpha = 0.38f),
                start = Offset(x - 9.dp.toPx(), y),
                end = Offset(x + 9.dp.toPx(), y),
                strokeWidth = 1.1.dp.toPx()
            )
        }

        fun drawLedgersFor(step: Int, x: Float) {
            if (step > STAFF_HIGH_STEP) {
                var line = STAFF_HIGH_STEP + 2
                while (line <= step) {
                    drawLedger(line, x)
                    line += 2
                }
            } else if (step < STAFF_LOW_STEP) {
                var line = STAFF_LOW_STEP - 2
                while (line >= step) {
                    drawLedger(line, x)
                    line -= 2
                }
            }
        }

        fun drawNoteHead(x: Float, y: Float, color: Color, filled: Boolean) {
            val width = 12.dp.toPx()
            val height = 8.dp.toPx()
            drawOval(
                color = color,
                topLeft = Offset(x - width / 2f, y - height / 2f),
                size = Size(width, height)
            )
            if (!filled) {
                drawOval(
                    color = paper,
                    topLeft = Offset(x - width / 2f + 2.2.dp.toPx(), y - height / 2f + 1.7f),
                    size = Size(width - 4.4.dp.toPx(), height - 3.4f)
                )
            }
        }

        fun drawAccidental(x: Float, y: Float, sharp: Boolean) {
            if (!sharp) return
            val layout = textMeasurer.measure(
                text = "#",
                style = TextStyle(fontSize = 12.sp, color = ink, fontWeight = FontWeight.Bold)
            )
            drawText(
                layout,
                topLeft = Offset(x - 13.dp.toPx(), y - layout.size.height / 2f)
            )
        }

        fun drawNote(step: Int, midi: Int, x: Float, y: Float, cents: Float, filled: Boolean) {
            drawLedgersFor(step, x)
            drawNoteHead(x, y, colorFor(cents), filled)
            drawAccidental(x, y, Notes.isSharp(midi))
        }

        // 历史音块
        state.blocks.forEach { block ->
            val x = xOf((block.startSec + block.endSec) / 2f)
            if (x < gutter || x > right) return@forEach
            val step = Notes.diatonicStep(block.midi)
            drawNote(step, block.midi, x, yOfStep(step), block.avgCents, filled = false)
        }

        // 正在发声的音
        state.active?.let { active ->
            val x = xOf((active.startSec + nowSec) / 2f)
            if (x in gutter..right) {
                val step = Notes.diatonicStep(active.midi)
                drawNote(step, active.midi, x, yOfStep(step), active.cents, filled = true)
            }
        }

        // 实时音高
        state.reading?.let { reading ->
            val step = Notes.diatonicStep(reading.midiNote)
            val semitoneOffset = reading.midi - reading.midiNote
            val y = yOfStep(step) - semitoneOffset * (lineGap / 4f)
            val color = colorFor(reading.deviationCents)

            drawLine(
                color = color.copy(alpha = 0.45f),
                start = Offset(gutter, y),
                end = Offset(right, y),
                strokeWidth = 1.4.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            )

            val headX = right - 26.dp.toPx()
            drawNoteHead(headX, y, color, filled = true)
            drawAccidental(headX, y, Notes.isSharp(reading.midiNote))

            if (abs(reading.deviationCents) > 25f) {
                val arrowUp = reading.deviationCents > 0f
                val tipY = if (arrowUp) y - 14.dp.toPx() else y + 14.dp.toPx()
                val baseY = if (arrowUp) y - 8.dp.toPx() else y + 8.dp.toPx()
                drawLine(color, Offset(headX, baseY), Offset(headX, tipY), 2.dp.toPx())
                drawCircle(color, radius = 2.2.dp.toPx(), center = Offset(headX, tipY))
            }
        }

        // 顶部提示
        val titleLayout = textMeasurer.measure(
            text = "五线谱 · 高音谱表",
            style = TextStyle(fontSize = 11.sp, color = muted)
        )
        drawText(titleLayout, topLeft = Offset(right - titleLayout.size.width - 8.dp.toPx(), 8.dp.toPx()))

        if (!state.running && state.blocks.isEmpty() && state.reading == null) {
            val hint = textMeasurer.measure(
                text = "点击下方按钮开始检测",
                style = TextStyle(fontSize = 13.sp, color = muted)
            )
            drawText(
                hint,
                topLeft = Offset(
                    gutter + (right - gutter - hint.size.width) / 2f,
                    contentHeight / 2f
                )
            )
        }

        // 底部音名映射（当前八度）
        val barTop = size.height - bottomBar
        drawRect(
            color = barBackground.copy(alpha = 0.55f),
            topLeft = Offset(0f, barTop),
            size = Size(size.width, bottomBar)
        )
        val referenceMidi = state.reading?.midiNote ?: 60
        val octave = Notes.octave(referenceMidi)
        val startMidi = (octave + 1) * 12
        val cellWidth = size.width / 12f
        for (i in 0 until 12) {
            val midi = startMidi + i
            val selected = state.reading?.let { Notes.pitchClass(it.midiNote) } == i
            val cellLeft = i * cellWidth
            if (selected) {
                drawRoundRect(
                    color = colorFor(state.reading?.deviationCents ?: 0f),
                    topLeft = Offset(cellLeft + 1.dp.toPx(), barTop + 8.dp.toPx()),
                    size = Size(cellWidth - 2.dp.toPx(), bottomBar - 16.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
            }
            val label = textMeasurer.measure(
                text = Notes.shortLabel(midi, naming),
                style = TextStyle(
                    fontSize = 10.sp,
                    color = if (selected) paper else ink,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            )
            drawText(
                label,
                topLeft = Offset(
                    cellLeft + (cellWidth - label.size.width) / 2f,
                    barTop + (bottomBar - label.size.height) / 2f
                )
            )
        }
        val octaveLayout = textMeasurer.measure(
            text = "八度 $octave",
            style = TextStyle(fontSize = 9.sp, color = muted)
        )
        drawText(octaveLayout, topLeft = Offset(4.dp.toPx(), barTop + 2.dp.toPx()))
    }
}
