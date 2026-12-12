package com.yindiaoyi.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yindiaoyi.app.model.NoteNaming

enum class Sensitivity(val label: String, val yinThreshold: Float) {
    LOW("低", 0.10f),
    MEDIUM("中", 0.15f),
    HIGH("高", 0.22f)
}

enum class ThemeMode(val label: String) {
    LIGHT("浅色"),
    DARK("深色"),
    SYSTEM("跟随系统")
}

class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("yindiaoyi_settings", Context.MODE_PRIVATE)

    var naming by mutableStateOf(readNaming())
        private set

    var a4 by mutableStateOf(prefs.getInt(KEY_A4, 440).coerceIn(430, 450))
        private set

    var sensitivity by mutableStateOf(readSensitivity())
        private set

    var theme by mutableStateOf(readTheme())
        private set

    var soundEnabled by mutableStateOf(prefs.getBoolean(KEY_SOUND, true))
        private set

    var hapticsEnabled by mutableStateOf(prefs.getBoolean(KEY_HAPTICS, true))
        private set

    fun updateNaming(value: NoteNaming) {
        naming = value
        prefs.edit().putString(KEY_NAMING, value.name).apply()
    }

    fun updateA4(value: Int) {
        val safe = value.coerceIn(430, 450)
        a4 = safe
        prefs.edit().putInt(KEY_A4, safe).apply()
    }

    fun updateSensitivity(value: Sensitivity) {
        sensitivity = value
        prefs.edit().putString(KEY_SENSITIVITY, value.name).apply()
    }

    fun updateTheme(value: ThemeMode) {
        theme = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun updateSoundEnabled(value: Boolean) {
        soundEnabled = value
        prefs.edit().putBoolean(KEY_SOUND, value).apply()
    }

    fun updateHapticsEnabled(value: Boolean) {
        hapticsEnabled = value
        prefs.edit().putBoolean(KEY_HAPTICS, value).apply()
    }

    private fun readNaming(): NoteNaming {
        val raw = prefs.getString(KEY_NAMING, NoteNaming.SOLFEGE.name)
        return if (raw == NoteNaming.CDE.name) NoteNaming.CDE else NoteNaming.SOLFEGE
    }

    private fun readSensitivity(): Sensitivity {
        val raw = prefs.getString(KEY_SENSITIVITY, Sensitivity.MEDIUM.name)
        return Sensitivity.entries.firstOrNull { it.name == raw } ?: Sensitivity.MEDIUM
    }

    private fun readTheme(): ThemeMode {
        val raw = prefs.getString(KEY_THEME, ThemeMode.LIGHT.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.LIGHT
    }

    private companion object {
        const val KEY_NAMING = "naming"
        const val KEY_A4 = "a4"
        const val KEY_SENSITIVITY = "sensitivity"
        const val KEY_THEME = "theme"
        const val KEY_SOUND = "sound"
        const val KEY_HAPTICS = "haptics"
    }
}
