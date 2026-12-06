package com.oemcluster.pro

import com.oemcluster.pro.runtime.NativeCallGuard
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * v5.11.0 emülatör düzeltmesi: native kütüphane yüklenemediğinde JNI çağrıları
 * çökme değil, nötr değer üretmeli.
 *
 * JVM'de `System.loadLibrary` her zaman `UnsatisfiedLinkError` verir; köprü bunu
 * yakalar ve [NativeCallGuard] kapalı kalır. Bu test, gerçek cihazda `.so`
 * açılamadığında uygulamanın v5.10.0 davranışında kalmasını kanıtlar.
 */
class NativeLibraryGuardTest {

    @Test
    fun unavailableLibraryNeverInvokesTheJniBlock() {
        assertFalse(NativeCallGuard.isLibraryLoaded)

        var invoked = false
        val value = NativeCallGuard.call(default = 7) {
            invoked = true
            42
        }

        assertEquals(7, value)
        assertFalse(invoked)
    }

    @Test
    fun bridgeWithoutNativeLibraryReturnsNeutralValuesInsteadOfCrashing() {
        assertFalse(NativeTelemetryEngineBridge.isNativeEngineLoaded)
        assertFalse(NativeTelemetryEngineBridge.isRustLibraryLoaded)

        NativeTelemetryEngineBridge.applyCalibrationAndShiftLight(
            useOemSpeedBiasMode = false,
            oemSpeedBiasRatio = 1.0,
            enableJapan299Lock = false,
            autoOptimalShiftMode = false,
            manualStage1Rpm = 0.0,
            manualStage2Rpm = 0.0,
            humanReactionTimeSec = 0.25
        )
        NativeTelemetryEngineBridge.triggerIgnitionSweep(1L)
        NativeTelemetryEngineBridge.triggerZeroLeanCalibrationNow()
        NativeTelemetryEngineBridge.updateAmbientLight(100f, 0)
        NativeTelemetryEngineBridge.updateGnssStatus(visibleSatellites = 0, horizontalAccuracyM = 0.0)
        NativeTelemetryEngineBridge.setAcousticEnabled(false)
        NativeTelemetryEngineBridge.ingestImu400Hz(1L, 0.0, 0.0, 9.81, 0.0, 0.0, 0.0)
        NativeTelemetryEngineBridge.ingestGnssDoppler(1L, 0.0, 0.0, 0.0, 0.0, 0.0)
        NativeTelemetryEngineBridge.ingestMicrophonePcm48kHz(FloatArray(8), 8)

        assertFalse(NativeTelemetryEngineBridge.ensureClusterEngine(0.0, 10.0, 22.0))
        assertFalse(NativeTelemetryEngineBridge.setShadowEnabled(true))
        assertNull(NativeTelemetryEngineBridge.readShadowStats())
        assertNull(NativeTelemetryEngineBridge.readShadowHistogram())
        assertNull(NativeTelemetryEngineBridge.readShadowRing())
        NativeTelemetryEngineBridge.resetShadowStats()
    }
}
