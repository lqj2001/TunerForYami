package com.yindiaoyi.app.tuner

/** 音准判定：偏低、准确、偏高。 */
enum class Intonation(val label: String) {
    FLAT("偏低"),
    IN_TUNE("准"),
    SHARP("偏高")
}

/** 发声稳定性：根据最近若干帧的音高抖动程度评估。 */
enum class Stability(val label: String) {
    STEADY("稳定"),
    SLIGHT("略飘"),
    UNSTEADY("发飘")
}

/** 可视化记谱方式。 */
enum class ScoreView(val label: String) {
    NUMBERED("简谱"),
    STAFF("五线谱")
}

/** 音阶类型，intervals 为相对起始音的半音偏移。 */
enum class ScaleType(val label: String, val intervals: IntArray) {
    MAJOR("大调", intArrayOf(0, 2, 4, 5, 7, 9, 11, 12)),
    MINOR("自然小调", intArrayOf(0, 2, 3, 5, 7, 8, 10, 12)),
    PENTATONIC("五声音阶", intArrayOf(0, 2, 4, 7, 9, 12)),
    CHROMATIC("半音阶", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12))
}

/** 当前实时音高。midi 为连续值，midiNote 为最近的半音。 */
data class TunerReading(
    val midi: Float,
    val midiNote: Int,
    val cents: Float,
    val frequency: Float,
    val intonation: Intonation,
    val stability: Stability,
    val targetMidi: Int? = null,
    val targetCents: Float? = null
) {
    /** 用于偏差展示的音分值：练习中相对目标音，否则相对最近半音。 */
    val deviationCents: Float get() = targetCents ?: cents
}

/** 检测完成后落在轨迹上的一个音块。时间单位为秒。 */
data class NoteBlock(
    val startSec: Float,
    val endSec: Float,
    val midi: Int,
    val lowMidi: Float,
    val highMidi: Float,
    val avgCents: Float
)

/** 正在发声、尚未收尾的音块。 */
data class ActiveNote(
    val startSec: Float,
    val midi: Int,
    val lowMidi: Float,
    val highMidi: Float,
    val cents: Float
)

/** 音阶跟唱练习状态。 */
data class PracticeState(
    val active: Boolean = false,
    val startMidi: Int = 60,
    val scale: ScaleType = ScaleType.MAJOR,
    val bpm: Int = 80,
    val steps: List<Int> = emptyList(),
    val stepIndex: Int = 0,
    val done: Boolean = false,
    val holdProgress: Float = 0f
) {
    val targetMidi: Int? get() = steps.getOrNull(stepIndex)
    val totalSteps: Int get() = steps.size
}

/** 音域检测状态。 */
data class RangeState(
    val active: Boolean = false,
    val lowMidi: Int? = null,
    val highMidi: Int? = null,
    val finished: Boolean = false
)

/** 练习录音与回放状态。 */
data class RecordingState(
    val recording: Boolean = false,
    val hasRecording: Boolean = false,
    val playing: Boolean = false,
    val durationMs: Long = 0L
)

/** 节拍器状态，beat 为当前四拍中的位置（0-3）。 */
data class MetronomeState(
    val enabled: Boolean = false,
    val bpm: Int = 80,
    val beat: Int = 0
)

data class TunerUiState(
    val running: Boolean = false,
    val elapsedMs: Long = 0L,
    val reading: TunerReading? = null,
    val blocks: List<NoteBlock> = emptyList(),
    val active: ActiveNote? = null,
    val signal: Boolean = false,
    val outOfRange: Boolean = false,
    val lockRange: Boolean = false,
    val scoreView: ScoreView = ScoreView.NUMBERED,
    val practice: PracticeState = PracticeState(),
    val range: RangeState = RangeState(),
    val recording: RecordingState = RecordingState(),
    val metronome: MetronomeState = MetronomeState()
)
