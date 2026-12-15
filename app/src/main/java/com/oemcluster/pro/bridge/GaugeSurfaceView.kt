package com.oemcluster.pro.bridge

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView

/**
 * Rust `wgpu` sunucusunun yaşadığı `SurfaceView`.
 *
 * Yaşam döngüsü doğrudan [RustBridge] JNI girişlerine bağlanır; bu sınıf
 * bilinçli olarak incedir — çizim, boyutlandırma ve kare zamanlaması
 * tamamen Rust tarafındadır. Köprü yoksa (kütüphane yüklenemezse) görünüm
 * boş kalır ve uygulama etkilenmez.
 */
class GaugeSurfaceView(context: Context) : SurfaceView(context) {
    init {
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                if (RustBridge.available) {
                    RustBridge.nativeSurfaceCreated(holder.surface)
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (RustBridge.available) {
                    RustBridge.nativeSurfaceChanged(width, height)
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                if (RustBridge.available) {
                    RustBridge.nativeSurfaceDestroyed()
                }
            }
        })
    }
}
