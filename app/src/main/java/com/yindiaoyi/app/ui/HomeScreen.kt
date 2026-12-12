package com.yindiaoyi.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yindiaoyi.app.data.SettingsStore

@Composable
fun HomeScreen(
    settings: SettingsStore,
    onOpenPiano: () -> Unit,
    onOpenTuner: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "功能选择",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "选择要使用的功能",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "设置")
            }
        }

        Spacer(Modifier.height(24.dp))

        FeatureCard(
            title = "钢琴模拟器",
            description = "C3–B5 三个八度，真实钢琴采样与自然延音",
            onClick = onOpenPiano
        ) {
            PianoGlyph()
        }

        Spacer(Modifier.height(14.dp))

        FeatureCard(
            title = "音调仪",
            description = "实时检测人声音高，支持音阶跟唱与音域检测",
            onClick = onOpenTuner
        ) {
            TunerGlyph()
        }

        Spacer(Modifier.weight(1f))

        Text(
            text = "标准音 A4 = ${settings.a4} Hz · 音频仅在本机处理",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun FeatureCard(
    title: String,
    description: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PianoGlyph() {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(Modifier.size(30.dp)) {
        val outline = 1.6.dp.toPx()
        val top = size.height * 0.22f
        val boardHeight = size.height * 0.56f
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, top),
            size = Size(size.width, boardHeight),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = outline)
        )
        val whites = 5
        for (i in 1 until whites) {
            val x = size.width * i / whites
            drawLine(
                color = color.copy(alpha = 0.55f),
                start = Offset(x, top),
                end = Offset(x, top + boardHeight),
                strokeWidth = 1.dp.toPx()
            )
        }
        val blackWidth = size.width / whites * 0.5f
        val blackHeight = boardHeight * 0.58f
        for (i in intArrayOf(0, 1, 3, 4)) {
            val x = size.width * (i + 1) / whites - blackWidth / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, top),
                size = Size(blackWidth, blackHeight),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun TunerGlyph() {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(Modifier.size(30.dp)) {
        val ratios = floatArrayOf(0.34f, 0.58f, 0.92f, 0.5f, 0.74f)
        val slot = size.width / ratios.size
        val barWidth = slot * 0.46f
        ratios.forEachIndexed { index, ratio ->
            val barHeight = size.height * ratio
            drawRoundRect(
                color = color,
                topLeft = Offset(index * slot + (slot - barWidth) / 2f, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}
