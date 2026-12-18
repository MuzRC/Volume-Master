package com.musa.volumemaster.data

import android.media.AudioManager
import androidx.compose.ui.graphics.Color
import com.musa.volumemaster.ui.theme.StreamAlarmColor
import com.musa.volumemaster.ui.theme.StreamCallColor
import com.musa.volumemaster.ui.theme.StreamMediaColor
import com.musa.volumemaster.ui.theme.StreamNotificationColor
import com.musa.volumemaster.ui.theme.StreamRingColor
import kotlin.math.roundToInt

// 5 Kategori Saluran Utama Sistem
enum class StreamCategory(
    val streamType: Int,
    val title: String,
    val accentColor: Color
) {
    MEDIA(
        streamType = AudioManager.STREAM_MUSIC,
        title = "Media",
        accentColor = StreamMediaColor
    ),
    RING(
        streamType = AudioManager.STREAM_RING,
        title = "Dering",
        accentColor = StreamRingColor
    ),
    NOTIFICATION(
        streamType = AudioManager.STREAM_NOTIFICATION,
        title = "Notifikasi",
        accentColor = StreamNotificationColor
    ),
    ALARM(
        streamType = AudioManager.STREAM_ALARM,
        title = "Penggera",
        accentColor = StreamAlarmColor
    ),
    CALL(
        streamType = AudioManager.STREAM_VOICE_CALL,
        title = "Panggilan",
        accentColor = StreamCallColor
    );

    fun localizedTitle(strings: LocalizedStrings): String = when (this) {
        MEDIA -> strings.streamMedia
        RING -> strings.streamRing
        NOTIFICATION -> strings.streamNotification
        ALARM -> strings.streamAlarm
        CALL -> strings.streamCall
    }
}

// State Paras Volume Semasa untuk Setiap Saluran
data class StreamVolumeState(
    val category: StreamCategory,
    val currentVolume: Int,
    val minVolume: Int,
    val maxVolume: Int,
    val isMuted: Boolean = false
) {
    val progress: Float
        get() = if (maxVolume > minVolume) {
            ((currentVolume - minVolume).toFloat() / (maxVolume - minVolume).toFloat()).coerceIn(0f, 1f)
        } else 0f

    val percentage: Int
        get() = (progress * 100f).roundToInt()

    // Saluran dengan minVolume > 0 (cth. Panggilan) tidak dianggap bisu sekadar berada pada paras minimum
    val isEffectivelyMuted: Boolean
        get() = isMuted || (minVolume == 0 && currentVolume <= 0)
}

// 3 Mod Deringan Asas Sistem Telefon
enum class RingerModeType(val modeValue: Int, val label: String) {
    NORMAL(AudioManager.RINGER_MODE_NORMAL, "Normal"),
    VIBRATE(AudioManager.RINGER_MODE_VIBRATE, "Getar"),
    SILENT(AudioManager.RINGER_MODE_SILENT, "Senyap");

    fun localizedLabel(strings: LocalizedStrings): String = when (this) {
        NORMAL -> strings.ringerNormal
        VIBRATE -> strings.ringerVibrate
        SILENT -> strings.ringerSilent
    }
}

// 3 Jenis Preset 1-Tap
enum class PresetType(val label: String) {
    SILENT("Senyap"),
    MEDIUM("Sederhana"),
    LOUD("Nyaring");

    fun localizedLabel(strings: LocalizedStrings): String = when (this) {
        SILENT -> strings.presetSilent
        MEDIUM -> strings.presetMedium
        LOUD -> strings.presetLoud
    }
}

// Konfigurasi Peratusan Setiap Preset (Nilai default yang boleh diubah di tetapan)
data class PresetSetting(
    val mediaPercent: Int,
    val otherPercent: Int
)

data class PresetConfig(
    val silent: PresetSetting = PresetSetting(mediaPercent = 0, otherPercent = 50),
    val medium: PresetSetting = PresetSetting(mediaPercent = 50, otherPercent = 70),
    val loud: PresetSetting = PresetSetting(mediaPercent = 100, otherPercent = 100)
)
