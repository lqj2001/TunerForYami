package com.yindiaoyi.app.tuner

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yindiaoyi.app.audio.PianoEngine
import com.yindiaoyi.app.audio.PitchDetector
import com.yindiaoyi.app.data.SettingsStore
import com.yindiaoyi.app.model.Notes
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TunerViewModel(
    application: Application,
    private val settings: SettingsStore
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(TunerUiState())
    val state: StateFlow<TunerUiState> = _state.asStateFlow()

    private val detector = PitchDetector(SAMPLE_RATE)
    private val previewEngine = PianoEngine(application, a4Provider = { settings.a4 })
    private val pitchFilter = PitchSmoother()
    private val stabilityWindow = ArrayDeque<Float>()
    private val blocks = mutableListOf<NoteBlock>()
    private val recordBuffer = ByteArray(HOP * 2)

    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null
    private var ticker: Job? = null

    private var toneJob: Job? = null
    private var toneMidi: Int? = null

    private var practiceHoldMs = 0f
    private var lastPitchMs = 0L

    @Volatile
    private var recordingStream: OutputStream? = null
    private var recordingFile: File? = null
    private var recordingBytes = 0L

    private var playbackThread: Thread? = null

    @Volatile
    private var playing = false

    private var metronomeJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    @Volatile
    private var running = false

    private var accumulatedMs = 0L
    private var startRealtime = 0L

    private var segmentActive = false
    private var segmentStartMs = 0L
    private var segmentLastMs = 0L
    private var segmentMidi = 0
    private var envLow = 0f
    private var envHigh = 0f
    private var segmentCentsSum = 0f
    private var segmentFrames = 0

    fun start() {
        if (running) return
        val context = getApplication<Application>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = max(minBuffer, SAMPLE_RATE / 10 * 2)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (_: Exception) {
            null
        } ?: return
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return
        }

        accumulatedMs = currentMs()
        startRealtime = SystemClock.elapsedRealtime()
        lastPitchMs = 0L
        running = true
        audioRecord = record
        try {
            record.startRecording()
        } catch (_: Exception) {
            running = false
            audioRecord = null
            record.release()
            return
        }
        audioThread = Thread({ readLoop(record) }, "pitch-detect").also {
            it.priority = Thread.MAX_PRIORITY
            it.start()
        }
        startTicker()
        _state.update { it.copy(running = true, elapsedMs = currentMs()) }
    }

    fun pause() {
        stopTone()
        if (recordingStream != null) stopRecording()
        stopMetronome()
        stopPlayback()
        if (!running) return
        val now = currentMs()
        running = false
        accumulatedMs = now
        ticker?.cancel()
        ticker = null
        if (segmentActive && now - segmentLastMs > SILENCE_MS) {
            closeSegment()
        }
        runCatching { audioRecord?.stop() }
        try {
            audioThread?.join(300)
        } catch (_: InterruptedException) {
        }
        audioThread = null
        runCatching { audioRecord?.release() }
        audioRecord = null
        _state.update {
            it.copy(
                running = false,
                elapsedMs = now,
                reading = null,
                active = null,
                signal = false,
                outOfRange = false,
                blocks = blocks.toList()
            )
        }
    }

    fun reset() {
        pause()
        clearRecording()
        accumulatedMs = 0L
        startRealtime = 0L
        blocks.clear()
        pitchFilter.reset()
        stabilityWindow.clear()
        segmentActive = false
        segmentFrames = 0
        envLow = 0f
        envHigh = 0f
        practiceHoldMs = 0f
        lastPitchMs = 0L
        _state.value = TunerUiState()
    }

    override fun onCleared() {
        reset()
        previewEngine.release()
        super.onCleared()
    }

    fun setLockRange(value: Boolean) {
        _state.update { it.copy(lockRange = value) }
    }

    fun setScoreView(view: ScoreView) {
        _state.update { it.copy(scoreView = view) }
    }

    // ---------------- 参考音 ----------------

    fun playReference(midi: Int) {
        playTone(midi.coerceIn(Notes.MIN_MIDI, Notes.MAX_MIDI), REFERENCE_DURATION_MS)
    }

    private fun playTone(midi: Int, durationMs: Long) {
        if (!settings.soundEnabled) return
        stopTone()
        toneMidi = midi
        previewEngine.noteOn(midi)
        toneJob = viewModelScope.launch {
            delay(durationMs)
            previewEngine.noteOff(midi)
            if (toneMidi == midi) {
                toneMidi = null
                toneJob = null
            }
        }
    }

    private fun stopTone() {
        toneJob?.cancel()
        toneJob = null
        toneMidi?.let(previewEngine::noteOff)
        toneMidi = null
    }

    // ---------------- 音阶练习 ----------------

    fun startPractice(startMidi: Int, scale: ScaleType, bpm: Int) {
        val start = startMidi.coerceIn(Notes.MIN_MIDI, Notes.MAX_MIDI - 12)
        val safeBpm = bpm.coerceIn(40, 200)
        val steps = scale.intervals
            .map { start + it }
            .filter { it in Notes.MIN_MIDI..Notes.MAX_MIDI }
        if (steps.isEmpty()) return
        practiceHoldMs = 0f
        _state.update {
            it.copy(
                practice = PracticeState(
                    active = true,
                    startMidi = start,
                    scale = scale,
                    bpm = safeBpm,
                    steps = steps,
                    stepIndex = 0
                )
            )
        }
        playTone(steps.first(), guideDurationMs())
    }

    fun stopPractice() {
        stopTone()
        practiceHoldMs = 0f
        _state.update { it.copy(practice = PracticeState()) }
    }

    fun nextPracticeNote() {
        advancePractice()
    }

    fun playPracticeReference() {
        _state.value.practice.targetMidi?.let { playTone(it, REFERENCE_DURATION_MS) }
    }

    private fun advancePractice() {
        val practice = _state.value.practice
        if (!practice.active) return
        val next = practice.stepIndex + 1
        practiceHoldMs = 0f
        if (next >= practice.steps.size) {
            stopTone()
            _state.update {
                it.copy(practice = practice.copy(done = true, holdProgress = 1f))
            }
            return
        }
        val target = practice.steps[next]
        _state.update {
            it.copy(practice = practice.copy(stepIndex = next, holdProgress = 0f))
        }
        playTone(target, guideDurationMs())
    }

    private fun guideDurationMs(): Long {
        val bpm = _state.value.practice.bpm.coerceIn(40, 200)
        return (60_000L / bpm) * 4 / 5
    }

    // ---------------- 音域检测 ----------------

    fun startRangeTest() {
        _state.update { it.copy(range = RangeState(active = true)) }
    }

    fun finishRangeTest() {
        _state.update {
            val range = it.range
            it.copy(range = range.copy(active = false, finished = range.lowMidi != null))
        }
    }

    fun clearRangeTest() {
        _state.update { it.copy(range = RangeState()) }
    }

    // ---------------- 录音与回放 ----------------

    fun toggleRecording() {
        if (_state.value.recording.recording) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    private fun startRecording() {
        val file = File(getApplication<Application>().cacheDir, "practice_take.pcm")
        val stream = runCatching { FileOutputStream(file).buffered() }.getOrNull() ?: return
        recordingStream = stream
        recordingFile = file
        recordingBytes = 0L
        _state.update { it.copy(recording = RecordingState(recording = true)) }
    }

    private fun stopRecording() {
        val stream = recordingStream
        recordingStream = null
        runCatching { stream?.flush() }
        runCatching { stream?.close() }
        val bytes = recordingBytes
        _state.update {
            it.copy(
                recording = RecordingState(
                    recording = false,
                    hasRecording = bytes > 0,
                    durationMs = bytes * 1000L / (2L * SAMPLE_RATE)
                )
            )
        }
    }

    fun togglePlayback() {
        if (playing) stopPlayback() else startPlayback()
    }

    private fun startPlayback() {
        val file = recordingFile ?: return
        if (!file.exists() || file.length() == 0L) return
        stopPlayback()
        playing = true
        _state.update { it.copy(recording = it.recording.copy(playing = true)) }
        playbackThread = Thread({
            val track = createPlaybackTrack()
            if (track == null) {
                playing = false
                _state.update { it.copy(recording = it.recording.copy(playing = false)) }
                return@Thread
            }
            track.play()
            runCatching {
                FileInputStream(file).buffered().use { input ->
                    val buffer = ByteArray(4096)
                    while (playing) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        track.write(buffer, 0, read)
                    }
                }
            }
            runCatching { track.stop() }
            track.release()
            playing = false
            _state.update { it.copy(recording = it.recording.copy(playing = false)) }
        }, "take-playback").also { it.start() }
    }

    private fun stopPlayback() {
        playing = false
        playbackThread?.let {
            runCatching { it.join(120) }
        }
        playbackThread = null
        _state.update { it.copy(recording = it.recording.copy(playing = false)) }
    }

    private fun clearRecording() {
        stopPlayback()
        val stream = recordingStream
        recordingStream = null
        runCatching { stream?.close() }
        recordingFile?.delete()
        recordingFile = null
        recordingBytes = 0L
        _state.update { it.copy(recording = RecordingState()) }
    }

    private fun createPlaybackTrack(): AudioTrack? {
        return runCatching {
            val bufferBytes = max(
                AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ),
                SAMPLE_RATE / 10 * 2
            )
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferBytes)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                null
            } else {
                track
            }
        }.getOrNull()
    }

    // ---------------- 节拍器 ----------------

    fun toggleMetronome() {
        if (_state.value.metronome.enabled) stopMetronome() else startMetronome()
    }

    fun setMetronomeBpm(bpm: Int) {
        val safe = bpm.coerceIn(40, 200)
        val wasEnabled = _state.value.metronome.enabled
        _state.update { it.copy(metronome = it.metronome.copy(bpm = safe)) }
        if (wasEnabled) startMetronome()
    }

    private fun startMetronome() {
        stopMetronome()
        val generator = runCatching {
            ToneGenerator(AudioManager.STREAM_MUSIC, 70)
        }.getOrNull() ?: return
        toneGenerator = generator
        _state.update {
            it.copy(metronome = it.metronome.copy(enabled = true, beat = 0))
        }
        metronomeJob = viewModelScope.launch {
            var count = 0
            while (isActive) {
                val bpm = _state.value.metronome.bpm.coerceIn(40, 200)
                val accent = count % 4 == 0
                runCatching {
                    generator.startTone(
                        if (accent) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP,
                        50
                    )
                }
                _state.update { it.copy(metronome = it.metronome.copy(beat = count % 4)) }
                count++
                delay(60_000L / bpm)
            }
        }
    }

    private fun stopMetronome() {
        metronomeJob?.cancel()
        metronomeJob = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        _state.update {
            it.copy(metronome = it.metronome.copy(enabled = false, beat = 0))
        }
    }

    // ---------------- 检测线程 ----------------

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive && running) {
                _state.update { it.copy(elapsedMs = currentMs()) }
                delay(50L)
            }
        }
    }

    private fun currentMs(): Long {
        return accumulatedMs + if (running) SystemClock.elapsedRealtime() - startRealtime else 0L
    }

    private fun readLoop(record: AudioRecord) {
        val hop = HOP
        val ring = ShortArray(hop * 3)
        val chunk = ShortArray(hop)
        var filled = 0
        try {
            while (running) {
                val read = record.read(chunk, 0, hop)
                if (read <= 0) continue
                writeRecording(chunk, read)
                if (filled + read > ring.size) filled = 0
                System.arraycopy(chunk, 0, ring, filled, read)
                filled += read
                if (filled < ring.size) continue

                val result = detector.detect(
                    ring,
                    ring.size,
                    settings.sensitivity.yinThreshold
                )
                val now = currentMs()
                // 置信度不足的帧不参与计算，避免噪声把曲线带偏
                if (result != null && result.confidence >= MIN_CONFIDENCE) {
                    val rawMidi = Notes.frequencyToMidi(
                        result.frequency.toDouble(),
                        settings.a4
                    )
                    val midiFloat = pitchFilter.filter(rawMidi, now)
                    val frequency = (settings.a4 *
                        2.0.pow(((midiFloat - 69f) / 12f).toDouble())).toFloat()
                    if (midiFloat < Notes.MIN_MIDI - 0.5f || midiFloat > Notes.MAX_MIDI + 0.5f) {
                        onOutOfRange(now)
                    } else {
                        onPitch(now, midiFloat, frequency)
                    }
                } else {
                    onSilence(now)
                }

                System.arraycopy(ring, hop, ring, 0, ring.size - hop)
                filled = ring.size - hop
            }
        } catch (_: Exception) {
            // 录音被停止或设备异常时直接退出检测线程。
        }
    }

    private fun writeRecording(chunk: ShortArray, read: Int) {
        val stream = recordingStream ?: return
        for (i in 0 until read) {
            val value = chunk[i].toInt()
            recordBuffer[i * 2] = (value and 0xFF).toByte()
            recordBuffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        runCatching { stream.write(recordBuffer, 0, read * 2) }
            .onSuccess { recordingBytes += read * 2 }
    }

    private fun updateStability(midiFloat: Float): Stability {
        stabilityWindow.addLast(midiFloat)
        while (stabilityWindow.size > STABILITY_WINDOW) {
            stabilityWindow.removeFirst()
        }
        if (stabilityWindow.size < 6) return Stability.STEADY
        val mean = stabilityWindow.average()
        var variance = 0.0
        for (value in stabilityWindow) {
            val delta = value - mean
            variance += delta * delta
        }
        val stdCents = (sqrt(variance / stabilityWindow.size) * 100.0).toFloat()
        return when {
            stdCents <= 15f -> Stability.STEADY
            stdCents <= 35f -> Stability.SLIGHT
            else -> Stability.UNSTEADY
        }
    }

    private fun onPitch(nowMs: Long, midiFloat: Float, frequency: Float) {
        val nearest = midiFloat.roundToInt()
        if (!segmentActive) {
            startSegment(nowMs, nearest, midiFloat)
        } else if (nearest != segmentMidi && abs(midiFloat - segmentMidi) > 0.65f) {
            closeSegment()
            startSegment(nowMs, nearest, midiFloat)
        } else {
            trackEnvelope(midiFloat)
            segmentLastMs = nowMs
            segmentCentsSum += (midiFloat - segmentMidi) * 100f
            segmentFrames++
        }

        val cents = (midiFloat - nearest) * 100f
        val stability = updateStability(midiFloat)
        val practice = _state.value.practice
        val target = if (practice.active && !practice.done) practice.targetMidi else null
        val targetCents = target?.let { (midiFloat - it) * 100f }
        val deviation = targetCents ?: cents
        val intonation = when {
            deviation > ACCURATE_CENTS -> Intonation.SHARP
            deviation < -ACCURATE_CENTS -> Intonation.FLAT
            else -> Intonation.IN_TUNE
        }

        val frameDelta = if (lastPitchMs == 0L) {
            23f
        } else {
            (nowMs - lastPitchMs).toFloat().coerceIn(5f, 80f)
        }
        lastPitchMs = nowMs

        if (practice.active && !practice.done) {
            if (target != null && targetCents != null && abs(targetCents) <= ACCURATE_CENTS) {
                practiceHoldMs += frameDelta
            } else {
                practiceHoldMs = max(0f, practiceHoldMs - frameDelta * 1.5f)
            }
        }

        var range = _state.value.range
        if (range.active) {
            range = range.copy(
                lowMidi = range.lowMidi?.let { min(it, nearest) } ?: nearest,
                highMidi = range.highMidi?.let { max(it, nearest) } ?: nearest
            )
        }

        val practiceUi = if (practice.active) {
            practice.copy(holdProgress = (practiceHoldMs / HOLD_MS).coerceIn(0f, 1f))
        } else {
            practice
        }

        _state.update {
            it.copy(
                reading = TunerReading(
                    midi = midiFloat,
                    midiNote = nearest,
                    cents = cents,
                    frequency = frequency,
                    intonation = intonation,
                    stability = stability,
                    targetMidi = target,
                    targetCents = targetCents
                ),
                active = ActiveNote(
                    startSec = segmentStartMs / 1000f,
                    midi = segmentMidi,
                    lowMidi = envLow,
                    highMidi = envHigh,
                    cents = deviation
                ),
                signal = true,
                outOfRange = false,
                practice = practiceUi,
                range = range
            )
        }

        if (practice.active && !practice.done && practiceHoldMs >= HOLD_MS) {
            advancePractice()
        }
    }

    private fun onSilence(nowMs: Long) {
        if (practiceHoldMs > 0f) {
            practiceHoldMs = max(0f, practiceHoldMs - 45f)
            _state.update {
                it.copy(
                    practice = it.practice.copy(
                        holdProgress = (practiceHoldMs / HOLD_MS).coerceIn(0f, 1f)
                    )
                )
            }
        }
        if (segmentActive && nowMs - segmentLastMs > SILENCE_MS) {
            closeSegment()
            pitchFilter.reset()
            stabilityWindow.clear()
        }
        if (segmentActive || _state.value.signal) {
            _state.update {
                it.copy(reading = null, active = null, signal = false, outOfRange = false)
            }
        }
    }

    private fun onOutOfRange(nowMs: Long) {
        if (segmentActive && nowMs - segmentLastMs > SILENCE_MS) {
            closeSegment()
            pitchFilter.reset()
            stabilityWindow.clear()
        }
        _state.update {
            it.copy(reading = null, active = null, signal = false, outOfRange = true)
        }
    }

    private fun startSegment(nowMs: Long, midi: Int, midiFloat: Float) {
        segmentActive = true
        segmentStartMs = nowMs
        segmentLastMs = nowMs
        segmentMidi = midi
        envLow = midiFloat
        envHigh = midiFloat
        segmentCentsSum = (midiFloat - midi) * 100f
        segmentFrames = 1
    }

    /**
     * 音块上下边界使用包络跟随：向外扩展即时生效，向内收缩缓慢回落，
     * 这样单帧离群值不会把音块瞬间拉高，也不会一直保持异常高度。
     */
    private fun trackEnvelope(midiFloat: Float) {
        envLow = if (midiFloat < envLow) {
            midiFloat
        } else {
            envLow + (midiFloat - envLow) * ENV_RELEASE
        }
        envHigh = if (midiFloat > envHigh) {
            midiFloat
        } else {
            envHigh + (midiFloat - envHigh) * ENV_RELEASE
        }
        envLow = max(envLow, midiFloat - ENV_MAX_HALF)
        envHigh = min(envHigh, midiFloat + ENV_MAX_HALF)
    }

    private fun closeSegment() {
        if (!segmentActive) return
        val duration = segmentLastMs - segmentStartMs
        if (duration >= MIN_BLOCK_MS && segmentFrames >= 3) {
            blocks.add(
                NoteBlock(
                    startSec = segmentStartMs / 1000f,
                    endSec = segmentLastMs / 1000f,
                    midi = segmentMidi,
                    lowMidi = envLow,
                    highMidi = envHigh,
                    avgCents = if (segmentFrames > 0) segmentCentsSum / segmentFrames else 0f
                )
            )
            if (blocks.size > MAX_BLOCKS) blocks.removeAt(0)
        }
        segmentActive = false
        segmentFrames = 0
        segmentCentsSum = 0f
        _state.update { it.copy(blocks = blocks.toList(), active = null) }
    }

    private companion object {
        const val SAMPLE_RATE = 44100
        const val HOP = 1024
        const val STABILITY_WINDOW = 12
        const val MIN_CONFIDENCE = 0.45f
        const val ENV_RELEASE = 0.06f
        const val ENV_MAX_HALF = 0.35f
        const val SILENCE_MS = 180L
        const val MIN_BLOCK_MS = 300L
        const val MAX_BLOCKS = 512
        const val ACCURATE_CENTS = 25f
        const val HOLD_MS = 500f
        const val REFERENCE_DURATION_MS = 900L
    }
}

class TunerViewModelFactory(
    private val application: Application,
    private val settings: SettingsStore
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return TunerViewModel(application, settings) as T
    }
}

/**
 * One-Euro 自适应音高滤波，单位为半音。
 *
 * 音高平稳时使用较低截止频率压制抖动；音高变化越快，截止频率越高，
 * 从而在"稳定显示"与"快速跟随换音"之间自动取得平衡。
 */
private class PitchSmoother(
    private val minCutoff: Float = 0.45f,
    private val beta: Float = 0.18f,
    private val derivativeCutoff: Float = 1f
) {
    private var initialized = false
    private var value = 0f
    private var derivative = 0f
    private var lastMs = 0L
    private val recentRaw = ArrayDeque<Float>(MEDIAN_SIZE)

    fun reset() {
        initialized = false
        value = 0f
        derivative = 0f
        lastMs = 0L
        recentRaw.clear()
    }

    fun filter(input: Float, nowMs: Long): Float {
        if (recentRaw.size == MEDIAN_SIZE) recentRaw.removeFirst()
        recentRaw.addLast(input)
        // 先做 3 帧中值预筛，单帧倍频错误或毛刺会被直接剔除
        val stable = if (recentRaw.size == MEDIAN_SIZE) {
            recentRaw.sorted()[MEDIAN_SIZE / 2]
        } else {
            input
        }

        if (!initialized) {
            initialized = true
            value = stable
            lastMs = nowMs
            return stable
        }
        val dt = ((nowMs - lastMs).coerceIn(1L, 120L)) / 1000f
        lastMs = nowMs
        val rawDerivative = (stable - value) / dt
        derivative += alpha(derivativeCutoff, dt) * (rawDerivative - derivative)

        // 明显换音时直接跟随，避免曲线缓慢滑向新音高
        if (abs(stable - value) > JUMP_SEMITONES) {
            value = stable
            derivative = 0f
            return stable
        }

        val cutoff = minCutoff + beta * abs(derivative)
        value += alpha(cutoff, dt) * (stable - value)
        return value
    }

    private fun alpha(cutoff: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }

    private companion object {
        const val MEDIAN_SIZE = 3
        const val JUMP_SEMITONES = 1.2f
    }
}
