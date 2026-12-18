package com.musa.volumemaster.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musa.volumemaster.BuildConfig
import com.musa.volumemaster.data.AppLanguage
import com.musa.volumemaster.data.LocalizedStrings
import com.musa.volumemaster.data.PermissionHelper
import com.musa.volumemaster.scheduler.AlarmScheduleConfig
import com.musa.volumemaster.ui.theme.AmberGlow
import com.musa.volumemaster.ui.theme.BorderDark
import com.musa.volumemaster.ui.theme.EmeraldGlow
import com.musa.volumemaster.ui.theme.IndigoGlow
import com.musa.volumemaster.ui.theme.NeonCyan
import com.musa.volumemaster.ui.theme.RoseGlow
import com.musa.volumemaster.ui.theme.SurfaceCard
import com.musa.volumemaster.ui.theme.SurfaceDark
import com.musa.volumemaster.ui.theme.SurfaceVariantDark
import com.musa.volumemaster.ui.theme.TextMuted
import com.musa.volumemaster.ui.theme.TextPrimary
import com.musa.volumemaster.ui.theme.TextSecondary
import com.musa.volumemaster.updater.AppPermissionStatus
import com.musa.volumemaster.updater.UpdateReleaseInfo
import com.musa.volumemaster.updater.UpdateState
import java.util.Locale

private enum class TimePickerTarget {
    START,
    END
}

@Composable
fun AppSettingsScreen(
    appLanguage: AppLanguage,
    strings: LocalizedStrings,
    permissionStatus: AppPermissionStatus,
    updateState: UpdateState,
    alarmScheduleConfig: AlarmScheduleConfig,
    isAlarmBoostActive: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleAlarmSchedule: (Boolean) -> Unit,
    onUpdateAlarmStartTime: (Int, Int) -> Unit,
    onUpdateAlarmEndTime: (Int, Int) -> Unit,
    onToggleAlarmDay: (Int) -> Unit,
    onRefreshPermissions: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (UpdateReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReadyApk: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTimePicker by remember { mutableStateOf<TimePickerTarget?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (!granted) {
            PermissionHelper.openNotificationSettings(context)
        }
    }

    activeTimePicker?.let { target ->
        val initHour = if (target == TimePickerTarget.START) {
            alarmScheduleConfig.startHour
        } else {
            alarmScheduleConfig.endHour
        }
        val initMinute = if (target == TimePickerTarget.START) {
            alarmScheduleConfig.startMinute
        } else {
            alarmScheduleConfig.endMinute
        }

        ScheduleTimePickerDialog(
            title = if (target == TimePickerTarget.START) {
                strings.alarmPickStartTitle
            } else {
                strings.alarmPickEndTitle
            },
            saveLabel = strings.btnSave,
            cancelLabel = strings.btnCancel,
            initialHour = initHour,
            initialMinute = initMinute,
            onDismiss = { activeTimePicker = null },
            onConfirm = { hour, minute ->
                activeTimePicker = null
                if (target == TimePickerTarget.START) {
                    onUpdateAlarmStartTime(hour, minute)
                } else {
                    onUpdateAlarmEndTime(hour, minute)
                }
            }
        )
    }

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
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = strings.settingsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = onRefreshPermissions,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderDark, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = strings.refreshStatusDesc,
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }

        // BAHAGIAN 1: PILIHAN BAHASA (DWIBAHASA BM / EN)
        item {
            LanguageCard(
                currentLanguage = appLanguage,
                strings = strings,
                onSelectLanguage = onSelectLanguage
            )
        }

        // BAHAGIAN 2: JADUAL PENGGERA AUTO PENUH (100%)
        item {
            AlarmAutoFullCard(
                config = alarmScheduleConfig,
                strings = strings,
                isBoostActive = isAlarmBoostActive,
                onToggleEnabled = onToggleAlarmSchedule,
                onPickStartTime = { activeTimePicker = TimePickerTarget.START },
                onPickEndTime = { activeTimePicker = TimePickerTarget.END },
                onToggleDay = onToggleAlarmDay
            )
        }

        // BAHAGIAN 3: KEMASKINI APLIKASI
        item {
            AppUpdateCard(
                updateState = updateState,
                strings = strings,
                onCheckUpdates = onCheckUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onCancelDownload = onCancelDownload,
                onInstallReadyApk = onInstallReadyApk
            )
        }

        // BAHAGIAN 4: SEMAKAN KEBENARAN (4 ITEM)
        item {
            PermissionsCard(
                status = permissionStatus,
                strings = strings,
                onRequestDnd = { PermissionHelper.openDndSettings(context) },
                onRequestNotification = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionStatus.isNotificationGranted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionHelper.openNotificationSettings(context)
                    }
                },
                onRequestInstall = { PermissionHelper.openInstallUnknownAppsSettings(context) },
                onRequestBattery = {
                    PermissionHelper.openBatteryOptimizationSettings(
                        context = context,
                        currentlyIgnored = permissionStatus.isBatteryOptimizationIgnored
                    )
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun LanguageCard(
    currentLanguage: AppLanguage,
    strings: LocalizedStrings,
    onSelectLanguage: (AppLanguage) -> Unit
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.15f))
                        .border(1.dp, NeonCyan.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = strings.languageCardTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = strings.languageCardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    val isSelected = lang == currentLanguage
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) NeonCyan.copy(alpha = 0.2f) else SurfaceVariantDark
                            )
                            .border(
                                1.dp,
                                if (isSelected) NeonCyan else BorderDark,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectLanguage(lang) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lang.nativeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) TextPrimary else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmAutoFullCard(
    config: AlarmScheduleConfig,
    strings: LocalizedStrings,
    isBoostActive: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onPickStartTime: () -> Unit,
    onPickEndTime: () -> Unit,
    onToggleDay: (Int) -> Unit
) {
    val statusText = when {
        !config.enabled -> strings.alarmStatusDisabled
        isBoostActive -> strings.alarmStatusActive(config.endTimeFormatted)
        else -> strings.alarmStatusScheduled(
            startTime = config.startTimeFormatted,
            endTime = config.endTimeFormatted,
            daysSummary = config.localizedDaysSummary(strings)
        )
    }
    val statusColor = when {
        !config.enabled -> TextSecondary
        isBoostActive -> EmeraldGlow
        else -> AmberGlow
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(
                1.dp,
                if (isBoostActive) EmeraldGlow.copy(alpha = 0.5f) else BorderDark,
                RoundedCornerShape(18.dp)
            ),
        color = SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(AmberGlow.copy(alpha = 0.15f))
                            .border(1.dp, AmberGlow.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Alarm,
                            contentDescription = null,
                            tint = AmberGlow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = strings.alarmCardTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF03141F),
                        checkedTrackColor = AmberGlow,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceVariantDark,
                        uncheckedBorderColor = BorderDark
                    )
                )
            }

            // Pemilih Masa Mula & Masa Tamat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TimeSlotButton(
                    label = strings.alarmStartTimeLabel,
                    timeText = config.startTimeFormatted,
                    accentColor = AmberGlow,
                    modifier = Modifier.weight(1f),
                    onClick = onPickStartTime
                )
                TimeSlotButton(
                    label = strings.alarmEndTimeLabel,
                    timeText = config.endTimeFormatted,
                    accentColor = NeonCyan,
                    modifier = Modifier.weight(1f),
                    onClick = onPickEndTime
                )
            }

            // Pilihan Hari (Isn - Aha / Mon - Sun)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.alarmActiveDaysLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AlarmScheduleConfig.ORDERED_DAYS.forEach { dayOption ->
                        val isSelected = dayOption.dayOfWeek in config.selectedDays
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (isSelected) AmberGlow.copy(alpha = 0.2f) else SurfaceVariantDark
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) AmberGlow else BorderDark,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { onToggleDay(dayOption.dayOfWeek) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayOption.localizedShortLabel(strings),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) TextPrimary else TextMuted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Text(
                text = strings.alarmCardFooter,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun TimeSlotButton(
    label: String,
    timeText: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceVariantDark)
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.AccessTime,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Text(
            text = timeText,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTimePickerDialog(
    title: String,
    saveLabel: String,
    cancelLabel: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        titleContentColor = TextPrimary,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = SurfaceDark,
                        selectorColor = AmberGlow,
                        containerColor = SurfaceCard,
                        periodSelectorBorderColor = BorderDark,
                        clockDialSelectedContentColor = Color(0xFF03141F),
                        clockDialUnselectedContentColor = TextPrimary,
                        timeSelectorSelectedContainerColor = AmberGlow.copy(alpha = 0.25f),
                        timeSelectorUnselectedContainerColor = SurfaceVariantDark,
                        timeSelectorSelectedContentColor = AmberGlow,
                        timeSelectorUnselectedContentColor = TextPrimary
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(timePickerState.hour, timePickerState.minute) }
            ) {
                Text(saveLabel, color = NeonCyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel, color = TextSecondary)
            }
        }
    )
}

@Composable
private fun AppUpdateCard(
    updateState: UpdateState,
    strings: LocalizedStrings,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (UpdateReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReadyApk: () -> Unit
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(NeonCyan.copy(alpha = 0.15f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = strings.updateCardTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = strings.currentVersionLine(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            when (updateState) {
                is UpdateState.Idle -> {
                    Text(
                        text = strings.updateIdleDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onCheckUpdates,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = Color(0xFF03141F)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.updateBtnCheck, fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateState.Checking -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceVariantDark)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = NeonCyan
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = strings.updateCheckingDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }

                is UpdateState.UpToDate -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(EmeraldGlow.copy(alpha = 0.12f))
                            .border(1.dp, EmeraldGlow.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldGlow,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.updateUpToDateBanner(updateState.currentVersion),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckUpdates,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.btnCheckAgain, color = NeonCyan, fontWeight = FontWeight.SemiBold)
                    }
                }

                is UpdateState.UpdateAvailable -> {
                    val release = updateState.release
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceVariantDark)
                            .border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.updateNewVersionHeader(release.versionName),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = NeonCyan
                            )
                            val metaParts = buildList {
                                if (release.sizeBytes > 0L) add(formatMb(release.sizeBytes))
                                if (release.updatedAt.isNotBlank()) add(release.updatedAt)
                            }.joinToString(" • ")
                            if (metaParts.isNotBlank()) {
                                Text(
                                    text = metaParts,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (release.releaseNotes.isNotBlank()) {
                            Text(
                                text = release.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }

                    Button(
                        onClick = { onDownloadUpdate(release) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = Color(0xFF03141F)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.updateBtnDownloadInstall, fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateState.Downloading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceVariantDark)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.updateDownloadingTitle(updateState.release.versionName),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = "${updateState.progressPercent}%",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = NeonCyan
                            )
                        }

                        if (updateState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { (updateState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = NeonCyan,
                                trackColor = BackgroundTrackColor,
                                strokeCap = StrokeCap.Round
                            )
                            Text(
                                text = strings.updateDownloadingTotalLine(
                                    formatMb(updateState.downloadedBytes),
                                    formatMb(updateState.totalBytes)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = NeonCyan,
                                trackColor = BackgroundTrackColor
                            )
                            Text(
                                text = strings.updateDownloadingUnknownLine(
                                    formatMb(updateState.downloadedBytes)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = RoseGlow,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.updateBtnCancelDownload, color = RoseGlow, fontWeight = FontWeight.SemiBold)
                    }
                }

                is UpdateState.Verifying -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceVariantDark)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = EmeraldGlow
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = strings.updateVerifyingDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }

                is UpdateState.ReadyToInstall -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(EmeraldGlow.copy(alpha = 0.14f))
                            .border(1.dp, EmeraldGlow.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.updateReadyBanner(updateState.release.versionName),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }

                    Button(
                        onClick = onInstallReadyApk,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGlow,
                            contentColor = Color(0xFF022014)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.updateBtnInstallNow, fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RoseGlow.copy(alpha = 0.12f))
                            .border(1.dp, RoseGlow.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = RoseGlow,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val failedRelease = updateState.release
                        if (failedRelease != null) {
                            Button(
                                onClick = { onDownloadUpdate(failedRelease) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonCyan,
                                    contentColor = Color(0xFF03141F)
                                )
                            ) {
                                Text(strings.btnRetryDownload, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(strings.btnCheckAgain, color = NeonCyan, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsCard(
    status: AppPermissionStatus,
    strings: LocalizedStrings,
    onRequestDnd: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestInstall: () -> Unit,
    onRequestBattery: () -> Unit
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(IndigoGlow.copy(alpha = 0.15f))
                            .border(1.dp, IndigoGlow.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = IndigoGlow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = strings.permCardTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = strings.permRequiredCounter(status.requiredGrantedCount, status.requiredTotalCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.allRequiredGranted) EmeraldGlow else AmberGlow,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = BorderDark)

            PermissionCheckRow(
                icon = Icons.Default.DoNotDisturbOn,
                title = strings.permDndTitle,
                description = strings.permDndDesc,
                isGranted = status.isDndGranted,
                isOptional = false,
                strings = strings,
                onActionClick = onRequestDnd
            )

            HorizontalDivider(color = BorderDark.copy(alpha = 0.6f))

            PermissionCheckRow(
                icon = Icons.Default.Notifications,
                title = strings.permNotifTitle,
                description = if (status.requiresNotificationPermission) {
                    strings.permNotifDescRequired
                } else {
                    strings.permNotifDescDefault
                },
                isGranted = status.isNotificationGranted,
                isOptional = false,
                strings = strings,
                onActionClick = onRequestNotification
            )

            HorizontalDivider(color = BorderDark.copy(alpha = 0.6f))

            PermissionCheckRow(
                icon = Icons.Default.InstallMobile,
                title = strings.permInstallTitle,
                description = strings.permInstallDesc,
                isGranted = status.isInstallPermissionGranted,
                isOptional = false,
                strings = strings,
                onActionClick = onRequestInstall
            )

            HorizontalDivider(color = BorderDark.copy(alpha = 0.6f))

            PermissionCheckRow(
                icon = Icons.Default.BatteryChargingFull,
                title = strings.permBatteryTitle,
                description = strings.permBatteryDesc,
                isGranted = status.isBatteryOptimizationIgnored,
                isOptional = true,
                strings = strings,
                onActionClick = onRequestBattery
            )
        }
    }
}

@Composable
private fun PermissionCheckRow(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    isOptional: Boolean,
    strings: LocalizedStrings,
    onActionClick: () -> Unit
) {
    val statusColor = when {
        isGranted -> EmeraldGlow
        isOptional -> AmberGlow
        else -> RoseGlow
    }
    val statusLabel = when {
        isGranted -> strings.permStatusGranted
        isOptional -> strings.permStatusOptional
        else -> strings.permStatusRequired
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(statusColor.copy(alpha = 0.14f))
                .border(1.dp, statusColor.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = statusColor
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        OutlinedButton(
            onClick = onActionClick,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (isGranted) strings.btnCheck else strings.btnEnable,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isGranted) TextSecondary else NeonCyan
            )
        }
    }
}

private val BackgroundTrackColor = Color(0xFF0F172A)

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
