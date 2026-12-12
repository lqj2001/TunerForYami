package com.yindiaoyi.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.luminance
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
import com.yindiaoyi.app.ui.theme.Ink
import com.yindiaoyi.app.ui.theme.RollAxisBottom
import com.yindiaoyi.app.ui.theme.RollAxisKey
import com.yindiaoyi.app.ui.theme.RollAxisTop
import com.yindiaoyi.app.ui.theme.RollLaneDeep
import com.yindiaoyi.app.ui.theme.RollLaneLight
import com.yindiaoyi.app.ui.theme.TuneAccurate
import com.yindiaoyi.app.ui.theme.TuneFlat
import com.yindiaoyi.app.ui.theme.TuneSharp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 纵向显示的音域跨度；相较原 18 行布局，单行高度放大约 15%。 */
private const val SPAN_SEMITONES = 18f / 1.15f
private const val WINDOW_SECONDS = 6f

/**
 * 钢琴卷帘式音高轨迹：横轴时间，纵轴音高。
 * 右侧是简谱/音名刻度，可上下拖动切换音区。
 */
@Composable
fun PitchRoll(
    state: TunerUiState,
    lockRange: Boolean,
    onPitchClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    var topMidi by remember { mutableFloatStateOf(69.5f) }
    var userDragging by remember { mutableStateOf(false) }
    val currentReading by rememberUpdatedState(state.reading)

    val naturalLane = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val currentOnPitchClick by rememberUpdatedState(onPitchClick)
    val keyboardWidth = 54.dp
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val darkLane = MaterialTheme.colorScheme.surface
    val darkLaneDeep = MaterialTheme.colorScheme.surfaceVariant

    /** 参考稿配色：白键行浅奶油、黑键行暖奶油，用明暗交替区分相邻音。 */
    fun laneColor(midi: Int): Color {
        val black = Notes.isBlack(midi)
        return when {
            darkTheme && black -> darkLaneDeep
            darkTheme -> darkLane
            black -> RollLaneDeep
            else -> RollLaneLight
        }
    }

    LaunchedEffect(lockRange) {
        while (true) {
            delay(120L)
            if (!lockRange && !userDragging) {
                val midi = currentReading?.midi ?: continue
                val top = topMidi
                val offset = top - midi
                val targetTop = when {
                    offset < 3.2f -> top + (3.2f - offset)
                    offset > 12.2f -> top - (offset - 12.2f)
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

    /**
     * 绘制层平滑：检测结果保持逐帧实时，曲线位置再经过一次临界阻尼弹簧，
     * 只抑制残余的小幅抖动，不改变换音响应，也不引入额外检测延迟。
     */
    val lastMidi = remember { floatArrayOf(69f) }
    state.reading?.let { lastMidi[0] = it.midi }
    val liveMidi by animateFloatAsState(
        targetValue = lastMidi[0],
        animationSpec = spring(dampingRatio = 1f, stiffness = 320f),
        label = "liveMidi"
    )
    val liveAlpha by animateFloatAsState(
        targetValue = if (state.reading != null) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "liveAlpha"
    )
    val liveCents by animateFloatAsState(
        targetValue = state.reading?.deviationCents ?: 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 220f),
        label = "liveCents"
    )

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

        // 音高泳道：每个半音一行，用色调区分不同音高
        val anchor = floor(topMidi - 0.5f).toInt()
        val laneCount = ceil(SPAN_SEMITONES).toInt() + 1
        for (i in 0 until laneCount) {
            val midi = anchor - i
            val top = (topMidi - midi - 0.5f) * laneHeight
            drawRect(laneColor(midi), Offset(0f, top), Size(rollWidth, laneHeight))
            drawLine(
                color = ink.copy(alpha = 0.07f),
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

        // 右侧刻度键盘：浅绿到浅蓝渐变，黑键叠加为深灰色块
        drawRect(
            brush = Brush.verticalGradient(listOf(RollAxisTop, RollAxisBottom)),
            topLeft = Offset(rollWidth, 0f),
            size = Size(keyboardWidth, size.height)
        )
        for (i in 0 until laneCount) {
            val midi = anchor - i
            if (!Notes.isBlack(midi)) continue
            val top = (topMidi - midi - 0.5f) * laneHeight
            drawRoundRect(
                color = RollAxisKey,
                topLeft = Offset(rollWidth + 2.dp.toPx(), top + laneHeight * 0.06f),
                size = Size(keyboardWidth - 4.dp.toPx(), laneHeight * 0.88f),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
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

        fun xOf(timeSec: Float): Float {
            return rollWidth * (1f - (nowSec - timeSec) / WINDOW_SECONDS)
        }

        fun drawBlock(
            block: NoteBlock,
            alpha: Float,
            waveCents: Float = block.avgCents
        ) {
            // 音块严格占据本音所在的一行，上下各留少量间隙
            val rowTop = (visibleTop - (block.midi + 0.5f)) * laneHeight
            val rowBottom = (visibleTop - (block.midi - 0.5f)) * laneHeight
            if (rowBottom < 0f || rowTop > size.height) return
            val left = max(0f, xOf(block.startSec))
            val right = min(rollWidth, xOf(block.endSec))
            if (right - left < 1f) return

            val inset = laneHeight * 0.06f
            val blockTop = max(rowTop + inset, 0f)
            val blockBottom = min(rowBottom - inset, size.height)

            drawRoundRect(
                color = colorFor(waveCents).copy(alpha = alpha),
                topLeft = Offset(left, blockTop),
                size = Size(right - left, max(1f, blockBottom - blockTop)),
                cornerRadius = blockRadius
            )

            // 行内的线随偏差上下偏移，偏差越大越靠近行边，仍不越出本行
            val offsetRatio = (waveCents / 100f).coerceIn(-0.28f, 0.28f)
            val centerY = (blockTop + blockBottom) / 2f + offsetRatio * laneHeight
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
                alpha = 0.45f,
                waveCents = liveCents
            )
        }

        // 实时音高指示线：位置使用绘制层平滑后的音高，透明度做淡入淡出
        if (liveAlpha > 0.01f) {
            val liveColor = colorFor(liveCents)
            val y = (visibleTop - liveMidi) * laneHeight
            if (y in 0f..size.height) {
                drawLine(
                    color = liveColor.copy(alpha = 0.5f * liveAlpha),
                    start = Offset(0f, y),
                    end = Offset(rollWidth, y),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(6.dp.toPx(), 5.dp.toPx())
                    )
                )
            }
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
                    text = "对着麦克风发声即可检测",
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

        val laneCount = ceil(SPAN_SEMITONES).toInt() + 1
        for (i in 0 until laneCount) {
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
                // 只标注基本音级，升降音不显示文字，避免右侧过于拥挤
                if (!black) {
                    Text(
                        text = Notes.displayName(midi, NoteNaming.CDE),
                        fontSize = 12.sp,
                        color = Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
