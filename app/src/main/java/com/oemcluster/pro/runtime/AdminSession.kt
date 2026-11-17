package com.oemcluster.pro.runtime

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

/**
 * Admin (teşhis) panelinin kilidi.
 *
 * Kilit durumu araç belgesinden (`cluster_document`) **ayrı** bir dosyada
 * tutulur: böylece [com.oemcluster.pro.data.PREFERENCES_SCHEMA_VERSION]
 * artmaz, yedek dosyasına sızmaz ve "panel açık" bilgisi kullanıcı ayarlarıyla
 * birlikte başka bir sürüme taşınmaz.
 *
 * Açma yolu bilinçli olarak gizlidir: Kontrol Merkezi → Simülatör
 * sekmesindeki "Simülatörü etkinleştir" satırının etiketine
 * [TAP_WINDOW_MS] içinde [TAP_TARGET] dokunuş. Sayaç anahtara değil etikete
 * bağlıdır; aksi hâlde yedi dokunuş simülasyonu yedi kez açıp kapatırdı.
 */
class AdminSession(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    /** Panel erişimi açık mı. Değiştiğinde bağlı Composable'lar yeniden çizilir. */
    var isUnlocked by mutableStateOf(prefs.getBoolean(KEY_UNLOCKED, false))
        private set

    fun unlock() {
        if (isUnlocked) return
        prefs.edit { putBoolean(KEY_UNLOCKED, true) }
        isUnlocked = true
    }

    fun lock() {
        if (!isUnlocked) return
        prefs.edit { putBoolean(KEY_UNLOCKED, false) }
        isUnlocked = false
    }

    companion object {
        /** Araç belgesinden ayrı dosya; araç belgesine hiç dokunmaz. */
        const val PREFS_FILE = "motocross_admin_v1"
        private const val KEY_UNLOCKED = "unlocked"

        /** Gizli açma hareketi: kaç dokunuş, ne kadar süre içinde. */
        const val TAP_TARGET = 7
        const val TAP_WINDOW_MS = 6_000L

        /** Kaçıncı dokunuştan sonra sayaç görünür ve titreşim verilir. */
        const val TAP_FEEDBACK_AFTER = 3
    }
}

/** Kilit nesnesini hatırla; aynı uygulama bağlamı için tek örnek yeter. */
@Composable
fun rememberAdminSession(): AdminSession {
    val context = LocalContext.current
    return remember(context) { AdminSession(context) }
}
