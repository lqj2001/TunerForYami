package com.yindiaoyi.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.yindiaoyi.app.model.Notes
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.pow

/**
 * 真实钢琴采样音源。
 *
 * 采样取自 Salamander Grand Piano（CC BY 3.0），存放在 assets/piano 下，
 * 每隔 3 个半音一个采样，播放时通过 SoundPool 的 rate 调整到目标音高。
 */
class PianoEngine(
    context: Context,
    private val a4Provider: () -> Int = { 440 }
) {

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .build()

    private val soundIds = IntArray(SAMPLE_MIDI.size)
    private val activeStreams = HashMap<Int, Int>()

    @Volatile
    private var volume = 0.8f

    @Volatile
    private var released = false

    init {
        SAMPLE_MIDI.indices.forEach { index ->
            soundIds[index] = loadSample(SAMPLE_NAMES[index])
        }
    }

    /** MP3 在 assets 中默认不压缩，可直接用 AssetFileDescriptor 加载；失败时回退到缓存文件。 */
    private fun loadSample(name: String): Int {
        val assetPath = "piano/$name.mp3"
        return try {
            appContext.assets.openFd(assetPath).use { descriptor ->
                pool.load(descriptor, 1)
            }
        } catch (e: IOException) {
            try {
                val file = File(appContext.cacheDir, "piano_$name.mp3")
                if (!file.exists()) {
                    appContext.assets.open(assetPath).use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                pool.load(file.absolutePath, 1)
            } catch (e: IOException) {
                0
            }
        }
    }

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        activeStreams.values.forEach { streamId ->
            pool.setVolume(streamId, volume, volume)
        }
    }

    fun noteOn(midi: Int) {
        if (released) return
        val target = midi.coerceIn(Notes.MIN_MIDI, Notes.MAX_MIDI)
        val index = nearestSampleIndex(target)
        val soundId = soundIds[index]
        if (soundId == 0) return

        activeStreams.remove(target)?.let { pool.stop(it) }

        val semitones = target - SAMPLE_MIDI[index]
        val tuning = a4Provider().toFloat() / 440f
        val rate = (2.0.pow(semitones / 12.0).toFloat() * tuning)
            .coerceIn(MIN_RATE, MAX_RATE)

        val streamId = pool.play(soundId, volume, volume, 1, 0, rate)
        if (streamId != 0) activeStreams[target] = streamId
    }

    fun noteOff(midi: Int) {
        val streamId = activeStreams.remove(midi) ?: return
        fadeOut(streamId)
    }

    /** 立即停掉所有正在发声的琴音。 */
    fun stopAll() {
        activeStreams.values.forEach { pool.stop(it) }
        activeStreams.clear()
    }

    fun release() {
        released = true
        handler.removeCallbacksAndMessages(null)
        activeStreams.clear()
        pool.release()
    }

    /** 松开琴键时做约 100ms 的快速淡出，避免直接截断产生爆音。 */
    private fun fadeOut(streamId: Int) {
        for (step in 1..FADE_STEPS) {
            handler.postDelayed({
                if (released) return@postDelayed
                if (step == FADE_STEPS) {
                    pool.stop(streamId)
                } else {
                    val value = volume * (1f - step.toFloat() / FADE_STEPS)
                    pool.setVolume(streamId, value, value)
                }
            }, FADE_INTERVAL_MS * step)
        }
    }

    private fun nearestSampleIndex(midi: Int): Int {
        var best = 0
        var bestDistance = abs(midi - SAMPLE_MIDI[0])
        for (i in 1 until SAMPLE_MIDI.size) {
            val distance = abs(midi - SAMPLE_MIDI[i])
            if (distance < bestDistance) {
                best = i
                bestDistance = distance
            }
        }
        return best
    }

    private companion object {
        const val MAX_STREAMS = 24
        const val MIN_RATE = 0.5f
        const val MAX_RATE = 2.0f
        const val FADE_STEPS = 4
        const val FADE_INTERVAL_MS = 25L

        val SAMPLE_MIDI = intArrayOf(45, 48, 51, 54, 57, 60, 63, 66, 69, 72, 75, 78, 81, 84)
        val SAMPLE_NAMES = arrayOf(
            "A2", "C3", "D#3", "F#3", "A3", "C4", "D#4",
            "F#4", "A4", "C5", "D#5", "F#5", "A5", "C6"
        )
    }
}
