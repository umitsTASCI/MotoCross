package com.oemcluster.pro.renderer

import kotlin.math.PI
import kotlin.math.sin

/**
 * Debriyaj çekiliyken vites rakamı yerine gösterilen kısa çizgi.
 * Gerçek kümelerde kavrama açıkken seçili vites kesin değildir; rakam gizlenir.
 */
internal const val GEAR_CLUTCH_BLANK = "–"

/** Debriyaj çekiliyken rakamın soluklaşma oranı; pod/rozet geometrisi değişmez. */
internal const val GEAR_CLUTCH_BLANK_ALPHA = 0.42f

/**
 * Göstergede yazılacak vites metni.
 *
 * - Boş (N) her zaman "N" kalır; debriyajın burada etkisi yoktur.
 * - Vites takılıyken debriyaj çekiliyse rakam yerine [GEAR_CLUTCH_BLANK] döner.
 * - Aksi halde vites numarası yazılır.
 */
internal fun gearDisplayText(gear: Int, isNeutral: Boolean, isClutchPulled: Boolean): String = when {
    isNeutral || gear <= 0 -> "N"
    isClutchPulled -> GEAR_CLUTCH_BLANK
    else -> gear.toString()
}

/**
 * Vites değişimi sırasında rakamın oturma pop'u. `progress` 0 → 1 ilerlerken
 * rakam en fazla %6 büyür ve 1.0'da tam boyutuna döner; pod geometrisine dokunmaz.
 */
internal fun gearShiftPopScale(progress: Float): Float {
    val settled = progress.coerceIn(0f, 1f)
    return 1f + 0.06f * sin(settled * PI).toFloat()
}
