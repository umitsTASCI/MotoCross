package com.oemcluster.pro.bridge

import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge

/**
 * Kokpitin Rust motoruyla konuştuğu tek, temiz arayüz. Ekranlar doğrudan
 * JNI sınıflarını çağırmaz; test ve önizleme için [PreviewMotoCrossBridge]
 * kullanılır.
 */
interface MotoCrossBridge {
    /** `motocross_jni` yüklendi ve wgpu yüzeyi kullanılabilir mi. */
    val rustAvailable: Boolean

    /** Üst devir şeridi/kadran tam süpürme (ignition sweep). */
    fun triggerIgnitionSweep()
}

/** Gerçek köprü. Süpürme şimdilik v6 hattındaki çağrıyı kullanır. */
object RustMotoCrossBridge : MotoCrossBridge {
    override val rustAvailable: Boolean get() = RustBridge.available

    override fun triggerIgnitionSweep() {
        // TODO(rust-ffi): RustBridge.nativeTriggerIgnitionSweep() — wgpu kadranı için ayrı uç
        // (bkz. docs/ffi-frontend-requests.md §1). Şimdilik v6 telemetri hattı.
        NativeTelemetryEngineBridge.triggerIgnitionSweep(System.nanoTime())
    }
}

/** Önizleme ve JVM testleri için izole adaptör. */
class PreviewMotoCrossBridge(override val rustAvailable: Boolean = false) : MotoCrossBridge {
    var sweeps: Int = 0
        private set

    override fun triggerIgnitionSweep() {
        sweeps++
    }
}
