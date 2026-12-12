package com.yindiaoyi.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.yindiaoyi.app.model.Notes
import java.io.File
import java.io.IOException

/**
 * 真实钢琴采样音源。
 *
 * 采样取自 FluidR3 Grand Piano（CC BY 3.0），C3-B5 每个半音都有独立采样，
 * 不再通过跨音变速模拟其他琴键。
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

    private val soundIds = IntArray(SAMPLE_NAMES.size)
    private val activeStreams = HashMap<Int, Int>()

    @Volatile
    private var volume = 0.8f

    @Volatile
    private var released = false

    init {
        SAMPLE_NAMES.indices.forEach { index ->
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
        val index = target - Notes.MIN_MIDI
        val soundId = soundIds[index]
        if (soundId == 0) return

        activeStreams.remove(target)?.let { pool.stop(it) }

        // 每个琴键使用对应的原生采样，仅按 A4 设置做整体校准。
        val rate = a4Provider().toFloat() / 440f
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

    private companion object {
        const val MAX_STREAMS = 24
        const val FADE_STEPS = 4
        const val FADE_INTERVAL_MS = 25L

        val SAMPLE_NAMES = arrayOf(
            "C3", "Db3", "D3", "Eb3", "E3", "F3", "Gb3", "G3", "Ab3", "A3", "Bb3", "B3",
            "C4", "Db4", "D4", "Eb4", "E4", "F4", "Gb4", "G4", "Ab4", "A4", "Bb4", "B4",
            "C5", "Db5", "D5", "Eb5", "E5", "F5", "Gb5", "G5", "Ab5", "A5", "Bb5", "B5"
        )
    }
}
