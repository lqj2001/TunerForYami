package com.yindiaoyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yindiaoyi.app.data.Sensitivity
import com.yindiaoyi.app.data.SettingsStore
import com.yindiaoyi.app.data.ThemeMode
import com.yindiaoyi.app.model.NoteNaming
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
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
                text = "设置",
                style = MaterialTheme.typography.titleLarge
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            SettingSection("音名体系") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoteNaming.entries.forEach { option ->
                        FilterChip(
                            selected = settings.naming == option,
                            onClick = { settings.updateNaming(option) },
                            label = {
                                Text(if (option == NoteNaming.CDE) "CDE" else "唱名")
                            }
                        )
                    }
                }
            }

            SettingSection("标准音 A4") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${settings.a4} Hz",
                        modifier = Modifier.width(72.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.a4.toFloat(),
                        onValueChange = { settings.updateA4(it.roundToInt()) },
                        valueRange = 430f..450f,
                        steps = 19,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SettingSection("麦克风灵敏度") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Sensitivity.entries.forEach { option ->
                        FilterChip(
                            selected = settings.sensitivity == option,
                            onClick = { settings.updateSensitivity(option) },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            SettingSection("主题") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { option ->
                        FilterChip(
                            selected = settings.theme == option,
                            onClick = { settings.updateTheme(option) },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            SettingSection("反馈") {
                SwitchRow(
                    title = "琴键音效",
                    checked = settings.soundEnabled,
                    onCheckedChange = { settings.updateSoundEnabled(it) }
                )
                SwitchRow(
                    title = "触感反馈",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = { settings.updateHapticsEnabled(it) }
                )
            }

            SettingSection("关于") {
                Text(
                    text = "音频仅在设备本地实时处理，不上传、不保存。检测范围 C3–B5。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "钢琴音色：FluidR3 Grand Piano（CC BY 3.0），经 MIDI.js Soundfonts 发布。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
