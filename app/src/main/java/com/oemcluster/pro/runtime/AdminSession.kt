package com.oemcluster.pro.runtime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Admin (teşhis) panelinin oturum kilidi.
 *
 * **Neden bellekte?** Kilit eskiden `motocross_admin_v1` dosyasına yazılıyordu.
 * Dosya yedeğe girmese de, panel açıkken süreç ölen bir cihazda (veya dosyayı
 * kopyalayan bir araçla) panel açık başlıyordu. Teşhis paneli bir *oturum*
 * ayrıcalığıdır, kalıcı bir ayar değil: süreç ölünce kilit kendiliğinden
 * kapanır. Bu yüzden artık hiçbir dosyaya yazılmaz.
 *
 * **Neden tekil?** [ControlCenterScreen] her yeniden çiziminde yeni bir nesne
 * üretirse kilit açma kaybolurdu. Tek örnek, aynı süreçteki bütün
 * Composable'ların aynı oturumu görmesini sağlar; `rememberAdminSession`
 * yalnızca bu örneği hatırlar.
 *
 * Açma yolu bilinçli olarak gizlidir: Kontrol Merkezi → Simülatör
 * sekmesindeki "Simülatörü etkinleştir" satırının etiketine
 * [TAP_WINDOW_MS] içinde [TAP_TARGET] dokunuş. Sayaç anahtara değil etikete
 * bağlıdır; aksi hâlde yedi dokunuş simülasyonu yedi kez açıp kapatırdı.
 */
class AdminSession private constructor() {

    /** Panel erişimi açık mı. Değiştiğinde bağlı Composable'lar yeniden çizilir. */
    var isUnlocked by mutableStateOf(false)
        private set

    fun unlock() {
        if (isUnlocked) return
        isUnlocked = true
    }

    fun lock() {
        if (!isUnlocked) return
        isUnlocked = false
    }

    companion object {
        /** Gizli açma hareketi: kaç dokunuş, ne kadar süre içinde. */
        const val TAP_TARGET = 7
        const val TAP_WINDOW_MS = 6_000L

        /** Kaçıncı dokunuştan sonra sayaç görünür ve titreşim verilir. */
        const val TAP_FEEDBACK_AFTER = 3

        @Volatile
        private var singleton: AdminSession? = null

        /** Aynı süreçte tek oturum; süreç ölünce kilit de ölür. */
        fun get(): AdminSession =
            singleton ?: synchronized(this) {
                singleton ?: AdminSession().also { singleton = it }
            }
    }
}

/** Oturum nesnesini hatırla; tekil örnek olduğu için yeniden oluşturulmaz. */
@Composable
fun rememberAdminSession(): AdminSession = remember { AdminSession.get() }
