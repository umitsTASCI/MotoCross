package com.oemcluster.pro.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * WCAG 2.1 bağıl parlaklık ve kontrast oranı. Testler ([McContrastTest]) tüm
 * metin/zemin çiftlerini AA eşiğinde doğrular; ekranlar bu yardımcıyı runtime'da
 * kullanmaz, yalnızca tasarım sistemi sözleşmesini kanıtlar.
 */
object McContrast {

    /** AA: normal metin. */
    const val AA_TEXT = 4.5

    /** AA: büyük metin (>= 18.66 px bold veya >= 24 px). */
    const val AA_LARGE = 3.0

    /** AAA: normal metin. */
    const val AAA_TEXT = 7.0

    /** sRGB kanalını doğrusal ışığa çevirir (WCAG 2.1, 8.1.1). */
    fun linearize(channel: Float): Double {
        val c = channel.coerceIn(0f, 1f).toDouble()
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    /** Bağıl parlaklık (0 = siyah, 1 = beyaz). */
    fun luminance(color: Color): Double =
        0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)

    /** İki rengin kontrast oranı; 1..21 arası. */
    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Normal metin için AA. */
    fun passesAA(fg: Color, bg: Color): Boolean = ratio(fg, bg) >= AA_TEXT

    /** Büyük metin / ikon için AA. */
    fun passesAALarge(fg: Color, bg: Color): Boolean = ratio(fg, bg) >= AA_LARGE
}

/**
 * Hareket token'ları: süreler [McTheme.Motion] içinde, eğriler burada.
 *
 * [reduced] sistemde "animasyonları kaldır" ayarı açıkken true olur
 * (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`). Ekranlar süre seçerken
 * [duration] kullanır: reduced modda her süre 0 döner, böylece geçişler anlık
 * olur ama düzen değişmez.
 */
object McEasing {
    val standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val decelerate: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    val accelerate: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val linearOutSlowIn: Easing = LinearOutSlowInEasing
}

/**
 * Azaltılmış hareket durumu. Varsayılan false; `MainActivity` sistem ayarını
 * okuyup sağlar. Testler doğrudan `McReducedMotionProvider` ile besler.
 */
val LocalReducedMotion = compositionLocalOf { false }

/** Azaltılmış hareket açık mı? */
val reducedMotion: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalReducedMotion.current

/**
 * Süre seçici: azaltılmış harekette 0, aksi hâlde verilen token.
 * `animate*AsState`/`tween` çağrılarında kullanılır.
 */
fun motionDuration(millis: Int, reduced: Boolean = false): Int = if (reduced) 0 else millis
