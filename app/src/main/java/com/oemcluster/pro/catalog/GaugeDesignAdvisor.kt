package com.oemcluster.pro.catalog

import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Danışman notunun aciliyeti; atölye satırı buna göre renklenir. */
enum class GaugeAdvisorSeverity { INFO, WARNING, CRITICAL }

/**
 * Tasarım danışmanının tek bir bulgusu.
 *
 * Metin iki dilde taşınır: atölye Türkçe'de [messageTr], diğer sekiz dilde
 * [messageEn] gösterir. Çeviri borcu burada bilinçli olarak tek yerde toplanır;
 * yeni bir dil eklendiğinde danışman sessizleşmez.
 */
data class GaugeAdvisorNote(
    val severity: GaugeAdvisorSeverity,
    val messageTr: String,
    val messageEn: String
)

/**
 * Tasarımın **okunabilirliğini ve bütünlüğünü** denetleyen saf danışman.
 *
 * Renderer'a hiçbir şey yazmaz; yalnızca [CustomGaugeConfig] okur. Kurallar
 * "güzel görünüyor mu" değil, "gösterge olarak çalışıyor mu" sorusuna bakar:
 * redline maksimumun üstünde olamaz, gövde kapalıyken veri kartı yoksa ekran
 * boş kalır, iğne ile bant aynı renkteyse iğne kaybolur, kontrast düşükse
 * rakam okunmaz. Her kural tek bir gerçek hatayı yakalar; üslup tercihi
 * yargılamaz.
 */
object GaugeDesignAdvisor {

    fun analyze(cfg: CustomGaugeConfig): List<GaugeAdvisorNote> {
        val notes = mutableListOf<GaugeAdvisorNote>()
        val detail = cfg.detail

        if (cfg.gaugeMaxRpm <= 0.0 || cfg.gaugeRedlineRpm <= 0.0) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.CRITICAL,
                "Maksimum devir ve redline sıfırdan büyük olmalı.",
                "Maximum RPM and redline must be greater than zero."
            )
        } else if (cfg.gaugeRedlineRpm >= cfg.gaugeMaxRpm) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.CRITICAL,
                "Redline, maksimum devirden yüksek; kırmızı bölge ölçeğin dışında kalıyor.",
                "Redline is at or above maximum RPM; the red zone falls outside the scale."
            )
        } else if (cfg.gaugeRedlineRpm / cfg.gaugeMaxRpm < 0.55) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.WARNING,
                "Redline ölçeğin yarısından erken başlıyor; kullanılabilir devir bandı daralıyor.",
                "Redline starts before half the scale; the usable RPM band is narrow."
            )
        }

        if (cfg.widgets.isEmpty()) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.WARNING,
                "Hiçbir bileşen seçili değil; kadranda yalnızca gövde görünecek.",
                "No component is selected; only the gauge body will be drawn."
            )
        }

        if (!cfg.showGaugeBody && cfg.widgets.none { it in CustomGaugeConfig.DATA_WIDGETS }) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.CRITICAL,
                "Gövde kapalı ve veri kartı yok; ekranda yalnızca başlık kalır.",
                "The body is off and there are no data cards; only the header remains."
            )
        }

        if (cfg.freeformLayout && cfg.widgetLayouts.isEmpty()) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.INFO,
                "Serbest yerleşim açık; bileşenler varsayılan ızgarada duruyor.",
                "Free placement is on; components sit on the default grid."
            )
        }

        val contrast = contrastRatio(cfg.dayPrimaryColorHex, cfg.dayBgColorHex)
        if (contrast < 2.5) {
            val ratio = String.format(Locale.US, "%.1f", contrast)
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.WARNING,
                "Gündüz paletinin kontrastı düşük ($ratio:1); büyük rakamlar zor okunur.",
                "Day palette contrast is low ($ratio:1); large digits are hard to read."
            )
        }

        val nightContrast = contrastRatio(cfg.nightPrimaryColorHex, cfg.nightBgColorHex)
        if (nightContrast < 2.5) {
            val ratio = String.format(Locale.US, "%.1f", nightContrast)
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.WARNING,
                "Gece paletinin kontrastı düşük ($ratio:1); gece sürüşünde rakamlar kaybolur.",
                "Night palette contrast is low ($ratio:1); digits vanish in night riding."
            )
        }

        if (detail.needleColorHex != null && detail.needleColorHex == detail.trackColorHex) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.WARNING,
                "İğne ve devir bandı aynı renkte; iğne bandın içinde kaybolur.",
                "Needle and RPM track share one colour; the needle disappears into the band."
            )
        }

        val atmosphere = detail.glassSheenPercent + detail.vignettePercent +
            detail.scanlinePercent + detail.grainPercent
        if (atmosphere > 220) {
            notes += GaugeAdvisorNote(
                GaugeAdvisorSeverity.WARNING,
                "Atmosfer katmanı çok yoğun (%$atmosphere); cam efektleri rakamların önüne geçiyor.",
                "The atmosphere layer is very heavy ($atmosphere%); glass effects compete with the digits."
            )
        }

        return notes
    }

    /** İki ARGB rengin WCAG bağıl parlaklık oranı; 1:1 ile 21:1 arası. */
    internal fun contrastRatio(first: Long, second: Long): Double {
        val a = relativeLuminance(first)
        val b = relativeLuminance(second)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    private fun relativeLuminance(hex: Long): Double {
        val r = ((hex shr 16) and 0xFF).toInt()
        val g = ((hex shr 8) and 0xFF).toInt()
        val b = (hex and 0xFF).toInt()
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
    }

    private fun linear(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
}
