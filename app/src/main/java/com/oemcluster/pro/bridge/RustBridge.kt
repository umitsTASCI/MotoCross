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

    private fun safeLogI(msg: String) {
        runCatching { Log.i(TAG, msg) }
    }

    private fun safeLogW(msg: String, error: Throwable) {
        runCatching { Log.w(TAG, msg, error) }
    }

    val available: Boolean = try {
        System.loadLibrary("motocross_jni")
        safeLogI(nativeHealthCheck())
        true
    } catch (error: UnsatisfiedLinkError) {
        safeLogW("motocross_jni bulunamadı; Rust yüzeyi devre dışı", error)
        false
    } catch (error: Throwable) {
        safeLogW("motocross_jni yüklenemedi; Rust yüzeyi devre dışı", error)
        false
    }

    @Volatile
    private var wgpuDynamicLinked: Boolean = true

    @Volatile
    private var sweepLinked: Boolean = true

    /** FFI sağlık testi; dönüşü log'a yazılır. */
    external fun nativeHealthCheck(): String

    external fun nativeSurfaceCreated(surface: Surface)

    external fun nativeSurfaceChanged(width: Int, height: Int)

    external fun nativeSurfaceDestroyed()

    external fun nativeTriggerIgnitionSweep(): Int

    external fun nativeWarmUp(): Int

    external fun nativeIsReady(): Boolean

    external fun nativeSetGaugeSkin(skinId: String, subMode: Int): Int

    external fun nativePushTelemetry(
        speedKmh: Float,
        rpm: Float,
        gear: Int,
        leanDeg: Float,
        coolantC: Float,
        fuelRatio: Float,
    ): Int

    fun tryWarmUp(): Boolean {
        if (!available || !wgpuDynamicLinked) return false
        return try {
            nativeWarmUp() == 0
        } catch (_: UnsatisfiedLinkError) {
            wgpuDynamicLinked = false
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun isWgpuDynamicReady(): Boolean {
        if (!available || !wgpuDynamicLinked) return false
        return try {
            nativeIsReady()
        } catch (_: UnsatisfiedLinkError) {
            wgpuDynamicLinked = false
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun trySetGaugeSkin(skinId: String, subMode: Int): Boolean {
        if (!available || !wgpuDynamicLinked) return false
        return try {
            nativeSetGaugeSkin(skinId, subMode) == 0
        } catch (_: UnsatisfiedLinkError) {
            wgpuDynamicLinked = false
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun tryPushTelemetry(
        speedKmh: Float,
        rpm: Float,
        gear: Int,
        leanDeg: Float,
        coolantC: Float,
        fuelRatio: Float,
    ): Boolean {
        if (!available || !wgpuDynamicLinked) return false
        return try {
            nativePushTelemetry(speedKmh, rpm, gear, leanDeg, coolantC, fuelRatio) == 0
        } catch (_: UnsatisfiedLinkError) {
            wgpuDynamicLinked = false
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun tryTriggerIgnitionSweep(): Boolean {
        if (!available || !sweepLinked) return false
        return try {
            nativeTriggerIgnitionSweep() == 0
        } catch (_: UnsatisfiedLinkError) {
            sweepLinked = false
            false
        } catch (_: Throwable) {
            false
        }
    }
}
