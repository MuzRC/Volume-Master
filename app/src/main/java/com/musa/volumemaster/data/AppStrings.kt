package com.musa.volumemaster.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

enum class AppLanguage(
    val code: String,
    val nativeLabel: String
) {
    BM("ms", "Bahasa Melayu"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return when (code?.lowercase()) {
                "en" -> EN
                else -> BM
            }
        }
    }
}

object AppLanguageStore {

    private const val PREFS_NAME = "volume_master_prefs"
    private const val KEY_APP_LANGUAGE = "app_language"

    private val _language = MutableStateFlow(AppLanguage.BM)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun load(context: Context): AppLanguage {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.BM.code))
        _language.value = saved
        return saved
    }

    fun save(context: Context, language: AppLanguage) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_APP_LANGUAGE, language.code).apply()
        _language.value = language
    }

    fun get(context: Context): AppLanguage = load(context)
}

data class LocalizedStrings(
    val language: AppLanguage,

    // Navigation & Common
    val appTitle: String,
    val tabChannels: String,
    val tabProfiles: String,
    val tabSettings: String,
    val btnSave: String,
    val btnCancel: String,
    val btnCheck: String,
    val btnEnable: String,
    val btnRetryDownload: String,
    val btnCheckAgain: String,

    // Stream Categories
    val streamMedia: String,
    val streamRing: String,
    val streamNotification: String,
    val streamAlarm: String,
    val streamCall: String,

    // Ringer Modes
    val ringerNormal: String,
    val ringerVibrate: String,
    val ringerSilent: String,

    // Presets
    val presetSilent: String,
    val presetMedium: String,
    val presetLoud: String,

    // Profile Settings Screen
    val profileConfigTitle: String,
    val profileConfigSubtitle: String,
    val resetDefaultDesc: String,
    val modeSilentTitle: String,
    val modeSilentDesc: String,
    val modeMediumTitle: String,
    val modeMediumDesc: String,
    val modeLoudTitle: String,
    val modeLoudDesc: String,
    val sliderMediaLabel: String,
    val sliderOtherLabel: String,

    // App Settings Screen Header
    val settingsTitle: String,
    val settingsSubtitle: String,
    val refreshStatusDesc: String,

    // Language Card
    val languageCardTitle: String,
    val languageCardSubtitle: String,

    // Alarm Auto Full Card
    val alarmCardTitle: String,
    val alarmStatusDisabled: String,
    val alarmPickStartTitle: String,
    val alarmPickEndTitle: String,
    val alarmStartTimeLabel: String,
    val alarmEndTimeLabel: String,
    val alarmActiveDaysLabel: String,
    val alarmCardFooter: String,
    val daysEveryDay: String,
    val daysWeekdays: String,
    val daysWeekends: String,
    val dayMon: String,
    val dayTue: String,
    val dayWed: String,
    val dayThu: String,
    val dayFri: String,
    val daySat: String,
    val daySun: String,

    // App Update Card
    val updateCardTitle: String,
    val updateIdleDesc: String,
    val updateBtnCheck: String,
    val updateCheckingDesc: String,
    val updateBtnDownloadInstall: String,
    val updateDownloadingBgHint: String,
    val updateDownloadingShortHint: String,
    val updateBtnCancelDownload: String,
    val updateVerifyingDesc: String,
    val updateBtnInstallNow: String,

    // Permissions Card
    val permCardTitle: String,
    val permDndTitle: String,
    val permDndDesc: String,
    val permNotifTitle: String,
    val permNotifDescRequired: String,
    val permNotifDescDefault: String,
    val permInstallTitle: String,
    val permInstallDesc: String,
    val permBatteryTitle: String,
    val permBatteryDesc: String,
    val permStatusGranted: String,
    val permStatusOptional: String,
    val permStatusRequired: String,

    // ViewModel Snackbar Messages
    val msgProfileSaved: String,
    val msgProfileReset: String,
    val msgAlarmInvalidRange: String,
    val msgAlarmSameTime: String,
    val msgAlarmMinOneDay: String,
    val msgAlarmDisabledRestored: String,
    val msgAlarmDisabled: String,
    val msgDownloadStarted: String,
    val msgDownloadCancelled: String,
    val msgApkInvalidRedownload: String,
    val msgApkCorruptRedownload: String,
    val msgInstallPermissionPrompt: String,
    val msgInstallerOpenFailed: String,
    val msgAutoInstallFailed: String,
    val msgLanguageChanged: String,

    // Alarm Schedule Notifications
    val notifScheduleChannelName: String,
    val notifScheduleChannelDesc: String,
    val notifAlarmBoostTitle: String,

    // Updater Checker & Service Strings
    val errVersionJsonNotFound: String,
    val errInvalidApkUrl: String,
    val errGithubConnection: String,
    val errUnknown: String,
    val svcPreparingDownload: String,
    val svcTimeoutError: String,
    val svcVerifyingIntegrity: String,
    val svcSha256Failed: String,
    val svcInvalidApkFile: String,
    val svcRangeMismatch: String,
    val svcInvalidRedirect: String,
    val svcTooManyRedirects: String,
    val svcGenericDownloadError: String,
    val svcChannelProgressName: String,
    val svcChannelProgressDesc: String,
    val svcChannelResultName: String,
    val svcChannelResultDesc: String,
    val svcNotifErrorTitle: String,
    val svcNotifCancelAction: String
) {
    fun currentVersionLine(versionName: String, versionCode: Int): String = when (language) {
        AppLanguage.BM -> "Versi semasa: v$versionName (Build $versionCode)"
        AppLanguage.EN -> "Current version: v$versionName (Build $versionCode)"
    }

    fun alarmStatusActive(endTime: String): String = when (language) {
        AppLanguage.BM -> "Aktif sekarang (100%) • Tamat $endTime"
        AppLanguage.EN -> "Active now (100%) • Ends at $endTime"
    }

    fun alarmStatusScheduled(startTime: String, endTime: String, daysSummary: String): String = when (language) {
        AppLanguage.BM -> "Dijadualkan • $startTime – $endTime ($daysSummary)"
        AppLanguage.EN -> "Scheduled • $startTime – $endTime ($daysSummary)"
    }

    fun dayShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> dayMon
        Calendar.TUESDAY -> dayTue
        Calendar.WEDNESDAY -> dayWed
        Calendar.THURSDAY -> dayThu
        Calendar.FRIDAY -> dayFri
        Calendar.SATURDAY -> daySat
        Calendar.SUNDAY -> daySun
        else -> ""
    }

    fun updateUpToDateBanner(version: String): String = when (language) {
        AppLanguage.BM -> "Aplikasi sudah berada pada versi terkini (v$version)."
        AppLanguage.EN -> "App is already on the latest version (v$version)."
    }

    fun updateNewVersionHeader(version: String): String = when (language) {
        AppLanguage.BM -> "Versi Baharu: v$version"
        AppLanguage.EN -> "New Version: v$version"
    }

    fun updateDownloadingTitle(version: String): String = when (language) {
        AppLanguage.BM -> "Memuat turun v$version"
        AppLanguage.EN -> "Downloading v$version"
    }

    fun updateDownloadingTotalLine(downloadedMb: String, totalMb: String): String = when (language) {
        AppLanguage.BM -> "$downloadedMb / $totalMb • $updateDownloadingBgHint"
        AppLanguage.EN -> "$downloadedMb / $totalMb • $updateDownloadingBgHint"
    }

    fun updateDownloadingUnknownLine(downloadedMb: String): String = when (language) {
        AppLanguage.BM -> "Dimuat turun $downloadedMb • $updateDownloadingShortHint"
        AppLanguage.EN -> "Downloaded $downloadedMb • $updateDownloadingShortHint"
    }

    fun updateReadyBanner(version: String): String = when (language) {
        AppLanguage.BM -> "Volume Master v$version siap dimuat turun dan disahkan."
        AppLanguage.EN -> "Volume Master v$version is downloaded and verified."
    }

    fun permRequiredCounter(granted: Int, total: Int): String = when (language) {
        AppLanguage.BM -> "$granted/$total kebenaran wajib aktif"
        AppLanguage.EN -> "$granted/$total required permissions active"
    }

    fun msgVolumeAdjustFailed(categoryTitle: String): String = when (language) {
        AppLanguage.BM -> "Gagal melaras $categoryTitle. Semak izin sistem atau Jangan Ganggu."
        AppLanguage.EN -> "Failed to adjust $categoryTitle. Check system or Do Not Disturb permission."
    }

    fun msgMuteToggleFailed(categoryTitle: String): String = when (language) {
        AppLanguage.BM -> "Gagal tukar status bisu $categoryTitle. Semak izin Jangan Ganggu."
        AppLanguage.EN -> "Failed to toggle mute for $categoryTitle. Check Do Not Disturb permission."
    }

    fun msgRingerModeChanged(modeLabel: String): String = when (language) {
        AppLanguage.BM -> "Mod deringan ditukar ke $modeLabel"
        AppLanguage.EN -> "Ringer mode switched to $modeLabel"
    }

    fun msgRingerModeDndRequired(modeLabel: String): String = when (language) {
        AppLanguage.BM -> "Izin 'Jangan Ganggu' diperlukan untuk tukar ke mod $modeLabel."
        AppLanguage.EN -> "'Do Not Disturb' permission is required to switch to $modeLabel mode."
    }

    fun msgPresetApplied(presetLabel: String): String = when (language) {
        AppLanguage.BM -> "Mod $presetLabel diaktifkan"
        AppLanguage.EN -> "$presetLabel mode activated"
    }

    fun msgPresetPartial(presetLabel: String): String = when (language) {
        AppLanguage.BM -> "Mod $presetLabel separa aktif. Semak izin 'Jangan Ganggu'."
        AppLanguage.EN -> "$presetLabel mode partially applied. Check 'Do Not Disturb' permission."
    }

    fun msgAlarmEnabledActive(endTime: String): String = when (language) {
        AppLanguage.BM -> "Jadual aktif: penggera dinaikkan ke 100% sehingga $endTime."
        AppLanguage.EN -> "Schedule active: alarm raised to 100% until $endTime."
    }

    fun msgAlarmEnabledScheduled(startTime: String, endTime: String): String = when (language) {
        AppLanguage.BM -> "Jadual penggera penuh diaktifkan ($startTime – $endTime)."
        AppLanguage.EN -> "Auto-max alarm schedule enabled ($startTime – $endTime)."
    }

    fun msgAlarmStartSet(startTime: String): String = when (language) {
        AppLanguage.BM -> "Masa mula ditetapkan ke $startTime."
        AppLanguage.EN -> "Start time set to $startTime."
    }

    fun msgAlarmEndSet(endTime: String): String = when (language) {
        AppLanguage.BM -> "Masa tamat ditetapkan ke $endTime."
        AppLanguage.EN -> "End time set to $endTime."
    }

    fun msgAlreadyLatestSnackbar(version: String): String = when (language) {
        AppLanguage.BM -> "Volume Master sudah menggunakan versi terkini (v$version)."
        AppLanguage.EN -> "Volume Master is already on the latest version (v$version)."
    }

    fun msgStartServiceFailed(detail: String?): String = when (language) {
        AppLanguage.BM -> "Gagal memulakan servis muat turun: ${detail ?: "ralat sistem"}"
        AppLanguage.EN -> "Failed to start download service: ${detail ?: "system error"}"
    }

    fun notifAlarmBoostBody(origPercent: Int, endTime: String): String = when (language) {
        AppLanguage.BM -> "Kelantangan penggera dinaikkan ke 100% (asal $origPercent%). Akan dikembalikan sekitar $endTime."
        AppLanguage.EN -> "Alarm volume raised to 100% (was $origPercent%). Will restore around $endTime."
    }

    fun notifAlarmRestoredTitle(restoredPercent: Int): String = when (language) {
        AppLanguage.BM -> "Penggera Dikembalikan ($restoredPercent%)"
        AppLanguage.EN -> "Alarm Restored ($restoredPercent%)"
    }

    fun notifAlarmRestoredBody(restoredPercent: Int): String = when (language) {
        AppLanguage.BM -> "Jadual tamat. Kelantangan penggera dikembalikan ke paras asal ($restoredPercent%)."
        AppLanguage.EN -> "Schedule ended. Alarm volume restored to its previous level ($restoredPercent%)."
    }

    fun errGithubHttp(code: Int): String = when (language) {
        AppLanguage.BM -> "Pelayan GitHub memulangkan kod ralat HTTP $code."
        AppLanguage.EN -> "GitHub server returned HTTP error $code."
    }

    fun errReadUpdateInfo(detail: String?): String = when (language) {
        AppLanguage.BM -> "Gagal membaca maklumat kemaskini: ${detail ?: errUnknown}"
        AppLanguage.EN -> "Failed to read update info: ${detail ?: errUnknown}"
    }

    fun svcHttpDownloadError(code: Int): String = when (language) {
        AppLanguage.BM -> "Gagal memuat turun APK (HTTP $code)."
        AppLanguage.EN -> "Failed to download APK (HTTP $code)."
    }

    fun svcRetryingLabel(nextAttempt: Int, maxAttempts: Int): String = when (language) {
        AppLanguage.BM -> "Sambungan terganggu. Menyambung semula ($nextAttempt/$maxAttempts)..."
        AppLanguage.EN -> "Connection interrupted. Resuming ($nextAttempt/$maxAttempts)..."
    }

    fun svcRetryFailedError(maxAttempts: Int): String = when (language) {
        AppLanguage.BM -> "Gagal memuat turun kemaskini selepas $maxAttempts cubaan."
        AppLanguage.EN -> "Failed to download update after $maxAttempts attempts."
    }

    fun svcProgressLabel(
        percent: Int,
        downloadedMb: String,
        totalMb: String?,
        attempt: Int
    ): String {
        val retryTag = if (attempt > 1) {
            when (language) {
                AppLanguage.BM -> " • Cubaan $attempt"
                AppLanguage.EN -> " • Attempt $attempt"
            }
        } else {
            ""
        }
        return if (totalMb != null) {
            "$percent% • $downloadedMb / $totalMb$retryTag"
        } else {
            when (language) {
                AppLanguage.BM -> "Dimuat turun $downloadedMb$retryTag"
                AppLanguage.EN -> "Downloaded $downloadedMb$retryTag"
            }
        }
    }

    fun svcNotifProgressTitle(versionName: String): String = when (language) {
        AppLanguage.BM -> "Memuat turun Volume Master v$versionName"
        AppLanguage.EN -> "Downloading Volume Master v$versionName"
    }

    fun svcNotifReadyTitle(versionName: String): String = when (language) {
        AppLanguage.BM -> "Kemaskini v$versionName Siap Dimuat Turun"
        AppLanguage.EN -> "Update v$versionName Ready to Install"
    }

    fun svcNotifReadyBody(versionName: String, canInstall: Boolean): String = when (language) {
        AppLanguage.BM -> if (canInstall) {
            "Ketuk untuk memasang Volume Master v$versionName sekarang."
        } else {
            "Muat turun selesai. Ketuk untuk benarkan pemasangan dan terus pasang."
        }
        AppLanguage.EN -> if (canInstall) {
            "Tap to install Volume Master v$versionName now."
        } else {
            "Download complete. Tap to allow install permission and proceed."
        }
    }
}

object AppStrings {

    private val malay = LocalizedStrings(
        language = AppLanguage.BM,

        appTitle = "Volume Master",
        tabChannels = "Saluran",
        tabProfiles = "Profil",
        tabSettings = "Tetapan",
        btnSave = "Simpan",
        btnCancel = "Batal",
        btnCheck = "Semak",
        btnEnable = "Aktifkan",
        btnRetryDownload = "Cuba Muat Turun",
        btnCheckAgain = "Semak Semula",

        streamMedia = "Media",
        streamRing = "Dering",
        streamNotification = "Notifikasi",
        streamAlarm = "Penggera",
        streamCall = "Panggilan",

        ringerNormal = "Normal",
        ringerVibrate = "Getar",
        ringerSilent = "Senyap",

        presetSilent = "Senyap",
        presetMedium = "Sederhana",
        presetLoud = "Nyaring",

        profileConfigTitle = "Konfigurasi Profil",
        profileConfigSubtitle = "Laraskan nilai asas untuk 3 butang pantas",
        resetDefaultDesc = "Reset Nilai Asal",
        modeSilentTitle = "Mod Senyap",
        modeSilentDesc = "Media senyap, saluran lain kekal bersedia",
        modeMediumTitle = "Mod Sederhana",
        modeMediumDesc = "Keseimbangan selesa untuk pejabat dan rumah",
        modeLoudTitle = "Mod Nyaring",
        modeLoudDesc = "Paras tinggi untuk persekitaran bising atau luar rumah",
        sliderMediaLabel = "Bunyi Media",
        sliderOtherLabel = "Saluran Lain (Dering/Notif/Alarm)",

        settingsTitle = "Tetapan Aplikasi",
        settingsSubtitle = "Bahasa, jadual penggera, kemaskini dan kebenaran",
        refreshStatusDesc = "Segar Semula Status",

        languageCardTitle = "Bahasa / Language",
        languageCardSubtitle = "Tukar bahasa paparan aplikasi secara serta-merta",

        alarmCardTitle = "Penggera Auto Penuh",
        alarmStatusDisabled = "Dimatikan",
        alarmPickStartTitle = "Pilih Masa Mula",
        alarmPickEndTitle = "Pilih Masa Tamat",
        alarmStartTimeLabel = "Masa Mula",
        alarmEndTimeLabel = "Masa Tamat",
        alarmActiveDaysLabel = "Hari Aktif",
        alarmCardFooter = "Kelantangan penggera dinaikkan ke 100% pada masa mula dan dipulihkan ke paras asal pada masa tamat berserta notifikasi. Pastikan kebenaran Notifikasi aktif.",
        daysEveryDay = "Setiap hari",
        daysWeekdays = "Isn – Jum",
        daysWeekends = "Sab – Aha",
        dayMon = "Isn",
        dayTue = "Sel",
        dayWed = "Rab",
        dayThu = "Kha",
        dayFri = "Jum",
        daySat = "Sab",
        daySun = "Aha",

        updateCardTitle = "Kemaskini Aplikasi",
        updateIdleDesc = "Semak versi baharu secara terus daripada GitHub. Muat turun berjalan di latar depan dan kekal aktif walaupun skrin padam.",
        updateBtnCheck = "Semak Kemaskini",
        updateCheckingDesc = "Menyemak kemaskini baharu di GitHub...",
        updateBtnDownloadInstall = "Muat Turun & Pasang",
        updateDownloadingBgHint = "Aktif di latar depan walau skrin padam",
        updateDownloadingShortHint = "Aktif di latar depan",
        updateBtnCancelDownload = "Batal Muat Turun",
        updateVerifyingDesc = "Mengesahkan keselamatan fail APK (SHA-256)...",
        updateBtnInstallNow = "Pasang Sekarang",

        permCardTitle = "Semakan Kebenaran",
        permDndTitle = "Akses Jangan Ganggu (DND)",
        permDndDesc = "Diperlukan untuk tukar mod Senyap/Getar dan laras dering tanpa sekatan sistem.",
        permNotifTitle = "Notifikasi Sistem",
        permNotifDescRequired = "Diperlukan untuk papar status jadual penggera, progres kemaskini, dan siap pasang.",
        permNotifDescDefault = "Diaktifkan secara lalai untuk versi Android peranti ini.",
        permInstallTitle = "Pasang Aplikasi (APK)",
        permInstallDesc = "Diperlukan untuk membuka pemasang secara automatik selepas kemaskini siap dimuat turun.",
        permBatteryTitle = "Abaikan Pengoptimuman Bateri",
        permBatteryDesc = "Pilihan (disyorkan) supaya sistem tidak melengahkan jadual penggera atau muat turun semasa skrin padam.",
        permStatusGranted = "Aktif",
        permStatusOptional = "Pilihan",
        permStatusRequired = "Diperlukan",

        msgProfileSaved = "Tetapan profil berjaya disimpan",
        msgProfileReset = "Tetapan profil dikembalikan ke asal",
        msgAlarmInvalidRange = "Pastikan masa mula tidak sama dengan masa tamat dan pilih sekurang-kurangnya satu hari.",
        msgAlarmSameTime = "Masa mula dan masa tamat tidak boleh sama.",
        msgAlarmMinOneDay = "Sekurang-kurangnya satu hari mesti dipilih.",
        msgAlarmDisabledRestored = "Jadual dimatikan dan kelantangan penggera dikembalikan.",
        msgAlarmDisabled = "Jadual penggera auto penuh dimatikan.",
        msgDownloadStarted = "Muat turun latar depan dimulakan. Boleh padam skrin seperti biasa.",
        msgDownloadCancelled = "Muat turun kemaskini dibatalkan.",
        msgApkInvalidRedownload = "Fail APK tidak lagi ditemui atau tidak sah. Sila muat turun semula.",
        msgApkCorruptRedownload = "Fail APK tidak sah atau rosak. Sila muat turun semula.",
        msgInstallPermissionPrompt = "Benarkan 'Pasang Aplikasi' dahulu. Pemasangan akan dibuka automatik selepas kembali.",
        msgInstallerOpenFailed = "Gagal membuka tetingkap pemasangan APK.",
        msgAutoInstallFailed = "Gagal membuka pemasang automatik. Tekan 'Pasang Sekarang'.",
        msgLanguageChanged = "Bahasa ditukar ke Bahasa Melayu",

        notifScheduleChannelName = "Jadual Penggera Auto",
        notifScheduleChannelDesc = "Memaklumkan apabila kelantangan penggera dinaikkan ke 100% atau dikembalikan.",
        notifAlarmBoostTitle = "Penggera Auto Penuh (100%)",

        errVersionJsonNotFound = "Fail version.json belum ditemui di GitHub. Jalankan build release pertama dahulu.",
        errInvalidApkUrl = "Pautan muat turun APK dalam version.json tidak sah.",
        errGithubConnection = "Gagal berhubung dengan GitHub. Semak sambungan internet anda.",
        errUnknown = "ralat tidak diketahui",
        svcPreparingDownload = "Menyediakan muat turun...",
        svcTimeoutError = "Had masa servis latar depan tamat. Sila cuba muat turun semula.",
        svcVerifyingIntegrity = "Mengesahkan integriti fail...",
        svcSha256Failed = "Pengesahan SHA-256 gagal. Fail muat turun mungkin rosak.",
        svcInvalidApkFile = "Fail APK tidak sah atau tidak sepadan dengan Volume Master.",
        svcRangeMismatch = "Julat muat turun tidak sepadan. Memulakan semula muat turun.",
        svcInvalidRedirect = "Pautan alihan muat turun tidak sah.",
        svcTooManyRedirects = "Terlalu banyak alihan pautan muat turun.",
        svcGenericDownloadError = "Ralat semasa memuat turun kemaskini.",
        svcChannelProgressName = "Progres Kemaskini",
        svcChannelProgressDesc = "Memaparkan progres muat turun kemaskini Volume Master.",
        svcChannelResultName = "Status Kemaskini",
        svcChannelResultDesc = "Memaklumkan apabila fail kemaskini sedia untuk dipasang.",
        svcNotifErrorTitle = "Muat Turun Kemaskini Gagal",
        svcNotifCancelAction = "Batal"
    )

    private val english = LocalizedStrings(
        language = AppLanguage.EN,

        appTitle = "Volume Master",
        tabChannels = "Channels",
        tabProfiles = "Profiles",
        tabSettings = "Settings",
        btnSave = "Save",
        btnCancel = "Cancel",
        btnCheck = "Check",
        btnEnable = "Enable",
        btnRetryDownload = "Retry Download",
        btnCheckAgain = "Check Again",

        streamMedia = "Media",
        streamRing = "Ring",
        streamNotification = "Notification",
        streamAlarm = "Alarm",
        streamCall = "Call",

        ringerNormal = "Normal",
        ringerVibrate = "Vibrate",
        ringerSilent = "Silent",

        presetSilent = "Silent",
        presetMedium = "Medium",
        presetLoud = "Loud",

        profileConfigTitle = "Profile Configuration",
        profileConfigSubtitle = "Adjust preset levels for the 3 quick buttons",
        resetDefaultDesc = "Reset Defaults",
        modeSilentTitle = "Silent Mode",
        modeSilentDesc = "Mute media while keeping other channels ready",
        modeMediumTitle = "Medium Mode",
        modeMediumDesc = "Comfortable balance for office and home",
        modeLoudTitle = "Loud Mode",
        modeLoudDesc = "High volume for noisy or outdoor environments",
        sliderMediaLabel = "Media Volume",
        sliderOtherLabel = "Other Channels (Ring/Notif/Alarm)",

        settingsTitle = "App Settings",
        settingsSubtitle = "Language, alarm schedule, updates and permissions",
        refreshStatusDesc = "Refresh Status",

        languageCardTitle = "Language / Bahasa",
        languageCardSubtitle = "Switch the app display language immediately",

        alarmCardTitle = "Auto-Max Alarm",
        alarmStatusDisabled = "Disabled",
        alarmPickStartTitle = "Select Start Time",
        alarmPickEndTitle = "Select End Time",
        alarmStartTimeLabel = "Start Time",
        alarmEndTimeLabel = "End Time",
        alarmActiveDaysLabel = "Active Days",
        alarmCardFooter = "Alarm volume is raised to 100% at the start time and restored to its previous level at the end time with a notification. Ensure Notifications permission is active.",
        daysEveryDay = "Every day",
        daysWeekdays = "Mon – Fri",
        daysWeekends = "Sat – Sun",
        dayMon = "Mon",
        dayTue = "Tue",
        dayWed = "Wed",
        dayThu = "Thu",
        dayFri = "Fri",
        daySat = "Sat",
        daySun = "Sun",

        updateCardTitle = "App Updates",
        updateIdleDesc = "Check for new versions directly from GitHub. Downloads run in the foreground and stay active even when the screen is off.",
        updateBtnCheck = "Check for Updates",
        updateCheckingDesc = "Checking GitHub for new updates...",
        updateBtnDownloadInstall = "Download & Install",
        updateDownloadingBgHint = "Active in foreground even with screen off",
        updateDownloadingShortHint = "Active in foreground",
        updateBtnCancelDownload = "Cancel Download",
        updateVerifyingDesc = "Verifying APK integrity (SHA-256)...",
        updateBtnInstallNow = "Install Now",

        permCardTitle = "Permission Check",
        permDndTitle = "Do Not Disturb (DND) Access",
        permDndDesc = "Required to switch Silent/Vibrate modes and adjust ring volume without system restrictions.",
        permNotifTitle = "System Notifications",
        permNotifDescRequired = "Required to display alarm schedule status, download progress, and install prompts.",
        permNotifDescDefault = "Enabled by default on this Android version.",
        permInstallTitle = "Install Apps (APK)",
        permInstallDesc = "Required to automatically launch the installer once an update finishes downloading.",
        permBatteryTitle = "Ignore Battery Optimizations",
        permBatteryDesc = "Optional (recommended) so Android does not delay alarm schedules or downloads when the screen is off.",
        permStatusGranted = "Active",
        permStatusOptional = "Optional",
        permStatusRequired = "Required",

        msgProfileSaved = "Profile settings saved",
        msgProfileReset = "Profile settings reset to defaults",
        msgAlarmInvalidRange = "Make sure start time differs from end time and at least one day is selected.",
        msgAlarmSameTime = "Start time and end time cannot be the same.",
        msgAlarmMinOneDay = "At least one day must be selected.",
        msgAlarmDisabledRestored = "Schedule disabled and alarm volume restored.",
        msgAlarmDisabled = "Auto-max alarm schedule disabled.",
        msgDownloadStarted = "Foreground download started. You may turn off the screen normally.",
        msgDownloadCancelled = "Update download cancelled.",
        msgApkInvalidRedownload = "APK file is missing or invalid. Please download again.",
        msgApkCorruptRedownload = "APK file is invalid or corrupted. Please download again.",
        msgInstallPermissionPrompt = "Allow 'Install Apps' first. Installation will open automatically when you return.",
        msgInstallerOpenFailed = "Failed to open APK installer window.",
        msgAutoInstallFailed = "Failed to open installer automatically. Tap 'Install Now'.",
        msgLanguageChanged = "Language switched to English",

        notifScheduleChannelName = "Auto Alarm Schedule",
        notifScheduleChannelDesc = "Notifies when alarm volume is raised to 100% or restored.",
        notifAlarmBoostTitle = "Auto-Max Alarm (100%)",

        errVersionJsonNotFound = "version.json was not found on GitHub. Run the first release build first.",
        errInvalidApkUrl = "Invalid APK download link in version.json.",
        errGithubConnection = "Unable to connect to GitHub. Check your internet connection.",
        errUnknown = "unknown error",
        svcPreparingDownload = "Preparing download...",
        svcTimeoutError = "Foreground service time limit reached. Please try downloading again.",
        svcVerifyingIntegrity = "Verifying file integrity...",
        svcSha256Failed = "SHA-256 verification failed. The downloaded file may be corrupted.",
        svcInvalidApkFile = "APK file is invalid or does not match Volume Master.",
        svcRangeMismatch = "Download byte range mismatch. Restarting download.",
        svcInvalidRedirect = "Invalid download redirect URL.",
        svcTooManyRedirects = "Too many download URL redirects.",
        svcGenericDownloadError = "Error occurred while downloading update.",
        svcChannelProgressName = "Update Progress",
        svcChannelProgressDesc = "Shows download progress for Volume Master updates.",
        svcChannelResultName = "Update Status",
        svcChannelResultDesc = "Notifies when an update file is ready to install.",
        svcNotifErrorTitle = "Update Download Failed",
        svcNotifCancelAction = "Cancel"
    )

    fun of(language: AppLanguage): LocalizedStrings = when (language) {
        AppLanguage.BM -> malay
        AppLanguage.EN -> english
    }

    fun fromContext(context: Context): LocalizedStrings {
        return of(AppLanguageStore.get(context))
    }
}
