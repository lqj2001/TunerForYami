@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.yindiaoyi.app.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yindiaoyi.app.data.SettingsStore
import com.yindiaoyi.app.model.NoteNaming
import com.yindiaoyi.app.model.Notes
import com.yindiaoyi.app.tuner.Intonation
import com.yindiaoyi.app.tuner.ScaleType
import com.yindiaoyi.app.tuner.ScoreView
import com.yindiaoyi.app.tuner.TunerUiState
import com.yindiaoyi.app.tuner.TunerViewModel
import com.yindiaoyi.app.tuner.TunerViewModelFactory
import com.yindiaoyi.app.ui.theme.TuneAccurate
import com.yindiaoyi.app.ui.theme.TuneFlat
import com.yindiaoyi.app.ui.theme.TuneSharp
import kotlin.math.roundToInt

@Composable
fun TunerScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPiano: () -> Unit
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val factory = remember(application, settings) {
        TunerViewModelFactory(application, settings)
    }
    val viewModel: TunerViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsState()
    var permissionDenied by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        if (granted) viewModel.start()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.reset() }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.start()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.pause()
                Lifecycle.Event.ON_RESUME -> {
                    if (ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.start()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun toggleDetection() {
        when {
            state.running -> viewModel.pause()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> viewModel.start()
            else -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun ensureRunning() {
        if (!state.running) toggleDetection()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = "音调仪",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatDuration(state.elapsedMs),
                fontFamily = FontFamily.Monospace,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    viewModel.setScoreView(
                        if (state.scoreView == ScoreView.NUMBERED) ScoreView.STAFF
                        else ScoreView.NUMBERED
                    )
                }
            ) {
                Text(state.scoreView.label, fontSize = 13.sp)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "设置")
            }
        }

        StatusRow(state = state, naming = settings.naming)

        if (state.practice.active) {
            PracticeProgress(state = state, naming = settings.naming)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (state.scoreView) {
                ScoreView.NUMBERED -> PitchRoll(
                    state = state,
                    naming = settings.naming,
                    lockRange = state.lockRange,
                    onPitchClick = viewModel::playReference,
                    modifier = Modifier.fillMaxSize()
                )
                ScoreView.STAFF -> StaffRoll(
                    state = state,
                    naming = settings.naming,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (state.range.finished) {
                RangeResultCard(
                    state = state,
                    naming = settings.naming,
                    onClose = viewModel::clearRangeTest,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(8.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { showTools = true }) {
                Text("工具")
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = when {
                    permissionDenied -> "麦克风权限被拒绝，请到系统设置中开启"
                    state.range.active -> "音域检测中，先唱最低音，再唱最高音"
                    state.practice.active && !state.practice.done -> "跟唱中，保持音准约 0.5 秒自动进入下一音"
                    state.practice.done -> "本组音阶已完成"
                    state.running -> "正在检测，保持稳定的“啊”音"
                    else -> "准备检测"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showTools) {
        TunerToolsSheet(
            state = state,
            naming = settings.naming,
            onDismiss = { showTools = false },
            onToggleLock = viewModel::setLockRange,
            onStartPractice = { start, scale, bpm ->
                viewModel.startPractice(start, scale, bpm)
                ensureRunning()
                showTools = false
            },
            onStopPractice = viewModel::stopPractice,
            onNextPractice = viewModel::nextPracticeNote,
            onPlayReference = viewModel::playPracticeReference,
            onStartRange = {
                viewModel.startRangeTest()
                ensureRunning()
                showTools = false
            },
            onFinishRange = viewModel::finishRangeTest,
            onClearRange = viewModel::clearRangeTest,
            onToggleRecording = {
                val starting = !state.recording.recording
                viewModel.toggleRecording()
                if (starting) ensureRunning()
            },
            onTogglePlayback = viewModel::togglePlayback,
            onToggleMetronome = viewModel::toggleMetronome,
            onMetronomeBpm = viewModel::setMetronomeBpm,
            onOpenPiano = {
                showTools = false
                onOpenPiano()
            }
        )
    }
}

@Composable
private fun StatusRow(state: TunerUiState, naming: NoteNaming) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val reading = state.reading
        if (reading != null) {
            Text(
                text = Notes.displayName(reading.midiNote, naming),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = signedCents(reading.deviationCents),
                color = intonationColor(reading.intonation),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = reading.intonation.label,
                color = intonationColor(reading.intonation),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${reading.stability.label} · ${reading.frequency.roundToInt()} Hz",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "—",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (state.outOfRange) "超出 C3–B5 范围" else "开口发声即可看到音高",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PracticeProgress(state: TunerUiState, naming: NoteNaming) {
    val practice = state.practice
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "音阶练习 ${(practice.stepIndex + 1).coerceAtMost(practice.totalSteps)}/${practice.totalSteps}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            practice.targetMidi?.let { target ->
                Text(
                    text = "目标 ${Notes.displayName(target, naming)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (practice.done) "已完成" else "保持 0.5 秒进入下一音",
                style = MaterialTheme.typography.bodySmall,
                color = if (practice.done) TuneAccurate else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { practice.holdProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .padding(top = 3.dp),
            color = intonationColor(state.reading?.intonation ?: Intonation.IN_TUNE)
        )
    }
}

@Composable
private fun RangeResultCard(
    state: TunerUiState,
    naming: NoteNaming,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val low = state.range.lowMidi ?: return
    val high = state.range.highMidi ?: return
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = rangeReport(low, high, naming),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClose) {
                Text("关闭", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun TunerToolsSheet(
    state: TunerUiState,
    naming: NoteNaming,
    onDismiss: () -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onStartPractice: (Int, ScaleType, Int) -> Unit,
    onStopPractice: () -> Unit,
    onNextPractice: () -> Unit,
    onPlayReference: () -> Unit,
    onStartRange: () -> Unit,
    onFinishRange: () -> Unit,
    onClearRange: () -> Unit,
    onToggleRecording: () -> Unit,
    onTogglePlayback: () -> Unit,
    onToggleMetronome: () -> Unit,
    onMetronomeBpm: (Int) -> Unit,
    onOpenPiano: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    var scaleStart by remember { mutableIntStateOf(60) }
    var scaleType by remember { mutableStateOf(ScaleType.MAJOR) }
    var scaleBpm by remember { mutableIntStateOf(80) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "练习与工具",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            ToolSection("视图") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("锁定音区", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "锁定后音高轴不再自动跟随，避免参考键盘频繁跳动",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.lockRange,
                        onCheckedChange = onToggleLock
                    )
                }
            }

            HorizontalDivider()

            ToolSection("音阶练习") {
                Text(
                    "选定起始音与音阶后播放参考音，跟唱到准确范围约 0.5 秒自动进入下一音。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScaleType.entries.forEach { type ->
                        FilterChip(
                            selected = scaleType == type,
                            onClick = { scaleType = type },
                            label = { Text(type.label) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("起始音", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Stepper(
                        value = Notes.displayName(scaleStart, naming),
                        onMinus = { scaleStart = (scaleStart - 1).coerceAtLeast(Notes.MIN_MIDI) },
                        onPlus = { scaleStart = (scaleStart + 1).coerceAtMost(Notes.MAX_MIDI - 12) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("速度", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Stepper(
                        value = "$scaleBpm BPM",
                        onMinus = { scaleBpm = (scaleBpm - 5).coerceAtLeast(40) },
                        onPlus = { scaleBpm = (scaleBpm + 5).coerceAtMost(160) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.practice.active) {
                        Button(onClick = onStopPractice) { Text("停止练习") }
                        OutlinedButton(onClick = onPlayReference) { Text("参考音") }
                        if (!state.practice.done) {
                            TextButton(onClick = onNextPractice) { Text("下一音") }
                        }
                    } else {
                        Button(onClick = { onStartPractice(scaleStart, scaleType, scaleBpm) }) {
                            Text("开始练习")
                        }
                    }
                }
            }

            HorizontalDivider()

            ToolSection("音域检测") {
                val range = state.range
                when {
                    range.active -> {
                        Text(
                            "正在采集：请先唱最低音并保持，再唱最高音并保持。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val low = range.lowMidi
                        val high = range.highMidi
                        if (low != null && high != null) {
                            Text(
                                text = rangeReport(low, high, naming),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(onClick = onFinishRange) { Text("结束并生成报告") }
                    }
                    range.finished -> {
                        val low = range.lowMidi
                        val high = range.highMidi
                        if (low != null && high != null) {
                            Text(
                                text = rangeReport(low, high, naming),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onStartRange) { Text("重新检测") }
                            TextButton(onClick = onClearRange) { Text("清除") }
                        }
                    }
                    else -> Button(onClick = onStartRange) { Text("开始音域检测") }
                }
            }

            HorizontalDivider()

            ToolSection("录音回放") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("练习录音", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (state.recording.hasRecording) {
                                "已录制 ${formatRecording(state.recording.durationMs)}，可回放对照"
                            } else {
                                "录音仅保存在本机临时文件，退出后清除"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.recording.recording,
                        onCheckedChange = { onToggleRecording() }
                    )
                }
                OutlinedButton(
                    onClick = onTogglePlayback,
                    enabled = state.recording.hasRecording
                ) {
                    Text(if (state.recording.playing) "停止回放" else "回放录音")
                }
            }

            HorizontalDivider()

            ToolSection("节拍器") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("节拍器", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (state.metronome.enabled) {
                                "第 ${state.metronome.beat + 1}/4 拍"
                            } else {
                                "用于跟唱与音阶练习时保持节奏"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.metronome.enabled,
                        onCheckedChange = { onToggleMetronome() }
                    )
                }
                Stepper(
                    value = "${state.metronome.bpm} BPM",
                    onMinus = { onMetronomeBpm(state.metronome.bpm - 5) },
                    onPlus = { onMetronomeBpm(state.metronome.bpm + 5) }
                )
            }

            HorizontalDivider()

            OutlinedButton(
                onClick = onOpenPiano,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("打开钢琴键盘")
            }
        }
    }
}

@Composable
private fun ToolSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        content()
    }
}

@Composable
private fun Stepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onMinus) { Text("−") }
        Text(
            text = value,
            modifier = Modifier.widthIn(min = 64.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        TextButton(onClick = onPlus) { Text("+") }
    }
}

private fun intonationColor(intonation: Intonation): Color = when (intonation) {
    Intonation.IN_TUNE -> TuneAccurate
    Intonation.SHARP -> TuneSharp
    Intonation.FLAT -> TuneFlat
}

private fun signedCents(value: Float): String {
    val cents = value.roundToInt()
    val sign = if (cents >= 0) "+" else ""
    return "$sign${cents}¢"
}

private fun rangeReport(low: Int, high: Int, naming: NoteNaming): String {
    val span = high - low
    val octaves = span / 12
    val semitones = span % 12
    val spanText = buildString {
        if (octaves > 0) append("$octaves 个八度")
        if (semitones > 0) {
            if (isNotEmpty()) append(" + ")
            append("$semitones 半音")
        }
        if (isEmpty()) append("同音")
    }
    return "音域 ${Notes.displayName(low, naming)} – ${Notes.displayName(high, naming)}（$spanText）"
}

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatRecording(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
