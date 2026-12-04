package com.oemcluster.pro

import com.oemcluster.pro.data.OdometerAnchor
import com.oemcluster.pro.data.OdometerAnchorPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Kalıcı kilometre çapasının saf kuralları.
 *
 * Dosya G/Ç'si Android'e bağlı; ama "hangi değer kazanır" ve "diske ne
 * yazılır" kararları saftır. Bu testler, geri yüklenen bir yedeğin sayacı
 * geriye saramamasını ve kullanıcının bilinçli sıfırlamasının engellenmemesini
 * (o yol [OdometerAnchor.resetTo] ile çapayı önce indirir) belgeler.
 */
class OdometerAnchorPolicyTest {

    @Test
    fun theLargerOfAnchorAndDocumentWins() {
        assertEquals(12_500.0, OdometerAnchorPolicy.anchored(12_500.0, 12_500.0), 0.0)
        assertEquals("eski yedek sayacı geriye saramaz", 12_500.0, OdometerAnchorPolicy.anchored(12_500.0, 3_000.0), 0.0)
        assertEquals("yeni sürüş çapayı yükseltir", 13_000.0, OdometerAnchorPolicy.anchored(12_500.0, 13_000.0), 0.0)
    }

    @Test
    fun aCorruptDocumentValueCannotLowerTheAnchor() {
        assertEquals(12_500.0, OdometerAnchorPolicy.anchored(12_500.0, Double.NaN), 0.0)
        assertEquals(12_500.0, OdometerAnchorPolicy.anchored(12_500.0, -1.0), 0.0)
        assertEquals(12_500.0, OdometerAnchorPolicy.anchored(12_500.0, Double.NEGATIVE_INFINITY), 0.0)
        assertEquals(0.0, OdometerAnchorPolicy.anchored(Double.NaN, 0.0), 0.0)
    }

    @Test
    fun bothSidesAreClampedToTheDocumentLimit() {
        assertEquals(
            OdometerAnchor.MAX_KM,
            OdometerAnchorPolicy.anchored(1.0, Double.MAX_VALUE),
            0.0
        )
        assertEquals(
            OdometerAnchor.MAX_KM,
            OdometerAnchorPolicy.anchored(Double.MAX_VALUE, 0.0),
            0.0
        )
    }

    @Test
    fun theDiskAnchorIsQuantizedToAHundredMeters() {
        // Her saniye disk yazmamak için çapa 0,1 km'ye iner; belge değeri
        // bellekte tam kalır.
        assertEquals(12_500.0, OdometerAnchorPolicy.quantizedAnchor(12_500.0), 0.0)
        assertEquals(12_500.0, OdometerAnchorPolicy.quantizedAnchor(12_500.09), 0.0)
        assertEquals(12_500.1, OdometerAnchorPolicy.quantizedAnchor(12_500.1), 1e-9)
        assertEquals(0.0, OdometerAnchorPolicy.quantizedAnchor(Double.NaN), 0.0)
        assertEquals(0.0, OdometerAnchorPolicy.quantizedAnchor(-5.0), 0.0)
    }

    @Test
    fun theAnchorLivesOutsideTheBackedUpDocument() {
        assertEquals("motocross_odo_v1", OdometerAnchor.PREFS_FILE)
        assertEquals(999_999.9, OdometerAnchor.MAX_KM, 0.0)
    }
}
