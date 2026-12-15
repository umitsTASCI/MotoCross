package com.oemcluster.pro.cockpit

import android.util.Log

/**
 * MOTOR ekranı hesap köprüsü: dişli/lastik what-if matematiği Rust
 * `motocross_jni::what_if` içinde yaşar (formüller
 * `BikeMechanicalProfile.theoreticalSpeedKmh` ile aynı).
 */
object EngineCalc {
    private const val TAG = "MotoCrossEngine"

    val available: Boolean = try {
        System.loadLibrary("motocross_jni")
        true
    } catch (error: Throwable) {
        Log.w(TAG, "motocross_jni yüklenemedi; hesap köprüsü yok", error)
        false
    }

    data class WhatIfResult(
        val gearCount: Int,
        val speedsKmh: List<Double>,
        val topSpeedKmh: Double,
        val topSpeedDeltaPct: Double,
        val torqueDeltaPct: Double,
        val cruise100Rpm: Int,
        val cruise120Rpm: Int,
        val chainLinksDelta: Double,
    )

    external fun nativeWhatIf(
        front: Int,
        rear: Int,
        primary: Double,
        redline: Double,
        gearRatios: DoubleArray,
        tireWidthMm: Double,
        tireAspect: Double,
        rimInch: Double,
        squish: Double,
        stockFront: Int,
        stockRear: Int,
    ): DoubleArray

    fun compute(
        front: Int,
        rear: Int,
        primary: Double,
        redline: Double,
        gearRatios: List<Double>,
        tireWidthMm: Double,
        tireAspect: Double,
        rimInch: Double,
        squish: Double,
        stockFront: Int,
        stockRear: Int,
    ): WhatIfResult? {
        if (!available) return null
        val packed = runCatching {
            nativeWhatIf(
                front, rear, primary, redline,
                gearRatios.toDoubleArray(),
                tireWidthMm, tireAspect, rimInch, squish,
                stockFront, stockRear
            )
        }.getOrElse { error ->
            Log.w(TAG, "what-if hesap hatası", error)
            return null
        }
        if (packed.size < 16) return null
        val gearCount = packed[0].toInt().coerceIn(0, 8)
        if (gearCount <= 0) return null
        return WhatIfResult(
            gearCount = gearCount,
            speedsKmh = (0 until gearCount).map { packed[1 + it] },
            topSpeedKmh = packed[9],
            topSpeedDeltaPct = packed[10],
            torqueDeltaPct = packed[11],
            cruise100Rpm = packed[12].toInt(),
            cruise120Rpm = packed[13].toInt(),
            chainLinksDelta = packed[14],
        )
    }
}
