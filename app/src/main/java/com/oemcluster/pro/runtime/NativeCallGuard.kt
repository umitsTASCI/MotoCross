package com.oemcluster.pro.runtime

/**
 * Native kütüphane yüklenemediğinde JNI çağrılarını yutar.
 *
 * **Neden var?** `liboemcluster_native.so` cihazda açılamazsa (eksik bağımlılık,
 * ABI uyuşmazlığı, bozuk `DT_NEEDED`) JNI metotları çözülemez ve her çağrı
 * `UnsatisfiedLinkError` ile uygulamayı çökertir. Guard, kütüphane yokken
 * çağrıyı hiç yapmaz ve çağırana nötr bir varsayılan döner; uygulama v5.10.0
 * davranışında kalır (çökme yok, panelde `rust_available=0`).
 *
 * `isLibraryLoaded` yalnız `System.loadLibrary("oemcluster_native")` başarılı
 * olduğunda true olur. JVM birim testlerinde kütüphane yoktur; guard bu yüzden
 * Android olmadan da test edilebilir (`NativeLibraryGuardTest`).
 */
object NativeCallGuard {

    @Volatile
    var isLibraryLoaded: Boolean = false

    inline fun <T> call(default: T, block: () -> T): T {
        if (!isLibraryLoaded) return default
        return try {
            block()
        } catch (_: UnsatisfiedLinkError) {
            default
        }
    }
}
