package com.oemcluster.pro

import com.oemcluster.pro.data.BikePresetCatalog
import com.oemcluster.pro.domain.AccelerationModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccelerationModelTest {

    @Test
    fun predictionsArePhysicalForEveryCatalogBike() {
        var checked = 0
        BikePresetCatalog.all.forEach { bike ->
            val p = AccelerationModel.predict(bike)
            val label = "${bike.profileId} (${bike.brand} ${bike.modelName})"

            // Kısa son dişliye sahip arazi modelleri son viteste kesiciye
            // takıldığı için 100 km/h'e hiç ulaşamayabilir; bu durumda -1 döner.
            val reachable = p.gearingLimitedTopSpeedKmh >= 101.0
            if (reachable) {
                assertTrue("$label: 0-100 yok (vites sınırı ${p.gearingLimitedTopSpeedKmh})", p.zeroTo100Sec > 0.0)
                assertTrue("$label: 0-100 mantıksız: ${p.zeroTo100Sec}", p.zeroTo100Sec in 1.0..35.0)
                assertTrue(
                    "$label: 0-60 >= 0-100 (${p.zeroTo60Sec} / ${p.zeroTo100Sec})",
                    p.zeroTo60Sec in 0.0..p.zeroTo100Sec
                )
            } else {
                assertEquals("$label: ulaşılamayan 0-100 -1 olmalı", -1.0, p.zeroTo100Sec, 0.0)
            }
            assertTrue("$label: çeyrek mil yok", p.quarterMileSec > 0.0)
            assertTrue("$label: çeyrek mil mantıksız: ${p.quarterMileSec}", p.quarterMileSec in 8.0..40.0)
            assertTrue("$label: son hız mantıksız: ${p.topSpeedKmh}", p.topSpeedKmh in 50.0..360.0)
            assertTrue(
                "$label: son hız vites sınırını aşıyor (${p.topSpeedKmh} > ${p.gearingLimitedTopSpeedKmh})",
                p.topSpeedKmh <= p.gearingLimitedTopSpeedKmh + 2.0
            )
            // Aerodinamik denge son vitesten önce yakalanabilir; o yüzden üst
            // viteslere hiç çıkılmamış olması fiziksel olarak normaldir.
            assertTrue("$label: hiç vites değişmedi", p.shiftCount in 1..(bike.effectiveGearCount - 1))
            checked++
        }
        assertTrue("Hiç motor doğrulanmadı", checked > 250)
    }

    @Test
    fun morePowerfulBikePredictsFasterAcceleration() {
        // Yalnızca 100 km/h'e ulaşabilen modeller karşılaştırılır.
        val withTimes = BikePresetCatalog.all.map { it to AccelerationModel.predict(it) }
            .filter { it.second.zeroTo100Sec > 0.0 }
            .sortedBy { (bike, _) -> bike.maxPowerHp / (bike.totalMassKg / 1000.0) }
        val (slowest, slow) = withTimes.first()
        val (fastest, fast) = withTimes.last()

        assertTrue(
            "En güçsüz ${slowest.profileId} (${slow.zeroTo100Sec}s) en güçlüden " +
                "${fastest.profileId} (${fast.zeroTo100Sec}s) hızlı çıktı",
            fast.zeroTo100Sec < slow.zeroTo100Sec
        )
        assertTrue(
            "En güçlü motorun son hızı daha yüksek olmalı: ${fast.topSpeedKmh} / ${slow.topSpeedKmh}",
            fast.topSpeedKmh > slow.topSpeedKmh
        )
    }
}
