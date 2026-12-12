package com.yindiaoyi.app.model

import kotlin.math.ln
import kotlin.math.pow

enum class NoteNaming { CDE, SOLFEGE }

/**
 * 以 MIDI 音号为中心的音高工具。C3 = 48，B5 = 83，A4 = 69。
 */
object Notes {
    const val MIN_MIDI = 48
    const val MAX_MIDI = 83
    const val DETECT_MIN_MIDI = 45
    const val DETECT_MAX_MIDI = 84

    private val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val solfege = arrayOf("do", "di", "re", "ri", "mi", "fa", "fi", "sol", "si", "la", "li", "ti")
    private val degree = arrayOf("1", "#1", "2", "#2", "3", "4", "#4", "5", "#5", "6", "#6", "7")
    private val letterOffsets = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)

    fun pitchClass(midi: Int): Int = ((midi % 12) + 12) % 12

    fun isBlack(midi: Int): Boolean = names[pitchClass(midi)].contains('#')

    /** 该音上方是否存在黑键（C、D、F、G、A 上有）。 */
    fun hasBlackAbove(midi: Int): Boolean {
        return when (pitchClass(midi)) {
            0, 2, 5, 7, 9 -> true
            else -> false
        }
    }

    fun octave(midi: Int): Int = midi / 12 - 1

    fun baseName(midi: Int): String = names[pitchClass(midi)]

    fun isSharp(midi: Int): Boolean = names[pitchClass(midi)].contains('#')

    /** 简谱度数标签，如 1、#4、7。 */
    fun degreeName(midi: Int): String = degree[pitchClass(midi)]

    /**
     * 全音阶序号，用于五线谱纵向定位。
     * C4 = 28，E4 = 30（高音谱表底线），F5 = 38（高音谱表顶线）。
     */
    fun diatonicStep(midi: Int): Int = octave(midi) * 7 + letterOffsets[pitchClass(midi)]

    fun displayName(midi: Int, naming: NoteNaming): String = when (naming) {
        NoteNaming.CDE -> "${baseName(midi)}${octave(midi)}"
        NoteNaming.SOLFEGE -> "${solfege[pitchClass(midi)]}${octave(midi)}"
    }

    /** 音高轴与琴键上的短标签。 */
    fun shortLabel(midi: Int, naming: NoteNaming): String = when (naming) {
        NoteNaming.CDE -> baseName(midi)
        NoteNaming.SOLFEGE -> degree[pitchClass(midi)]
    }

    fun frequency(midi: Int, a4: Int): Double = a4 * 2.0.pow((midi - 69) / 12.0)

    fun frequencyToMidi(frequency: Double, a4: Int): Float {
        return (69.0 + 12.0 * ln(frequency / a4) / ln(2.0)).toFloat()
    }
}
