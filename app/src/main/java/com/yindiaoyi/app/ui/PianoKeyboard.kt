package com.yindiaoyi.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yindiaoyi.app.model.NoteNaming
import com.yindiaoyi.app.model.Notes

private data class PianoKey(
    val midi: Int,
    val bounds: Rect,
    val isBlack: Boolean
)

/**
 * C3-B5 范围的三个八度键盘。支持多指、滑奏，按下高亮。
 */
@Composable
fun PianoKeyboard(
    startMidi: Int,
    endMidi: Int,
    naming: NoteNaming,
    pressed: Set<Int>,
    modifier: Modifier = Modifier,
    onNoteOn: (Int) -> Unit,
    onNoteOff: (Int) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val whiteKeyColor = Color(0xFFFDF8EC)
    val blackKeyColor = Color(0xFF2E2A27)
    val labelColor = Color(0xFF6B6255)

    Canvas(
        modifier = modifier.pointerInput(startMidi, endMidi) {
            awaitEachGesture {
                val activePointers = mutableMapOf<Long, Int>()
                val first = awaitFirstDown(requireUnconsumed = false)
                first.consume()

                fun midiAt(position: Offset): Int? {
                    val keys = buildKeyRects(
                        startMidi = startMidi,
                        endMidi = endMidi,
                        width = size.width.toFloat(),
                        height = size.height.toFloat()
                    )
                    keys.firstOrNull { it.isBlack && it.bounds.contains(position) }
                        ?.let { return it.midi }
                    keys.firstOrNull { !it.isBlack && it.bounds.contains(position) }
                        ?.let { return it.midi }
                    return null
                }

                midiAt(first.position)?.let { midi ->
                    activePointers[first.id.value] = midi
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onNoteOn(midi)
                }

                while (true) {
                    val event = awaitPointerEvent()
                    var anyPressed = false
                    for (change in event.changes) {
                        if (change.pressed) {
                            anyPressed = true
                            val midi = midiAt(change.position)
                            val previous = activePointers[change.id.value]
                            if (midi != null && midi != previous) {
                                previous?.let(onNoteOff)
                                activePointers[change.id.value] = midi
                                onNoteOn(midi)
                            } else if (midi == null && previous != null) {
                                activePointers.remove(change.id.value)
                                onNoteOff(previous)
                            }
                            change.consume()
                        } else {
                            activePointers.remove(change.id.value)?.let(onNoteOff)
                        }
                    }
                    if (!anyPressed) break
                }

                activePointers.values.forEach(onNoteOff)
            }
        }
    ) {
        val keys = buildKeyRects(startMidi, endMidi, size.width, size.height)
        val radius = CornerRadius(4.dp.toPx())

        keys.filter { !it.isBlack }.forEach { key ->
            val isPressed = key.midi in pressed
            val pressOffset = if (isPressed) 2.dp.toPx() else 0f
            val topLeft = Offset(key.bounds.left, key.bounds.top + pressOffset)
            val keySize = Size(key.bounds.width, key.bounds.height - pressOffset)
            val brush = if (isPressed) {
                Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.82f)))
            } else {
                Brush.verticalGradient(listOf(Color(0xFFFFFDF7), whiteKeyColor))
            }
            drawRoundRect(
                brush = brush,
                topLeft = topLeft,
                size = keySize,
                cornerRadius = radius
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.10f),
                topLeft = topLeft,
                size = keySize,
                cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        keys.filter { it.isBlack }.forEach { key ->
            val isPressed = key.midi in pressed
            val brush = if (isPressed) {
                Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.82f)))
            } else {
                Brush.verticalGradient(
                    listOf(Color(0xFF47413B), blackKeyColor)
                )
            }
            drawRoundRect(
                brush = brush,
                topLeft = key.bounds.topLeft,
                size = key.bounds.size,
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }

        val whiteWidth = keys.firstOrNull { !it.isBlack }?.bounds?.width ?: 0f
        val compact = whiteWidth < 34.dp.toPx()

        keys.filter { !it.isBlack }.forEach { key ->
            val isC = Notes.pitchClass(key.midi) == 0
            if (compact && !isC) return@forEach
            val label = if (isC) {
                "C${Notes.octave(key.midi)}"
            } else {
                Notes.shortLabel(key.midi, naming)
            }
            val layout = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    fontSize = if (compact) 8.sp else 10.sp,
                    color = labelColor,
                    fontWeight = FontWeight.Medium
                )
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    key.bounds.center.x - layout.size.width / 2f,
                    key.bounds.bottom - layout.size.height - 6.dp.toPx()
                )
            )
        }
    }
}

private fun buildKeyRects(
    startMidi: Int,
    endMidi: Int,
    width: Float,
    height: Float
): List<PianoKey> {
    val naturals = (startMidi..endMidi).filter { !Notes.isBlack(it) }
    if (naturals.isEmpty() || width <= 0f || height <= 0f) return emptyList()

    val whiteWidth = width / naturals.size
    val keys = ArrayList<PianoKey>(naturals.size + 12)

    naturals.forEachIndexed { index, midi ->
        keys += PianoKey(
            midi = midi,
            bounds = Rect(
                index * whiteWidth,
                0f,
                (index + 1) * whiteWidth,
                height
            ),
            isBlack = false
        )
    }

    naturals.forEachIndexed { index, midi ->
        if (Notes.hasBlackAbove(midi) && index < naturals.size - 1) {
            val blackMidi = midi + 1
            if (blackMidi <= endMidi && Notes.isBlack(blackMidi)) {
                val center = (index + 1) * whiteWidth
                val blackWidth = whiteWidth * 0.62f
                keys += PianoKey(
                    midi = blackMidi,
                    bounds = Rect(
                        center - blackWidth / 2f,
                        0f,
                        center + blackWidth / 2f,
                        height * 0.62f
                    ),
                    isBlack = true
                )
            }
        }
    }

    return keys
}
