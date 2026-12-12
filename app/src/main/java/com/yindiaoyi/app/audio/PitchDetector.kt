package com.yindiaoyi.app.audio

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * YIN 基频检测。输入至少 3072 个 16bit 采样，使用 2048 点分析窗口，
 * 相比短窗口更能抵抗低音区的倍频错误与噪声抖动。
 * 检测范围约 98Hz - 1225Hz，覆盖 A2 - C6。
 */
class PitchDetector(private val sampleRate: Int = 44100) {

    data class Result(val frequency: Float, val confidence: Float)

    private val window = 2048
    private val tauMin = 36
    private val tauMax = 450
    private val samples = FloatArray(4096)
    private val difference = FloatArray(tauMax + 1)
    private val normalized = FloatArray(tauMax + 1)

    fun detect(
        buffer: ShortArray,
        size: Int,
        threshold: Float = 0.15f,
        rmsGate: Float = 0.008f
    ): Result? {
        if (size < window + tauMax) return null

        var energy = 0.0
        for (i in 0 until size) {
            val value = buffer[i] / 32768f
            samples[i] = value
            energy += value * value
        }
        val rms = sqrt(energy / size)
        if (rms < rmsGate) return null

        for (tau in tauMin..tauMax) {
            var sum = 0f
            var i = 0
            while (i < window) {
                val delta = samples[i] - samples[i + tau]
                sum += delta * delta
                i++
            }
            difference[tau] = sum
        }

        var runningSum = 0f
        normalized[0] = 1f
        for (tau in 1..tauMax) {
            runningSum += difference[tau]
            normalized[tau] = if (runningSum <= 0f) 1f else difference[tau] * tau / runningSum
        }

        var estimate = -1
        var tau = tauMin
        while (tau <= tauMax) {
            if (normalized[tau] < threshold) {
                while (tau + 1 <= tauMax && normalized[tau + 1] < normalized[tau]) tau++
                estimate = tau
                break
            }
            tau++
        }

        if (estimate == -1) {
            var best = tauMin
            for (t in tauMin..tauMax) {
                if (normalized[t] < normalized[best]) best = t
            }
            if (normalized[best] > threshold * 2f) return null
            estimate = best
        }

        val refinedTau = parabolic(normalized, estimate)
        if (refinedTau <= 0f) return null
        val frequency = sampleRate / refinedTau
        if (frequency < 55f || frequency > 1250f) return null

        val confidence = (1f - normalized[estimate]).coerceIn(0f, 1f)
        return Result(frequency, confidence)
    }

    private fun parabolic(values: FloatArray, tau: Int): Float {
        if (tau <= 0 || tau >= values.size - 1) return tau.toFloat()
        val before = values[tau - 1]
        val center = values[tau]
        val after = values[tau + 1]
        val denominator = 2f * (2f * center - after - before)
        if (abs(denominator) < 1e-6f) return tau.toFloat()
        return tau + (after - before) / denominator
    }
}
