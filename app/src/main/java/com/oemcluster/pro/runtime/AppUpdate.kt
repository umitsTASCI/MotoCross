package com.oemcluster.pro.runtime

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/**
 * MotoCross güncelleme kanalı.
 *
 * Uygulamanın kendisi ağa çıkmaz (`INTERNET` izni yoktur): burada yalnızca
 * kullanıcıyı resmî sürüm sayfasına yönlendiren bir niyet (Intent) açılır.
 * İndirmeyi ve kurulumu tarayıcı + Android paket yükleyici yapar; aynı
 * uygulama kimliği (`com.oemcluster.pro`) üzerine kurulduğu için Android
 * ayarları, garajı, sayaçları ve rekorları korur.
 */
object AppUpdate {

    /** Resmî sürüm sayfası: her zaman en yeni yayınlanmış APK. */
    const val RELEASES_URL = "https://github.com/umitsTASCI/MotoCross/releases/latest"

    /** Sürüm sayfasını açar; cihazda tarayıcı yoksa false döner. */
    fun openLatestRelease(context: Context): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, RELEASES_URL.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
