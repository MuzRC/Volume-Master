package com.musa.volumemaster.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musa.volumemaster.data.LocalizedStrings
import com.musa.volumemaster.data.PresetConfig
import com.musa.volumemaster.data.PresetSetting
import com.musa.volumemaster.ui.theme.BorderDark
import com.musa.volumemaster.ui.theme.IndigoGlow
import com.musa.volumemaster.ui.theme.NeonCyan
import com.musa.volumemaster.ui.theme.RoseGlow
import com.musa.volumemaster.ui.theme.SurfaceCard
import com.musa.volumemaster.ui.theme.TextMuted
import com.musa.volumemaster.ui.theme.TextPrimary
import com.musa.volumemaster.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun VolumeSettingsScreen(
    presetConfig: PresetConfig,
    strings: LocalizedStrings,
    onPreviewConfig: (PresetConfig) -> Unit,
    onCommitConfig: () -> Unit,
    onResetConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.profileConfigTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = strings.profileConfigSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = onResetConfig,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderDark, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = strings.resetDefaultDesc,
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Kad Mod Senyap
        item {
            PresetConfigCard(
                title = strings.modeSilentTitle,
                description = strings.modeSilentDesc,
                icon = Icons.Default.NotificationsOff,
                accentColor = RoseGlow,
                setting = presetConfig.silent,
                mediaLabel = strings.sliderMediaLabel,
                otherLabel = strings.sliderOtherLabel,
                onSettingPreview = { updated ->
                    onPreviewConfig(presetConfig.copy(silent = updated))
                },
                onSettingCommit = onCommitConfig
            )
        }

        // Kad Mod Sederhana
        item {
            PresetConfigCard(
                title = strings.modeMediumTitle,
                description = strings.modeMediumDesc,
                icon = Icons.Default.VolumeDown,
                accentColor = IndigoGlow,
                setting = presetConfig.medium,
                mediaLabel = strings.sliderMediaLabel,
                otherLabel = strings.sliderOtherLabel,
                onSettingPreview = { updated ->
                    onPreviewConfig(presetConfig.copy(medium = updated))
                },
                onSettingCommit = onCommitConfig
            )
        }

        // Kad Mod Nyaring
        item {
            PresetConfigCard(
                title = strings.modeLoudTitle,
                description = strings.modeLoudDesc,
                icon = Icons.Default.VolumeUp,
                accentColor = NeonCyan,
                setting = presetConfig.loud,
                mediaLabel = strings.sliderMediaLabel,
                otherLabel = strings.sliderOtherLabel,
                onSettingPreview = { updated ->
                    onPreviewConfig(presetConfig.copy(loud = updated))
                },
                onSettingCommit = onCommitConfig
            )
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PresetConfigCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    setting: PresetSetting,
    mediaLabel: String,
    otherLabel: String,
    onSettingPreview: (PresetSetting) -> Unit,
    onSettingCommit: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, BorderDark, RoundedCornerShape(18.dp)),
        color = SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.15f))
                        .border(1.dp, accentColor.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Slider Media
            ConfigSliderRow(
                label = mediaLabel,
                percent = setting.mediaPercent,
                accentColor = accentColor,
                onValueChange = { onSettingPreview(setting.copy(mediaPercent = it)) },
                onValueChangeFinished = onSettingCommit
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Slider Saluran Lain
            ConfigSliderRow(
                label = otherLabel,
                percent = setting.otherPercent,
                accentColor = accentColor,
                onValueChange = { onSettingPreview(setting.copy(otherPercent = it)) },
                onValueChangeFinished = onSettingCommit
            )
        }
    }
}

@Composable
private fun ConfigSliderRow(
    label: String,
    percent: Int,
    accentColor: Color,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }
        Slider(
            value = percent.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..100f,
            steps = 19, // Selang 5% setiap step
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color(0xFF1E293B)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
