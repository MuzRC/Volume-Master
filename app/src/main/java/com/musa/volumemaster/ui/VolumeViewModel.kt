package com.musa.volumemaster.ui

import android.app.Application
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musa.volumemaster.data.PermissionHelper
import com.musa.volumemaster.data.PresetConfig
import com.musa.volumemaster.data.PresetType
import com.musa.volumemaster.data.RingerModeType
import com.musa.volumemaster.data.StreamCategory
import com.musa.volumemaster.data.StreamVolumeState
import com.musa.volumemaster.data.VolumeRepository
import com.musa.volumemaster.scheduler.AlarmScheduleConfig
import com.musa.volumemaster.scheduler.AlarmScheduleManager
import com.musa.volumemaster.scheduler.AlarmScheduleStore
import com.musa.volumemaster.updater.ApkInstaller
import com.musa.volumemaster.updater.ApkUpdateService
import com.musa.volumemaster.updater.AppPermissionStatus
import com.musa.volumemaster.updater.UpdateChecker
import com.musa.volumemaster.updater.UpdateReleaseInfo
import com.musa.volumemaster.updater.UpdateState
import com.musa.volumemaster.updater.UpdateStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class VolumeUiState(
    val streamStates: List<StreamVolumeState> = emptyList(),
    val currentRingerMode: RingerModeType = RingerModeType.NORMAL,
    val isDndGranted: Boolean = true,
    val permissionStatus: AppPermissionStatus = AppPermissionStatus(),
    val presetConfig: PresetConfig = PresetConfig(),
    val alarmScheduleConfig: AlarmScheduleConfig = AlarmScheduleConfig(),
    val isAlarmBoostActive: Boolean = false,
    val activePresetType: PresetType? = null,
    val userMessage: String? = null,
    val activeTab: Int = 0 // 0: Saluran Audio, 1: Profil Bunyi, 2: Tetapan
)

class VolumeViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = VolumeRepository(appContext)
    private val alarmScheduleStore = AlarmScheduleStore(appContext)
    private val _uiState = MutableStateFlow(VolumeUiState())
    val uiState: StateFlow<VolumeUiState> = _uiState.asStateFlow()

    val updateState: StateFlow<UpdateState> = UpdateStateHolder.state

    private var lastPresetAppliedAtMs: Long = 0L
    private var pendingOpenPermissionFromNotification: Boolean = false

    init {
        loadInitialData()
    }

    fun loadInitialData() {
        val streams = repository.getAllStreamStates()
        val ringer = repository.getCurrentRingerMode()
        val permissions = PermissionHelper.getStatus(appContext)
        val config = repository.loadPresetConfig()
        val alarmConfig = alarmScheduleStore.loadConfig()
        val boostActive = alarmScheduleStore.isBoostActive()

        UpdateStateHolder.restoreReadyStateIfValid(appContext)

        _uiState.update {
            it.copy(
                streamStates = streams,
                currentRingerMode = ringer,
                isDndGranted = permissions.isDndGranted,
                permissionStatus = permissions,
                presetConfig = config,
                alarmScheduleConfig = alarmConfig,
                isAlarmBoostActive = boostActive
            )
        }
    }

    fun refreshPermissionStatus() {
        val permissions = PermissionHelper.getStatus(appContext)
        val boostActive = alarmScheduleStore.isBoostActive()
        _uiState.update {
            it.copy(
                isDndGranted = permissions.isDndGranted,
                permissionStatus = permissions,
                isAlarmBoostActive = boostActive
            )
        }
    }

    fun onSystemVolumeChanged() {
        val streams = repository.getAllStreamStates()
        val ringer = repository.getCurrentRingerMode()
        val isDnd = repository.isDndAccessGranted()
        val boostActive = alarmScheduleStore.isBoostActive()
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
                permissionStatus = state.permissionStatus.copy(isDndGranted = isDnd),
                isAlarmBoostActive = boostActive,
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

    fun previewPresetConfig(newConfig: PresetConfig) {
        _uiState.update { it.copy(presetConfig = newConfig) }
    }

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

    // --- PENGURUSAN JADUAL PENGGERA AUTO PENUH ---

    fun toggleAlarmSchedule(enabled: Boolean) {
        val current = _uiState.value.alarmScheduleConfig
        if (enabled && !current.isValidRange) {
            _uiState.update {
                it.copy(userMessage = "Pastikan masa mula tidak sama dengan masa tamat dan pilih sekurang-kurangnya satu hari.")
            }
            return
        }

        if (enabled) {
            val updated = current.copy(enabled = true)
            AlarmScheduleManager.saveAndReschedule(
                context = appContext,
                config = updated,
                applyImmediatelyIfInsideWindow = true
            )
            val streams = repository.getAllStreamStates()
            val boostActive = alarmScheduleStore.isBoostActive()
            _uiState.update {
                it.copy(
                    streamStates = streams,
                    alarmScheduleConfig = updated,
                    isAlarmBoostActive = boostActive,
                    userMessage = if (boostActive) {
                        "Jadual aktif: penggera dinaikkan ke 100% sehingga ${updated.endTimeFormatted}."
                    } else {
                        "Jadual penggera penuh diaktifkan (${updated.startTimeFormatted} – ${updated.endTimeFormatted})."
                    }
                )
            }
        } else {
            val wasRestored = AlarmScheduleManager.disableAndRestoreIfActive(appContext)
            val updated = current.copy(enabled = false)
            val streams = repository.getAllStreamStates()
            _uiState.update {
                it.copy(
                    streamStates = streams,
                    alarmScheduleConfig = updated,
                    isAlarmBoostActive = false,
                    userMessage = if (wasRestored) {
                        "Jadual dimatikan dan kelantangan penggera dikembalikan."
                    } else {
                        "Jadual penggera auto penuh dimatikan."
                    }
                )
            }
        }
    }

    fun updateAlarmStartTime(hour: Int, minute: Int) {
        val current = _uiState.value.alarmScheduleConfig
        if (hour == current.endHour && minute == current.endMinute) {
            _uiState.update {
                it.copy(userMessage = "Masa mula dan masa tamat tidak boleh sama.")
            }
            return
        }

        val updated = current.copy(startHour = hour, startMinute = minute)
        AlarmScheduleManager.saveAndReschedule(
            context = appContext,
            config = updated,
            applyImmediatelyIfInsideWindow = updated.enabled
        )
        val streams = repository.getAllStreamStates()
        val boostActive = alarmScheduleStore.isBoostActive()
        _uiState.update {
            it.copy(
                streamStates = streams,
                alarmScheduleConfig = updated,
                isAlarmBoostActive = boostActive,
                userMessage = "Masa mula ditetapkan ke ${updated.startTimeFormatted}."
            )
        }
    }

    fun updateAlarmEndTime(hour: Int, minute: Int) {
        val current = _uiState.value.alarmScheduleConfig
        if (hour == current.startHour && minute == current.startMinute) {
            _uiState.update {
                it.copy(userMessage = "Masa tamat dan masa mula tidak boleh sama.")
            }
            return
        }

        val updated = current.copy(endHour = hour, endMinute = minute)
        AlarmScheduleManager.saveAndReschedule(
            context = appContext,
            config = updated,
            applyImmediatelyIfInsideWindow = updated.enabled
        )
        val streams = repository.getAllStreamStates()
        val boostActive = alarmScheduleStore.isBoostActive()
        _uiState.update {
            it.copy(
                streamStates = streams,
                alarmScheduleConfig = updated,
                isAlarmBoostActive = boostActive,
                userMessage = "Masa tamat ditetapkan ke ${updated.endTimeFormatted}."
            )
        }
    }

    fun toggleAlarmScheduleDay(dayOfWeek: Int) {
        val current = _uiState.value.alarmScheduleConfig
        val nextDays = current.selectedDays.toMutableSet()
        if (dayOfWeek in nextDays) {
            if (nextDays.size <= 1) {
                _uiState.update {
                    it.copy(userMessage = "Sekurang-kurangnya satu hari mesti dipilih.")
                }
                return
            }
            nextDays.remove(dayOfWeek)
        } else {
            nextDays.add(dayOfWeek)
        }

        val updated = current.copy(selectedDays = nextDays)
        AlarmScheduleManager.saveAndReschedule(
            context = appContext,
            config = updated,
            applyImmediatelyIfInsideWindow = updated.enabled
        )
        val streams = repository.getAllStreamStates()
        val boostActive = alarmScheduleStore.isBoostActive()
        _uiState.update {
            it.copy(
                streamStates = streams,
                alarmScheduleConfig = updated,
                isAlarmBoostActive = boostActive
            )
        }
    }

    // --- PENGURUSAN KEMASKINI APLIKASI ---

    fun checkForUpdates() {
        val current = updateState.value
        if (current is UpdateState.Checking ||
            current is UpdateState.Downloading ||
            current is UpdateState.Verifying
        ) {
            return
        }

        UpdateStateHolder.setState(UpdateState.Checking)
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = UpdateChecker.checkLatestVersion()) {
                is UpdateChecker.CheckResult.UpdateFound -> {
                    UpdateStateHolder.setState(UpdateState.UpdateAvailable(result.release))
                }
                is UpdateChecker.CheckResult.AlreadyLatest -> {
                    UpdateStateHolder.clearPersistedReady(appContext)
                    UpdateStateHolder.setState(
                        UpdateState.UpToDate(result.currentVersion, result.currentCode)
                    )
                    _uiState.update {
                        it.copy(userMessage = "Volume Master sudah menggunakan versi terkini (v${result.currentVersion}).")
                    }
                }
                is UpdateChecker.CheckResult.Failure -> {
                    UpdateStateHolder.setState(UpdateState.Error(result.message))
                }
            }
        }
    }

    fun startUpdateDownload(release: UpdateReleaseInfo) {
        val current = updateState.value
        if (current is UpdateState.Downloading || current is UpdateState.Verifying) {
            return
        }
        try {
            val intent = ApkUpdateService.createStartIntent(appContext, release)
            ContextCompat.startForegroundService(appContext, intent)
            _uiState.update {
                it.copy(userMessage = "Muat turun latar depan dimulakan. Boleh padam skrin seperti biasa.")
            }
        } catch (e: Exception) {
            UpdateStateHolder.setState(
                UpdateState.Error(
                    "Gagal memulakan servis muat turun: ${e.localizedMessage ?: "ralat sistem"}",
                    release
                )
            )
        }
    }

    fun cancelUpdateDownload() {
        pendingOpenPermissionFromNotification = false
        ApkUpdateService.requestCancel(appContext)
        _uiState.update { it.copy(userMessage = "Muat turun kemaskini dibatalkan.") }
    }

    fun installDownloadedApk() {
        val ready = (updateState.value as? UpdateState.ReadyToInstall)
            ?: UpdateStateHolder.restoreReadyStateIfValid(appContext)
            ?: return

        val apkFile = File(ready.apkFilePath)
        if (!ApkInstaller.isValidApkForApp(appContext, apkFile)) {
            UpdateStateHolder.clearPersistedReady(appContext)
            UpdateStateHolder.setState(
                UpdateState.Error("Fail APK tidak lagi ditemui atau tidak sah. Sila muat turun semula.", ready.release)
            )
            return
        }

        if (!ApkInstaller.canRequestPackageInstalls(appContext)) {
            UpdateStateHolder.updatePersistedPendingAutoInstall(appContext, true)
            _uiState.update {
                it.copy(userMessage = "Benarkan 'Pasang Aplikasi' dahulu. Pemasangan akan dibuka automatik selepas kembali.")
            }
            PermissionHelper.openInstallUnknownAppsSettings(appContext)
            return
        }

        pendingOpenPermissionFromNotification = false
        UpdateStateHolder.updatePersistedPendingAutoInstall(appContext, false)
        ApkInstaller.launchInstallerOnMainThread(
            context = appContext,
            apkFile = apkFile,
            delayMs = 0L
        ) { result ->
            when (result) {
                ApkInstaller.LaunchResult.LAUNCHED,
                ApkInstaller.LaunchResult.THROTTLED -> Unit

                ApkInstaller.LaunchResult.PERMISSION_REQUIRED -> {
                    UpdateStateHolder.updatePersistedPendingAutoInstall(appContext, true)
                    _uiState.update {
                        it.copy(userMessage = "Benarkan 'Pasang Aplikasi' dahulu. Pemasangan akan dibuka automatik selepas kembali.")
                    }
                    PermissionHelper.openInstallUnknownAppsSettings(appContext)
                }

                ApkInstaller.LaunchResult.INVALID_APK -> {
                    UpdateStateHolder.clearPersistedReady(appContext)
                    UpdateStateHolder.setState(
                        UpdateState.Error("Fail APK tidak sah atau rosak. Sila muat turun semula.", ready.release)
                    )
                }

                ApkInstaller.LaunchResult.FAILED -> {
                    _uiState.update {
                        it.copy(userMessage = "Gagal membuka tetingkap pemasangan APK.")
                    }
                }
            }
        }
    }

    fun requestAutoInstallFromNotification(apkFilePath: String? = null) {
        val ready = UpdateStateHolder.restoreReadyStateIfValid(
            context = appContext,
            overrideApkPath = apkFilePath,
            forceAutoInstall = true
        )
        if (ready != null) {
            pendingOpenPermissionFromNotification = true
        }
    }

    fun tryPendingAutoInstall() {
        val ready = UpdateStateHolder.restoreReadyStateIfValid(appContext) ?: return
        if (!UpdateStateHolder.hasPendingAutoInstall()) return

        val apkFile = File(ready.apkFilePath)
        if (!ApkInstaller.isValidApkForApp(appContext, apkFile)) {
            pendingOpenPermissionFromNotification = false
            UpdateStateHolder.clearPersistedReady(appContext)
            UpdateStateHolder.setState(
                UpdateState.Error("Fail APK tidak lagi sah. Sila muat turun semula.", ready.release)
            )
            return
        }

        if (ApkInstaller.canRequestPackageInstalls(appContext)) {
            pendingOpenPermissionFromNotification = false
            if (UpdateStateHolder.consumePendingAutoInstall(appContext)) {
                ApkInstaller.launchInstallerOnMainThread(
                    context = appContext,
                    apkFile = apkFile,
                    delayMs = AUTO_INSTALL_RESUME_DELAY_MS
                ) { result ->
                    if (result == ApkInstaller.LaunchResult.FAILED) {
                        _uiState.update {
                            it.copy(userMessage = "Gagal membuka pemasang automatik. Tekan 'Pasang Sekarang'.")
                        }
                    } else if (result == ApkInstaller.LaunchResult.INVALID_APK) {
                        UpdateStateHolder.clearPersistedReady(appContext)
                        UpdateStateHolder.setState(
                            UpdateState.Error("Fail APK tidak sah. Sila muat turun semula.", ready.release)
                        )
                    }
                }
            }
        } else if (pendingOpenPermissionFromNotification) {
            pendingOpenPermissionFromNotification = false
            _uiState.update {
                it.copy(userMessage = "Benarkan 'Pasang Aplikasi' dahulu. Pemasangan akan dibuka automatik selepas kembali.")
            }
            PermissionHelper.openInstallUnknownAppsSettings(appContext)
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
        private const val AUTO_INSTALL_RESUME_DELAY_MS = 250L
    }
}
