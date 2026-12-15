package com.oemcluster.pro.bridge

import android.util.Log
import android.view.Surface

/**
 * v7 hibrit köprüsü: Compose kabuğu burada, tüm ağır iş Rust tarafında.
 *
 * `object` başlatması `loadLibrary` sonucunu bir kez loglar; kitaplık APK'da
 * yoksa (ör. yalnızca JVM testleri) köprü devre dışı kalır ve hiçbir çağrı
 * yapılmadan uygulama eski akışla açılır. Thread kuralı: surface çağrıları
 * ana thread'den gelir; Rust tarafı bunları senkron işler, UI thread'ini
 * kilitleyen uzun çağrı yoktur (ilk kare raster'ı tek seferliktir).
 */
object RustBridge {
    private const val TAG = "MotoCrossRust"

    val available: Boolean = try {
        System.loadLibrary("motocross_jni")
        Log.i(TAG, nativeHealthCheck())
        true
    } catch (error: UnsatisfiedLinkError) {
        Log.w(TAG, "motocross_jni bulunamadı; Rust yüzeyi devre dışı", error)
        false
    } catch (error: Throwable) {
        Log.w(TAG, "motocross_jni yüklenemedi; Rust yüzeyi devre dışı", error)
        false
    }

    /** FFI sağlık testi; dönüşü log'a yazılır. */
    external fun nativeHealthCheck(): String

    external fun nativeSurfaceCreated(surface: Surface)

    external fun nativeSurfaceChanged(width: Int, height: Int)

    external fun nativeSurfaceDestroyed()
}
