package com.oemcluster.pro.cockpit

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class SystemSubTab(val title: String, val shortCode: String) {
    RIDER("SÜRÜCÜ AYARLARI", "5A"),
    ENGINEER("MÜHENDİS", "5B"),
    DIAGNOSTICS("TEŞHİS & VERİ", "5C"),
}

enum class HandlebarKeyAction(val label: String) {
    CYCLE_SUBMODE("Alt Mod Değiştir"),
    NEXT_GAUGE("Kadran Değiştir"),
    TOGGLE_ZEN("Zen Tam Ekran"),
}

@Immutable
data class EngineerTuningConfig(
    val ekfProcessQ: Float = 0.08f,
    val ekfGpsR: Float = 0.25f,
    val imuNotchHz: Int = 38,
    val fftWindGateDb: Int = -42,
    val gpsSpeedCorrectionPct: Float = 0.0f,
    val oledShiftIntervalSec: Int = 60,
    val thermalMaxFps: Int = 120,
    val tireTrimPct: Float = 0.0f,
    val blackboxRateHz: Int = 25,
    val fftHarmonicsCount: Int = 4,
)

@Immutable
data class SystemUiPreferences(
    val focusLockSpeedKmh: Int = 30,
    val coldRedlineEnabled: Boolean = true,
    val autoDayNight: Boolean = false,
    val forceWgpuPreview: Boolean = false,
    val opticalGlassSheen: Boolean = true,
    val shiftThresholdPct: Int = 90,
    val shiftFlashHz: Int = 8,
    val coldRedlineTempC: Int = 65,
    val orientationLock: String = "YATAY",
    val pressureUnitBar: Boolean = true,
    val audioVolumePct: Int = 80,
    val exhaustToneProfile: String = "V4",
    val crashSensitivity: String = "ORTA",
    val crashCountdownSec: Int = 30,
    val volUpAction: HandlebarKeyAction = HandlebarKeyAction.CYCLE_SUBMODE,
    val volDownAction: HandlebarKeyAction = HandlebarKeyAction.TOGGLE_ZEN,
    val iceCard: IceCardData = IceCardData(),
    val engineer: EngineerTuningConfig = EngineerTuningConfig(),
)

/**
 * v7 SİSTEM ayarları deposu.
 * Mühendis katsayıları şimdilik UI tercihi olarak saklanır ve Rust FFI ucuna bağlanmayı bekler:
 * // TODO(rust-ffi): ekf_set_tuning / imu_set_filter / audio_set_wind_gate
 */
class SystemPreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("system_v7", Context.MODE_PRIVATE)

    var state by mutableStateOf(load())
        private set

    fun update(transform: (SystemUiPreferences) -> SystemUiPreferences) {
        val next = transform(state)
        state = next
        save(next)
    }

    fun resetEngineerDefaults() {
        update { it.copy(engineer = EngineerTuningConfig()) }
    }

    private fun load(): SystemUiPreferences = SystemUiPreferences(
        focusLockSpeedKmh = prefs.getInt(KEY_FOCUS_LOCK, 30),
        coldRedlineEnabled = prefs.getBoolean(KEY_COLD_REDLINE, true),
        autoDayNight = prefs.getBoolean(KEY_AUTO_DAYNIGHT, false),
        forceWgpuPreview = prefs.getBoolean(KEY_FORCE_WGPU, false),
        opticalGlassSheen = prefs.getBoolean(KEY_OPTICAL_SHEEN, true),
        shiftThresholdPct = prefs.getInt(KEY_SHIFT_THR, 90),
        shiftFlashHz = prefs.getInt(KEY_SHIFT_HZ, 8),
        coldRedlineTempC = prefs.getInt(KEY_COLD_TEMP, 65),
        orientationLock = prefs.getString(KEY_ORIENTATION, "YATAY") ?: "YATAY",
        pressureUnitBar = prefs.getBoolean(KEY_PRESSURE_BAR, true),
        audioVolumePct = prefs.getInt(KEY_AUDIO_VOL, 80),
        exhaustToneProfile = prefs.getString(KEY_EXHAUST_PROFILE, "V4") ?: "V4",
        crashSensitivity = prefs.getString(KEY_CRASH_SENS, "ORTA") ?: "ORTA",
        crashCountdownSec = prefs.getInt(KEY_CRASH_SEC, 30),
        volUpAction = runCatching {
            HandlebarKeyAction.valueOf(prefs.getString(KEY_VOL_UP, HandlebarKeyAction.CYCLE_SUBMODE.name)!!)
        }.getOrDefault(HandlebarKeyAction.CYCLE_SUBMODE),
        volDownAction = runCatching {
            HandlebarKeyAction.valueOf(prefs.getString(KEY_VOL_DN, HandlebarKeyAction.TOGGLE_ZEN.name)!!)
        }.getOrDefault(HandlebarKeyAction.TOGGLE_ZEN),
        iceCard = IceCardData(
            riderName = prefs.getString(KEY_ICE_NAME, "SÜRÜCÜ") ?: "SÜRÜCÜ",
            bloodType = prefs.getString(KEY_ICE_BLOOD, "A Rh+") ?: "A Rh+",
            allergies = prefs.getString(KEY_ICE_ALLERGY, "BİLİNEN ALERJİ YOK") ?: "BİLİNEN ALERJİ YOK",
            medications = prefs.getString(KEY_ICE_MEDS, "YOK") ?: "YOK",
            emergencyPhone1 = prefs.getString(KEY_ICE_PHONE, "112 ACİL") ?: "112 ACİL",
            emergencyPhone2 = prefs.getString(KEY_ICE_PHONE2, "") ?: "",
            organDonor = prefs.getBoolean(KEY_ICE_DONOR, false),
        ),
        engineer = EngineerTuningConfig(
            ekfProcessQ = prefs.getFloat(KEY_ENG_Q, 0.08f),
            ekfGpsR = prefs.getFloat(KEY_ENG_R, 0.25f),
            imuNotchHz = prefs.getInt(KEY_ENG_NOTCH, 38),
            fftWindGateDb = prefs.getInt(KEY_ENG_WIND, -42),
            gpsSpeedCorrectionPct = prefs.getFloat(KEY_ENG_GPS, 0.0f),
            oledShiftIntervalSec = prefs.getInt(KEY_OLED_SEC, 60),
            thermalMaxFps = prefs.getInt(KEY_MAX_FPS, 120),
            tireTrimPct = prefs.getFloat(KEY_TIRE_TRIM, 0.0f),
            blackboxRateHz = prefs.getInt(KEY_BLACKBOX_HZ, 25),
            fftHarmonicsCount = prefs.getInt(KEY_FFT_HARMONICS, 4),
        ),
    )

    private fun save(v: SystemUiPreferences) {
        prefs.edit()
            .putInt(KEY_FOCUS_LOCK, v.focusLockSpeedKmh)
            .putBoolean(KEY_COLD_REDLINE, v.coldRedlineEnabled)
            .putBoolean(KEY_AUTO_DAYNIGHT, v.autoDayNight)
            .putBoolean(KEY_FORCE_WGPU, v.forceWgpuPreview)
            .putBoolean(KEY_OPTICAL_SHEEN, v.opticalGlassSheen)
            .putInt(KEY_SHIFT_THR, v.shiftThresholdPct)
            .putInt(KEY_SHIFT_HZ, v.shiftFlashHz)
            .putInt(KEY_COLD_TEMP, v.coldRedlineTempC)
            .putString(KEY_ORIENTATION, v.orientationLock)
            .putBoolean(KEY_PRESSURE_BAR, v.pressureUnitBar)
            .putInt(KEY_AUDIO_VOL, v.audioVolumePct)
            .putString(KEY_EXHAUST_PROFILE, v.exhaustToneProfile)
            .putString(KEY_CRASH_SENS, v.crashSensitivity)
            .putInt(KEY_CRASH_SEC, v.crashCountdownSec)
            .putString(KEY_VOL_UP, v.volUpAction.name)
            .putString(KEY_VOL_DN, v.volDownAction.name)
            .putString(KEY_ICE_NAME, v.iceCard.riderName)
            .putString(KEY_ICE_BLOOD, v.iceCard.bloodType)
            .putString(KEY_ICE_ALLERGY, v.iceCard.allergies)
            .putString(KEY_ICE_MEDS, v.iceCard.medications)
            .putString(KEY_ICE_PHONE, v.iceCard.emergencyPhone1)
            .putString(KEY_ICE_PHONE2, v.iceCard.emergencyPhone2)
            .putBoolean(KEY_ICE_DONOR, v.iceCard.organDonor)
            .putFloat(KEY_ENG_Q, v.engineer.ekfProcessQ)
            .putFloat(KEY_ENG_R, v.engineer.ekfGpsR)
            .putInt(KEY_ENG_NOTCH, v.engineer.imuNotchHz)
            .putInt(KEY_ENG_WIND, v.engineer.fftWindGateDb)
            .putFloat(KEY_ENG_GPS, v.engineer.gpsSpeedCorrectionPct)
            .putInt(KEY_OLED_SEC, v.engineer.oledShiftIntervalSec)
            .putInt(KEY_MAX_FPS, v.engineer.thermalMaxFps)
            .putFloat(KEY_TIRE_TRIM, v.engineer.tireTrimPct)
            .putInt(KEY_BLACKBOX_HZ, v.engineer.blackboxRateHz)
            .putInt(KEY_FFT_HARMONICS, v.engineer.fftHarmonicsCount)
            .apply()
    }

    private companion object {
        const val KEY_FOCUS_LOCK = "focus_lock_kmh"
        const val KEY_COLD_REDLINE = "cold_redline"
        const val KEY_AUTO_DAYNIGHT = "auto_daynight"
        const val KEY_FORCE_WGPU = "force_wgpu_preview"
        const val KEY_OPTICAL_SHEEN = "optical_sheen"
        const val KEY_SHIFT_THR = "shift_thr"
        const val KEY_SHIFT_HZ = "shift_hz"
        const val KEY_COLD_TEMP = "cold_temp"
        const val KEY_ORIENTATION = "orientation_lock"
        const val KEY_PRESSURE_BAR = "pressure_bar"
        const val KEY_AUDIO_VOL = "audio_vol"
        const val KEY_EXHAUST_PROFILE = "exhaust_profile"
        const val KEY_CRASH_SENS = "crash_sens"
        const val KEY_CRASH_SEC = "crash_sec"
        const val KEY_VOL_UP = "vol_up_action"
        const val KEY_VOL_DN = "vol_down_action"
        const val KEY_ICE_NAME = "ice_name"
        const val KEY_ICE_BLOOD = "ice_blood"
        const val KEY_ICE_ALLERGY = "ice_allergy"
        const val KEY_ICE_MEDS = "ice_meds"
        const val KEY_ICE_PHONE = "ice_phone"
        const val KEY_ICE_PHONE2 = "ice_phone2"
        const val KEY_ICE_DONOR = "ice_donor"
        const val KEY_ENG_Q = "eng_q"
        const val KEY_ENG_R = "eng_r"
        const val KEY_ENG_NOTCH = "eng_notch"
        const val KEY_ENG_WIND = "eng_wind"
        const val KEY_ENG_GPS = "eng_gps"
        const val KEY_OLED_SEC = "eng_oled_sec"
        const val KEY_MAX_FPS = "eng_max_fps"
        const val KEY_TIRE_TRIM = "eng_tire_trim"
        const val KEY_BLACKBOX_HZ = "eng_blackbox_hz"
        const val KEY_FFT_HARMONICS = "eng_fft_harmonics"
    }
}
