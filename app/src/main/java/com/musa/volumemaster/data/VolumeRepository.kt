package com.musa.volumemaster.data

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlin.math.roundToInt

class VolumeRepository(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val prefs = context.getSharedPreferences("volume_master_prefs", Context.MODE_PRIVATE)
    private val lastNonZeroVolumes = mutableMapOf<StreamCategory, Int>()

    private fun getMinVolume(streamType: Int): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                audioManager.getStreamMinVolume(streamType)
            } catch (_: Exception) {
                0
            }
        } else {
            0
        }
    }

    // Baca aras semasa bagi setiap saluran
    fun getStreamVolumeState(category: StreamCategory): StreamVolumeState {
        val max = audioManager.getStreamMaxVolume(category.streamType).coerceAtLeast(1)
        val min = getMinVolume(category.streamType).coerceAtMost(max)
        val current = audioManager.getStreamVolume(category.streamType).coerceIn(min, max)
        val isMuted = try {
            audioManager.isStreamMute(category.streamType)
        } catch (_: Exception) {
            min == 0 && current <= 0
        }

        if (current > min && !isMuted) {
            lastNonZeroVolumes[category] = current
        }

        return StreamVolumeState(
            category = category,
            currentVolume = current,
            minVolume = min,
            maxVolume = max,
            isMuted = isMuted
        )
    }

    fun getAllStreamStates(): List<StreamVolumeState> {
        return StreamCategory.entries.map { getStreamVolumeState(it) }
    }

    fun getCurrentRingerMode(): RingerModeType {
        return when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerModeType.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerModeType.VIBRATE
            else -> RingerModeType.NORMAL
        }
    }

    fun isDndAccessGranted(): Boolean {
        return notificationManager?.isNotificationPolicyAccessGranted ?: false
    }

    fun setStreamVolume(streamType: Int, volume: Int): Boolean {
        return try {
            val max = audioManager.getStreamMaxVolume(streamType).coerceAtLeast(1)
            val min = getMinVolume(streamType).coerceAtMost(max)
            val target = volume.coerceIn(min, max)
            audioManager.setStreamVolume(streamType, target, 0)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal ubah volume untuk stream $streamType", e)
            false
        }
    }

    fun setStreamPercentage(category: StreamCategory, percent: Int): Boolean {
        val max = audioManager.getStreamMaxVolume(category.streamType).coerceAtLeast(1)
        val min = getMinVolume(category.streamType).coerceAtMost(max)
        val clampedPercent = percent.coerceIn(0, 100)
        val targetVolume = min + ((clampedPercent / 100f) * (max - min)).roundToInt()
        return setStreamVolume(category.streamType, targetVolume)
    }

    fun toggleStreamMute(category: StreamCategory, isCurrentlyMuted: Boolean): Boolean {
        val max = audioManager.getStreamMaxVolume(category.streamType).coerceAtLeast(1)
        val min = getMinVolume(category.streamType).coerceAtMost(max)
        val current = audioManager.getStreamVolume(category.streamType)

        if (!isCurrentlyMuted && current > min) {
            lastNonZeroVolumes[category] = current
        }

        return try {
            val direction = if (isCurrentlyMuted) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE
            audioManager.adjustStreamVolume(category.streamType, direction, 0)

            // Jika unmute tetapi volume masih pada paras 0 (cth. diseret manual ke 0), pulihkan aras sebelumnya
            if (isCurrentlyMuted) {
                val afterUnmute = audioManager.getStreamVolume(category.streamType)
                if (afterUnmute <= min && min == 0) {
                    val restoreVol = (lastNonZeroVolumes[category] ?: (max / 2)).coerceIn(1, max)
                    audioManager.setStreamVolume(category.streamType, restoreVol, 0)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal tukar status bisu untuk ${category.name}", e)
            false
        }
    }

    fun setRingerMode(mode: RingerModeType): Boolean {
        return try {
            audioManager.ringerMode = mode.modeValue
            true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal ubah ringer mode ke ${mode.name}", e)
            false
        }
    }

    // --- PENGURUSAN TETAPAN PRESET ---

    fun loadPresetConfig(): PresetConfig {
        return PresetConfig(
            silent = PresetSetting(
                mediaPercent = prefs.getInt("silent_media", 0).coerceIn(0, 100),
                otherPercent = prefs.getInt("silent_other", 50).coerceIn(0, 100)
            ),
            medium = PresetSetting(
                mediaPercent = prefs.getInt("medium_media", 50).coerceIn(0, 100),
                otherPercent = prefs.getInt("medium_other", 70).coerceIn(0, 100)
            ),
            loud = PresetSetting(
                mediaPercent = prefs.getInt("loud_media", 100).coerceIn(0, 100),
                otherPercent = prefs.getInt("loud_other", 100).coerceIn(0, 100)
            )
        )
    }

    fun savePresetConfig(config: PresetConfig) {
        prefs.edit().apply {
            putInt("silent_media", config.silent.mediaPercent.coerceIn(0, 100))
            putInt("silent_other", config.silent.otherPercent.coerceIn(0, 100))
            putInt("medium_media", config.medium.mediaPercent.coerceIn(0, 100))
            putInt("medium_other", config.medium.otherPercent.coerceIn(0, 100))
            putInt("loud_media", config.loud.mediaPercent.coerceIn(0, 100))
            putInt("loud_other", config.loud.otherPercent.coerceIn(0, 100))
            apply()
        }
    }

    fun resetPresetConfig(): PresetConfig {
        val defaultConfig = PresetConfig()
        savePresetConfig(defaultConfig)
        return defaultConfig
    }

    companion object {
        private const val TAG = "VolumeRepository"
    }
}
