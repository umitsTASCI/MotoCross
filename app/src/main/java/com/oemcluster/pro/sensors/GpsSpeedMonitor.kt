package com.oemcluster.pro.sensors

import com.oemcluster.pro.domain.GpsSpeedUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * GNSS hız işlemcisinin UI'a açılan penceresi.
 *
 * [GpsSpeedometerProcessor] saf Kotlin'dir ve Android'e bağımlı değildir;
 * bu nesne ise son kabul edilen fix'i panel/HUD'ın okuyabileceği tek bir
 * [StateFlow] olarak yayınlar. Kontrol merkezi kapalıyken de yayın yapılır,
 * böylece panel açıldığı an güncel değer hazırdır.
 */
object GpsSpeedMonitor {

    private val _state = MutableStateFlow(GpsSpeedUiState())
    val state: StateFlow<GpsSpeedUiState> = _state.asStateFlow()

    private val _lastCoordinates = MutableStateFlow<Pair<Double, Double>?>(null)
    val lastCoordinates: StateFlow<Pair<Double, Double>?> = _lastCoordinates.asStateFlow()

    fun publishCoordinates(latDeg: Double, lonDeg: Double) {
        if (latDeg.isFinite() && lonDeg.isFinite()) {
            _lastCoordinates.value = latDeg to lonDeg
        }
    }

    fun publish(snapshot: GpsSpeedometerSnapshot, nowElapsedNanos: Long) {
        val lastFixNanos = if (snapshot.hasFix && snapshot.fixAgeSec.isFinite()) {
            nowElapsedNanos - (snapshot.fixAgeSec * 1e9).toLong()
        } else {
            0L
        }
        _state.value = GpsSpeedUiState(
            hasFix = snapshot.hasFix,
            speedKmh = snapshot.displayedSpeedKmh,
            targetSpeedMs = snapshot.targetSpeedMs,
            accuracyMs = snapshot.speedAccuracyMs,
            horizontalAccuracyM = snapshot.horizontalAccuracyM,
            lastFixNanos = lastFixNanos,
            satelliteCount = snapshot.satelliteCount,
            source = snapshot.speedSource,
            positionSpeedKmh = snapshot.positionSpeedMs * 3.6,
            positionWindowSec = snapshot.positionWindowSec,
            bearingDeg = snapshot.bearingDeg,
            hasAltitude = snapshot.hasAltitude,
            altitudeM = snapshot.altitudeM,
            acceptedFixCount = snapshot.acceptedFixCount
        )
    }

    fun clear() {
        _state.value = GpsSpeedUiState()
        _lastCoordinates.value = null
    }
}
