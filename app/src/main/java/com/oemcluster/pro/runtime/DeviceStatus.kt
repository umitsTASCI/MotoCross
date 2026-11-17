package com.oemcluster.pro.runtime

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Cihaz sağlığı: pil yüzdesi, şarj durumu, pil sıcaklığı ve çizim kadansı.
 *
 * Neden ayrı bir nesne: çerçeve döngüsü her karede yalnızca [targetFps] değerini okur;
 * pahalı sistem sorguları 15 saniyede bir [refresh] ile yapılır. Politika saf bir
 * fonksiyondur ([policyFps]) ve JVM testinde doğrulanır, Android durumu yalnızca
 * [refresh] içinde okunur.
 *
 * Termal koruma neden gerekli: motosiklet üstünde güneş altında şarjda çalışan bir
 * telefon 120 FPS çizimi kaldıramaz; Android kendisi kısar ama bunu ani ve görünür
 * takılmalarla yapar. Burada kademeli küçültme (120 → 60 → 30) aynı korumayı
 * kullanıcıya hissettirmeden uygular.
 */
object DeviceStatus {

    const val FPS_FULL = 120
    const val FPS_WARM = 60
    const val FPS_HOT = 30

    /** Termal eşikler: PowerManager.THERMAL_STATUS_* sabitleriyle aynı sayılar. */
    private const val THERMAL_MODERATE = 2
    private const val THERMAL_SEVERE = 3

    private val _batteryPercent = MutableStateFlow(-1)
    val batteryPercent: StateFlow<Int> = _batteryPercent.asStateFlow()

    private val _charging = MutableStateFlow(false)
    val charging: StateFlow<Boolean> = _charging.asStateFlow()

    private val _batteryTempC = MutableStateFlow<Float?>(null)
    val batteryTempC: StateFlow<Float?> = _batteryTempC.asStateFlow()

    private val _targetFps = MutableStateFlow(FPS_FULL)

    /** Çerçeve döngüsünün okuduğu hedef kadans: 120, 60 veya 30. */
    val targetFps: StateFlow<Int> = _targetFps.asStateFlow()

    /** Sistem durumunu okur. Ucuz değildir; 15 saniyede birden sık çağrılmamalı. */
    fun refresh(context: Context) {
        val battery = context.getSystemService(BatteryManager::class.java)
        val percent = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        _batteryPercent.value = percent.coerceIn(-1, 100)
        _charging.value = battery?.isCharging ?: false

        val sticky = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val tenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?: Int.MIN_VALUE
        val tempC = if (tenths == Int.MIN_VALUE) null else tenths / 10f
        _batteryTempC.value = tempC

        _targetFps.value = policyFps(thermalStatus(context), tempC)
    }

    /**
     * Termal durum ve pil sıcaklığından hedef kadansı seçer.
     *
     * Eşikler bilinçli olarak erken: 40 °C pil motosiklet üstünde normaldir, 45 °C
     * ise şarj + güneş altında uzun süre kalmanın işaretidir. Android'in kendi
     * termal durumu bunlardan daha ağır bastığı için önce o okunur.
     */
    internal fun policyFps(thermalStatus: Int, batteryTempC: Float?): Int = when {
        thermalStatus >= THERMAL_SEVERE -> FPS_HOT
        thermalStatus >= THERMAL_MODERATE -> FPS_WARM
        batteryTempC != null && batteryTempC >= 45f -> FPS_HOT
        batteryTempC != null && batteryTempC >= 40f -> FPS_WARM
        else -> FPS_FULL
    }

    /** API 29 öncesinde sistem termal durumu yoktur; NORMAL (0) varsayılır. */
    private fun thermalStatus(context: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val power = context.getSystemService(PowerManager::class.java) ?: return 0
        return power.currentThermalStatus
    }
}
