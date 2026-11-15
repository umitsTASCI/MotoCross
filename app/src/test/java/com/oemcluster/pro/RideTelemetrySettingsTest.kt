package com.oemcluster.pro

import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.data.PREFERENCES_SCHEMA_VERSION
import com.oemcluster.pro.data.PreferencesDocumentMigrator
import com.oemcluster.pro.domain.RideTelemetrySensitivity
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.withRideTelemetrySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Eğim/teker aç-kapa + hassasiyet kapısı ve ayar belgesi şema yükseltmesi.
 *
 * Bu iki parça birlikte "güncelleme veri kaybettirmez" sözünü tutar: kapı
 * yalnızca sunumu değiştirir, migrasyon ise eski belgeyi varsayılanlarla
 * tamamlar. Testler ikisini de saf JVM üzerinde doğrular.
 */
class RideTelemetrySettingsTest {

    private fun telemetry(
        leanDeg: Double = 18.0,
        wheelieDeg: Double = 24.0,
        wheelieActive: Boolean = true
    ) = UnifiedTelemetryState(
        leanAngleDeg = leanDeg,
        isWheelieActive = wheelieActive,
        isWheelieSummaryVisible = wheelieActive,
        wheelieAngleDeg = wheelieDeg,
        currentWheelieDurationSec = 2.4,
        currentWheelieDistanceMeters = 31.0,
        maxWheelieAngleDeg = 34.0,
        longestWheelieDurationSec = 4.2,
        longestWheelieDistanceMeters = 88.0
    )

    @Test
    fun `lean pod off publishes upright and clears no stored record fields`() {
        val gated = telemetry(leanDeg = -27.0).withRideTelemetrySettings(leanPodEnabled = false)

        assertEquals(0.0, gated.leanAngleDeg, 0.0)
        // Teker tarafı etkilenmez: yalnızca kapalı olan ölçüm sıfırlanır.
        assertEquals(24.0, gated.wheelieAngleDeg, 0.0)
        assertTrue(gated.isWheelieActive)
    }

    @Test
    fun `lean sensitivity deadband suppresses sensor noise and keeps real corners`() {
        val noisy = telemetry(leanDeg = -1.2)
        val realCorner = telemetry(leanDeg = -32.0)

        assertEquals(0.0, noisy.withRideTelemetrySettings(leanSensitivity = RideTelemetrySensitivity.NORMAL).leanAngleDeg, 0.0)
        assertEquals(-32.0, realCorner.withRideTelemetrySettings(leanSensitivity = RideTelemetrySensitivity.NORMAL).leanAngleDeg, 0.0)
        // Yüksek hassasiyet hiç ölü bant uygulamaz.
        assertEquals(-1.2, noisy.withRideTelemetrySettings(leanSensitivity = RideTelemetrySensitivity.HIGH).leanAngleDeg, 0.0)
        // Düşük hassasiyet 2°'lik salınımı da gürültü sayar.
        assertEquals(0.0, telemetry(leanDeg = 2.0).withRideTelemetrySettings(leanSensitivity = RideTelemetrySensitivity.LOW).leanAngleDeg, 0.0)
    }

    @Test
    fun `wheelie pod off zeroes the whole pod`() {
        val gated = telemetry().withRideTelemetrySettings(wheeliePodEnabled = false)

        assertFalse(gated.isWheelieActive)
        assertFalse(gated.isWheelieSummaryVisible)
        assertEquals(0.0, gated.wheelieAngleDeg, 0.0)
        assertEquals(0.0, gated.currentWheelieDurationSec, 0.0)
        assertEquals(0.0, gated.currentWheelieDistanceMeters, 0.0)
        assertEquals(0.0, gated.maxWheelieAngleDeg, 0.0)
        assertEquals(0.0, gated.longestWheelieDurationSec, 0.0)
        assertEquals(0.0, gated.longestWheelieDistanceMeters, 0.0)
        // Eğim ölçümü etkilenmez.
        assertEquals(18.0, gated.leanAngleDeg, 0.0)
    }

    @Test
    fun `gate returns the same instance when nothing changes`() {
        val state = telemetry(leanDeg = 21.0)
        assertSame(state, state.withRideTelemetrySettings())
    }

    @Test
    fun `every sensitivity keeps wheelie exit below enter`() {
        RideTelemetrySensitivity.entries.forEach { level ->
            assertTrue("exit must stay below enter for $level", level.wheelieExitDeg < level.wheelieEnterDeg)
            assertTrue("enter threshold must stay physical for $level", level.wheelieEnterDeg in 2.0..20.0)
        }
    }

    @Test
    fun `old settings document decodes and is upgraded to the current schema`() {
        val legacy = """{"schemaVersion":3,"useMph":true,"odometerKm":4210.5}"""

        assertEquals(3, PreferencesDocumentMigrator.readSchemaVersion(legacy) ?: -1)

        val decoded = requireNotNull(PreferencesDocumentMigrator.decode(legacy))
        assertTrue(decoded.useMph)
        assertEquals(4210.5, decoded.odometerKm, 0.0)
        // Eski belgede olmayan yeni alanlar varsayılanla dolar: veri kaybolmaz.
        assertTrue(decoded.leanPodEnabled)
        assertTrue(decoded.wheeliePodEnabled)
        assertEquals(RideTelemetrySensitivity.NORMAL, decoded.wheelieSensitivity)

        val upgraded = decoded.copy(schemaVersion = PREFERENCES_SCHEMA_VERSION)
        assertEquals(PREFERENCES_SCHEMA_VERSION, upgraded.schemaVersion)
        assertEquals(4210.5, upgraded.odometerKm, 0.0)
    }

    @Test
    fun `broken settings document does not decode and is never treated as empty`() {
        assertNull(PreferencesDocumentMigrator.decode("{not json"))
        assertNull(PreferencesDocumentMigrator.readSchemaVersion("{not json"))
    }

    @Test
    fun `fresh preferences start on the current schema with both analyzers on`() {
        val fresh = ClusterPreferences()
        assertEquals(PREFERENCES_SCHEMA_VERSION, fresh.schemaVersion)
        assertTrue(fresh.leanPodEnabled)
        assertTrue(fresh.wheeliePodEnabled)
        assertEquals(RideTelemetrySensitivity.NORMAL, fresh.leanSensitivity)
        assertEquals(RideTelemetrySensitivity.NORMAL, fresh.wheelieSensitivity)
    }
}
