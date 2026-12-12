package com.yindiaoyi.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yindiaoyi.app.audio.PianoEngine
import com.yindiaoyi.app.data.SettingsStore
import com.yindiaoyi.app.model.Notes
import java.util.Locale

@Composable
fun PianoScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val engine = remember(context) {
        PianoEngine(context.applicationContext, a4Provider = { settings.a4 })
    }
    var volume by remember { mutableFloatStateOf(0.8f) }
    var pressed by remember { mutableStateOf(setOf<Int>()) }
    var lastNote by remember { mutableStateOf<Int?>(null) }

    val density = LocalDensity.current
    val whiteCount = (Notes.MIN_MIDI..Notes.MAX_MIDI).count { !Notes.isBlack(it) }
    val scrollState = rememberScrollState()

    LaunchedEffect(volume) { engine.setVolume(volume) }
    DisposableEffect(Unit) {
        onDispose { engine.release() }
    }

    // 钢琴页使用横屏布局，一屏展示约两个八度
    val activity = context.findActivity()
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation =
                previous ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = "钢琴模拟器",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp)
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "设置")
            }
        }

        Box(Modifier.padding(horizontal = 16.dp)) {
            NoteInfo(lastNote = lastNote, settings = settings)
        }
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // 一屏约 14 个白键（两个八度），同时保证琴键不小于 44dp
            val keyWidth = (maxWidth / 14).coerceIn(44.dp, 64.dp)
            val contentWidth = keyWidth * whiteCount
            val contentWidthPx = with(density) { contentWidth.toPx() }
            val viewportWidthPx = with(density) { maxWidth.toPx() }
            var centeredOnce by remember(contentWidthPx) { mutableStateOf(false) }

            LaunchedEffect(contentWidthPx, viewportWidthPx) {
                if (!centeredOnce) {
                    val c4Center = with(density) { (keyWidth * 7.5f).toPx() }
                    scrollState.scrollTo(
                        (c4Center - viewportWidthPx / 2f).toInt().coerceAtLeast(0)
                    )
                    centeredOnce = true
                }
            }

            Column(Modifier.fillMaxSize()) {
                if (contentWidthPx > viewportWidthPx + 1f) {
                    KeyboardScrollBar(
                        scrollState = scrollState,
                        contentWidthPx = contentWidthPx,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .horizontalScroll(scrollState)
                ) {
                    PianoKeyboard(
                        startMidi = Notes.MIN_MIDI,
                        endMidi = Notes.MAX_MIDI,
                        naming = settings.naming,
                        pressed = pressed,
                        modifier = Modifier
                            .width(contentWidth)
                            .fillMaxHeight(),
                        onNoteOn = { midi ->
                            if (settings.soundEnabled) engine.noteOn(midi)
                            if (settings.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            pressed = pressed + midi
                            lastNote = midi
                        },
                        onNoteOff = { midi ->
                            // 松键不停止发声，保留钢琴的自然延音
                            pressed = pressed - midi
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            OutlinedButton(
                onClick = {
                    engine.stopAll()
                    pressed = emptySet()
                }
            ) {
                Text("止音")
            }
            Text(
                text = "点击琴键发声，松键后自然延音",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 4.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text("音量", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun NoteInfo(lastNote: Int?, settings: SettingsStore) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = lastNote?.let { Notes.displayName(it, settings.naming) } ?: "—",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = lastNote?.let {
                    String.format(Locale.US, "%.1f Hz", Notes.frequency(it, settings.a4))
                } ?: "点击琴键试听",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "标准音 A4 = ${settings.a4} Hz",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KeyboardScrollBar(
    scrollState: ScrollState,
    contentWidthPx: Float,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val thumbColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    scrollState.dispatchRawDelta(-dragAmount)
                }
            }
    ) {
        val corner = CornerRadius(size.height / 2f)
        drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
        if (contentWidthPx <= 0f || size.width <= 0f) return@Canvas
        val visibleRatio = (size.width / contentWidthPx).coerceIn(0.06f, 1f)
        val thumbWidth = (size.width * visibleRatio).coerceAtLeast(28.dp.toPx())
        val range = scrollState.maxValue.toFloat()
        val progress = if (range > 0f) scrollState.value / range else 0f
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset((size.width - thumbWidth) * progress, 0f),
            size = Size(thumbWidth, size.height),
            cornerRadius = corner
        )
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
