package com.musa.volumemaster.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import com.musa.volumemaster.data.PresetConfig
import com.musa.volumemaster.data.PresetType
import com.musa.volumemaster.data.RingerModeType
import com.musa.volumemaster.data.StreamCategory
import com.musa.volumemaster.data.StreamVolumeState
import com.musa.volumemaster.data.VolumeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VolumeUiState(
    val streamStates: List<StreamVolumeState> = emptyList(),
    val currentRingerMode: RingerModeType = RingerModeType.NORMAL,
    val isDndGranted: Boolean = true,
    val presetConfig: PresetConfig = PresetConfig(),
    val activePresetType: PresetType? = null,
    val userMessage: String? = null,
    val activeTab: Int = 0 // 0: Saluran Audio, 1: Profil Bunyi
)

class VolumeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = VolumeRepository(application.applicationContext)
    private val _uiState = MutableStateFlow(VolumeUiState())
    val uiState: StateFlow<VolumeUiState> = _uiState.asStateFlow()

    private var lastPresetAppliedAtMs: Long = 0L

    init {
        loadInitialData()
    }

    fun loadInitialData() {
        val streams = repository.getAllStreamStates()
        val ringer = repository.getCurrentRingerMode()
        val isDnd = repository.isDndAccessGranted()
        val config = repository.loadPresetConfig()

        _uiState.update {
            it.copy(
                streamStates = streams,
                currentRingerMode = ringer,
                isDndGranted = isDnd,
                presetConfig = config
            )
        }
    }

    fun onSystemVolumeChanged() {
        val streams = repository.getAllStreamStates()
        val ringer = repository.getCurrentRingerMode()
        val isDnd = repository.isDndAccessGranted()
        val elapsedSincePreset = SystemClock.elapsedRealtime() - lastPresetAppliedAtMs

        _uiState.update { state ->
            val changed = state.streamStates != streams || state.currentRingerMode != ringer
            val nextPreset = if (changed && elapsedSincePreset > PRESET_BROADCAST_GRACE_MS) {
                null
            } else {
                state.activePresetType
            }

            state.copy(
                streamStates = streams,
                currentRingerMode = ringer,
                isDndGranted = isDnd,
                activePresetType = nextPreset
            )
        }
    }

    fun setStreamVolume(category: StreamCategory, newVolume: Int) {
        val current = _uiState.value.streamStates.find { it.category == category }
        if (current != null && current.currentVolume == newVolume && !current.isMuted) {
            return
        }

        val success = repository.setStreamVolume(category.streamType, newVolume)
        if (success) {
            val updatedStreams = repository.getAllStreamStates()
            val updatedRinger = repository.getCurrentRingerMode()
            _uiState.update { state ->
                state.copy(
                    streamStates = updatedStreams,
                    currentRingerMode = updatedRinger,
                    activePresetType = null
                )
            }
        } else {
            _uiState.update {
                it.copy(userMessage = "Gagal melaras ${category.title}. Semak izin sistem atau Jangan Ganggu.")
            }
        }
    }

    fun toggleStreamMute(category: StreamCategory) {
        val current = _uiState.value.streamStates.find { it.category == category } ?: return
        val currentlyMuted = current.isEffectivelyMuted
        val success = repository.toggleStreamMute(category, currentlyMuted)
        if (success) {
            val updatedStreams = repository.getAllStreamStates()
            val updatedRinger = repository.getCurrentRingerMode()
            _uiState.update { state ->
                state.copy(
                    streamStates = updatedStreams,
                    currentRingerMode = updatedRinger,
                    activePresetType = null
                )
            }
        } else {
            _uiState.update {
                it.copy(userMessage = "Gagal tukar status bisu ${category.title}. Semak izin Jangan Ganggu.")
            }
        }
    }

    fun setRingerMode(mode: RingerModeType) {
        val success = repository.setRingerMode(mode)
        if (success) {
            val updatedStreams = repository.getAllStreamStates()
            val actualMode = repository.getCurrentRingerMode()
            _uiState.update {
                it.copy(
                    streamStates = updatedStreams,
                    currentRingerMode = actualMode,
                    activePresetType = null,
                    userMessage = "Mod deringan ditukar ke ${actualMode.label}"
                )
            }
        } else {
            _uiState.update {
                it.copy(userMessage = "Izin 'Jangan Ganggu' diperlukan untuk tukar ke mod ${mode.label}.")
            }
        }
    }

    // Logik 1-Tap Preset (Senyap, Sederhana, Nyaring)
    fun applyPreset(presetType: PresetType) {
        val config = _uiState.value.presetConfig
        val setting = when (presetType) {
            PresetType.SILENT -> config.silent
            PresetType.MEDIUM -> config.medium
            PresetType.LOUD -> config.loud
        }

        lastPresetAppliedAtMs = SystemClock.elapsedRealtime()
        var allSucceeded = true

        // Laraskan mod deringan dahulu sebelum ubah saluran supaya tidak disekat mod Senyap/Getar
        if (presetType == PresetType.SILENT && setting.otherPercent == 0) {
            if (!repository.setRingerMode(RingerModeType.VIBRATE)) {
                allSucceeded = false
            }
            if (!repository.setStreamPercentage(StreamCategory.MEDIA, setting.mediaPercent)) {
                allSucceeded = false
            }
            if (!repository.setStreamPercentage(StreamCategory.ALARM, setting.otherPercent)) {
                allSucceeded = false
            }
            if (!repository.setStreamPercentage(StreamCategory.CALL, setting.otherPercent)) {
                allSucceeded = false
            }
        } else {
            if (repository.getCurrentRingerMode() != RingerModeType.NORMAL) {
                if (!repository.setRingerMode(RingerModeType.NORMAL)) {
                    allSucceeded = false
                }
            }
            if (!repository.setStreamPercentage(StreamCategory.MEDIA, setting.mediaPercent)) {
                allSucceeded = false
            }
            val others = listOf(
                StreamCategory.RING,
                StreamCategory.NOTIFICATION,
                StreamCategory.ALARM,
                StreamCategory.CALL
            )
            others.forEach { cat ->
                if (!repository.setStreamPercentage(cat, setting.otherPercent)) {
                    allSucceeded = false
                }
            }
        }

        val updatedStreams = repository.getAllStreamStates()
        val currentRinger = repository.getCurrentRingerMode()

        _uiState.update {
            it.copy(
                streamStates = updatedStreams,
                currentRingerMode = currentRinger,
                activePresetType = presetType,
                userMessage = if (allSucceeded) {
                    "Mod ${presetType.label} diaktifkan"
                } else {
                    "Mod ${presetType.label} separa aktif. Semak izin 'Jangan Ganggu'."
                }
            )
        }
    }

    // Kemas kini paparan semasa slider diseret tanpa spam tulis storan/snackbar
    fun previewPresetConfig(newConfig: PresetConfig) {
        _uiState.update { it.copy(presetConfig = newConfig) }
    }

    // Simpan ke storan sekali sahaja apabila pengguna selesai melaras slider
    fun commitPresetConfig() {
        repository.savePresetConfig(_uiState.value.presetConfig)
        _uiState.update {
            it.copy(userMessage = "Tetapan profil berjaya disimpan")
        }
    }

    fun resetPresetConfig() {
        val reset = repository.resetPresetConfig()
        _uiState.update {
            it.copy(
                presetConfig = reset,
                userMessage = "Tetapan profil dikembalikan ke asal"
            )
        }
    }

    fun selectTab(tabIndex: Int) {
        _uiState.update { it.copy(activeTab = tabIndex) }
    }

    fun dismissUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    companion object {
        private const val PRESET_BROADCAST_GRACE_MS = 500L
    }
}
