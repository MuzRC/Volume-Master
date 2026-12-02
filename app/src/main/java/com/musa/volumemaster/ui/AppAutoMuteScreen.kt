package com.musa.volumemaster.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musa.volumemaster.automute.AppAutoMuteConfig
import com.musa.volumemaster.automute.InstalledAppInfo
import com.musa.volumemaster.data.PermissionHelper
import com.musa.volumemaster.ui.theme.AmberGlow
import com.musa.volumemaster.ui.theme.BorderDark
import com.musa.volumemaster.ui.theme.EmeraldGlow
import com.musa.volumemaster.ui.theme.NeonCyan
import com.musa.volumemaster.ui.theme.RoseGlow
import com.musa.volumemaster.ui.theme.SurfaceCard
import com.musa.volumemaster.ui.theme.SurfaceVariantDark
import com.musa.volumemaster.ui.theme.TextMuted
import com.musa.volumemaster.ui.theme.TextPrimary
import com.musa.volumemaster.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun AppAutoMuteScreen(
    config: AppAutoMuteConfig,
    isAccessibilitySettingEnabled: Boolean,
    isAccessibilityServiceConnected: Boolean,
    isKeepAliveRunning: Boolean,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    searchQuery: String,
    showSystemApps: Boolean,
    onEnsureAppsLoaded: () -> Unit,
    onRefreshApps: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleForegroundKeepAlive: (Boolean) -> Unit,
    onPreviewExitPercent: (Int) -> Unit,
    onCommitExitPercent: () -> Unit,
    onToggleAppPackage: (String) -> Unit,
    onClearSelection: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowSystemApps: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        onEnsureAppsLoaded()
    }

    val filteredApps = remember(installedApps, searchQuery, showSystemApps, config.selectedPackages) {
        val query = searchQuery.trim().lowercase()
        installedApps
            .filter { app ->
                val isSelected = app.packageName in config.selectedPackages
                val matchesType = showSystemApps || !app.isSystemApp || isSelected
                val matchesQuery = query.isEmpty() ||
                    app.appName.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query)
                matchesType && matchesQuery
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in config.selectedPackages }
                    .thenBy { it.appName.lowercase() }
            )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto Senyap App",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Senyapkan Media bila buka app terpilih & pulih bila keluar",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = onRefreshApps,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderDark, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Muat Semula Senarai App",
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Banner Status Sebenar Servis Kebolehcapaian
        item {
            AccessibilityStatusCard(
                isSettingEnabled = isAccessibilitySettingEnabled,
                isServiceConnected = isAccessibilityServiceConnected,
                onOpenAccessibility = { PermissionHelper.openAccessibilitySettings(context) },
                onOpenAppInfo = { PermissionHelper.openAppDetailsSettings(context) }
            )
        }

        // 3. Kad Kawalan Utama + Suis Foreground Ringan + Slider Paras Media Keluar (0% - 100%)
        item {
            val isFullyActive = config.enabled && isAccessibilityServiceConnected
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        1.dp,
                        if (isFullyActive) NeonCyan.copy(alpha = 0.45f) else BorderDark,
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
                    // Suis Utama Auto Senyap Media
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
                                    .background(NeonCyan.copy(alpha = 0.15f))
                                    .border(1.dp, NeonCyan.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeOff,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Auto Senyap Media",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${config.selectedPackages.size} aplikasi dipilih • Saluran Media sahaja",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (config.enabled) NeonCyan else TextSecondary,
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
                                checkedTrackColor = NeonCyan,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = SurfaceVariantDark,
                                uncheckedBorderColor = BorderDark
                            )
                        )
                    }

                    HorizontalDivider(color = BorderDark.copy(alpha = 0.7f))

                    // Suis Mod Kekal Aktif (Foreground Jimat Bateri)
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
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldGlow.copy(alpha = 0.14f))
                                    .border(1.dp, EmeraldGlow.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = EmeraldGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Mod Kekal Aktif (Foreground)",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary
                                    )
                                }
                                Text(
                                    text = when {
                                        isKeepAliveRunning ->
                                            "Aktif di bar notifikasi • Tanpa WakeLock & tanpa imbasan berulang."
                                        config.foregroundKeepAlive && !config.enabled ->
                                            "Menunggu suis Auto Senyap Media dihidupkan."
                                        else ->
                                            "Elak sistem telefon bekukan servis. Ringan bateri (tiada WakeLock/polling)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isKeepAliveRunning) EmeraldGlow else TextSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Switch(
                            checked = config.foregroundKeepAlive,
                            onCheckedChange = onToggleForegroundKeepAlive,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF022014),
                                checkedTrackColor = EmeraldGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = SurfaceVariantDark,
                                uncheckedBorderColor = BorderDark
                            )
                        )
                    }

                    HorizontalDivider(color = BorderDark.copy(alpha = 0.7f))

                    // Slider Paras Media Selepas Keluar (0% - 100%, lalai 80%)
                    val exitPercent = config.safeExitMediaPercent
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Paras Media Selepas Keluar",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = "$exitPercent%",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = NeonCyan
                            )
                        }

                        Slider(
                            value = exitPercent.toFloat(),
                            onValueChange = { onPreviewExitPercent(it.roundToInt()) },
                            onValueChangeFinished = onCommitExitPercent,
                            valueRange = AppAutoMuteConfig.MIN_EXIT_MEDIA_PERCENT.toFloat()..
                                AppAutoMuteConfig.MAX_EXIT_MEDIA_PERCENT.toFloat(),
                            steps = 19, // Selang 5% (0% hingga 100%)
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan,
                                inactiveTrackColor = Color(0xFF1E293B)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        val exitDescription = when (exitPercent) {
                            0 -> "Bila buka app bertanda, bunyi Media dikunci pada 0%. Bila keluar, paras Media tidak dinaikkan secara automatik."
                            100 -> "Bila buka app bertanda, bunyi Media dikunci pada 0%. Bila keluar, Media terus dinaikkan ke paras penuh 100%."
                            else -> "Bila buka app bertanda, bunyi Media dikunci pada 0%. Bila keluar, Media dipulihkan ke sekurang-kurangnya $exitPercent%."
                        }
                        Text(
                            text = exitDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        // 4. Bar Carian & Tapis App Sistem
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text("Cari nama aplikasi...", color = TextMuted, fontSize = 13.sp)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Padam Carian",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = BorderDark,
                        focusedContainerColor = SurfaceCard,
                        unfocusedContainerColor = SurfaceCard,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = NeonCyan
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (showSystemApps) NeonCyan.copy(alpha = 0.16f) else SurfaceCard)
                            .border(
                                1.dp,
                                if (showSystemApps) NeonCyan else BorderDark,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onToggleShowSystemApps(!showSystemApps) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showSystemApps) "App Sistem: Dipaparkan" else "Tunjuk App Sistem",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (showSystemApps) NeonCyan else TextSecondary
                        )
                    }

                    if (config.selectedPackages.isNotEmpty()) {
                        Text(
                            text = "Kosongkan (${config.selectedPackages.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = RoseGlow,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearSelection)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 5. Senarai Aplikasi
        if (isLoadingApps && installedApps.isEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = NeonCyan
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Memuatkan senarai aplikasi peranti...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }
            }
        } else if (filteredApps.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tiada aplikasi sepadan ditemui.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(
                items = filteredApps,
                key = { it.packageName }
            ) { app ->
                val isSelected = app.packageName in config.selectedPackages
                SelectableAppRow(
                    app = app,
                    isSelected = isSelected,
                    onClick = { onToggleAppPackage(app.packageName) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AccessibilityStatusCard(
    isSettingEnabled: Boolean,
    isServiceConnected: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val isLive = isSettingEnabled && isServiceConnected
    val isSleeping = isSettingEnabled && !isServiceConnected
    val accent = when {
        isLive -> EmeraldGlow
        isSleeping -> RoseGlow
        else -> AmberGlow
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
        color = if (isLive) EmeraldGlow.copy(alpha = 0.1f) else SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        isLive -> Icons.Default.CheckCircle
                        isSleeping -> Icons.Default.Warning
                        else -> Icons.Default.AccessibilityNew
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isLive -> "Servis Kebolehcapaian Aktif & Bersambung"
                            isSleeping -> "Servis Kebolehcapaian Terhenti / Tidur"
                            else -> "Servis Kebolehcapaian Belum Aktif"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = when {
                            isLive ->
                                "Pengesanan buka/keluar aplikasi sedang bersambung secara masa nyata."
                            isSleeping ->
                                "Suis di tetapan masih ON tetapi sistem menghentikan servis. Matikan dan hidupkan semula suis Kebolehcapaian, serta aktifkan Mod Kekal Aktif."
                            else ->
                                "Diperlukan untuk mengesan aplikasi dibuka. Bagi Android 13+, buka Info App > menu 3 titik > 'Benarkan tetapan terhad' jika suis disekat."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            if (!isLive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenAccessibility,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = Color(0xFF03141F)
                        )
                    ) {
                        Text(
                            text = if (isSleeping) "Sambung Semula" else "Aktifkan Servis",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenAppInfo,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Info App (Terhad)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AmberGlow,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableAppRow(
    app: InstalledAppInfo,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(
                1.dp,
                if (isSelected) NeonCyan.copy(alpha = 0.55f) else BorderDark,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick),
        color = if (isSelected) NeonCyan.copy(alpha = 0.1f) else SurfaceCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.appName,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceVariantDark),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Android,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Checkbox(
                checked = isSelected,
                onCheckedChange = { onClick() },
                colors = CheckboxDefaults.colors(
                    checkedColor = NeonCyan,
                    uncheckedColor = TextMuted,
                    checkmarkColor = Color(0xFF03141F)
                )
            )
        }
    }
}
