package com.oemcluster.pro.cockpit

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle

/** Resmi tema kimlikleri (kalıcı anahtar [key] değişmez). */
enum class TftThemeId(val key: String, val label: String) {
    NIGHT("night", "GECE KOKPİT"),
    OLED("oled", "OLED SİYAH"),
    DAYLIGHT("day", "GÜNDÜZ TFT"),
    NIGHT_VISION("nightvision", "GECE GÖRÜŞÜ"),
    DEUTERANOPIA("cb_deutan", "RENK KÖRÜ · DEUTERAN"),
    PROTANOPIA("cb_protan", "RENK KÖRÜ · PROTAN"),
    TRITANOPIA("cb_tritan", "RENK KÖRÜ · TRİTAN");

    companion object {
        fun fromKey(key: String?): TftThemeId? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Endüstriyel TFT renk şeması. Tek gerçek kaynak; [CockpitTokens.Palette]
 * eski ekranlar için bu şemadan türetilir ([toPalette]).
 *
 * `red` = redline/tehlike, `amber` = uyarı, `green` = delta/iyi, `cyan` = bilgi.
 */
@Immutable
data class TftColorScheme(
    val id: TftThemeId,
    val isDark: Boolean,
    val bg: Color,
    val panel: Color,
    val panelRaised: Color,
    val ink: Color,
    val dimInk: Color,
    val accent: Color,
    val amber: Color,
    val red: Color,
    val green: Color,
    val cyan: Color,
    val line: Color,
) {
    fun toPalette() = CockpitTokens.Palette(
        bg = bg, panel = panel, ink = ink, dimInk = dimInk, accent = accent,
        amber = amber, red = red, green = green, cyan = cyan, line = line,
    )

    companion object {
        val Night = TftColorScheme(
            id = TftThemeId.NIGHT, isDark = true,
            bg = Color(0xFF07090C), panel = Color(0xFF0C1016), panelRaised = Color(0xFF141B24),
            ink = Color(0xFFF4F7FA), dimInk = Color(0xFF8C97A6),
            accent = Color(0xFFFFB020), amber = Color(0xFFFFB020), red = Color(0xFFFF2A3C),
            green = Color(0xFF16E07B), cyan = Color(0xFF00D4FF), line = Color(0xFF1F2833),
        )

        val Oled = Night.copy(
            id = TftThemeId.OLED,
            bg = Color(0xFF000000), panel = Color(0xFF07090C), panelRaised = Color(0xFF10141A),
        )

        val Daylight = TftColorScheme(
            id = TftThemeId.DAYLIGHT, isDark = false,
            bg = Color(0xFFE9EEF2), panel = Color(0xFFDCE2E8), panelRaised = Color(0xFFCED6DF),
            ink = Color(0xFF0D1117), dimInk = Color(0xFF414C57),
            accent = Color(0xFF9A5B00), amber = Color(0xFF9A5B00), red = Color(0xFFB3121F),
            green = Color(0xFF0F7A3D), cyan = Color(0xFF0A6E8A), line = Color(0xFF9BA7B4),
        )

        val NightVision = TftColorScheme(
            id = TftThemeId.NIGHT_VISION, isDark = true,
            bg = Color(0xFF050202), panel = Color(0xFF0C0505), panelRaised = Color(0xFF160A09),
            ink = Color(0xFFFF8A78), dimInk = Color(0xFFC85F4E),
            accent = Color(0xFFFF9A1F), amber = Color(0xFFFF9A1F), red = Color(0xFFFF4B3E),
            green = Color(0xFFFFC857), cyan = Color(0xFFFF8A5C), line = Color(0xFF4A1E18),
        )

        // Deuteran/Protan: kırmızı-yeşil eksenini kullanmaz; mavi-sarı + parlaklık ayrımı.
        val Deuteranopia = Night.copy(
            id = TftThemeId.DEUTERANOPIA,
            accent = Color(0xFFF0E442), amber = Color(0xFFF0E442), red = Color(0xFFFF8A1F),
            green = Color(0xFF4DA3FF), cyan = Color(0xFF8FD8FF),
        )

        val Protanopia = Night.copy(
            id = TftThemeId.PROTANOPIA,
            accent = Color(0xFFF0E442), amber = Color(0xFFF0E442), red = Color(0xFFFFA64D),
            green = Color(0xFF3D8BFF), cyan = Color(0xFFA8E4FF),
        )

        // Tritan: mavi-yeşil ve sarı-mor karışır; kırmızı/pembe + yeşil/beyazımsı mavi.
        val Tritanopia = Night.copy(
            id = TftThemeId.TRITANOPIA,
            accent = Color(0xFFFF8AD8), amber = Color(0xFFFF8AD8), red = Color(0xFFFF2A3C),
            green = Color(0xFF7CFF4D), cyan = Color(0xFFD6F0FF),
        )

        val All: List<TftColorScheme> = listOf(
            Night, Oled, Daylight, NightVision, Deuteranopia, Protanopia, Tritanopia,
        )

        fun of(id: TftThemeId): TftColorScheme = All.first { it.id == id }

        /** Otomatik gün/gece için varsayılan seçim. */
        fun auto(systemDark: Boolean): TftColorScheme = if (systemDark) Night else Daylight
    }
}

/** WCAG 2.x kontrast oranı (1.0..21.0). */
fun tftContrast(a: Color, b: Color): Float {
    val l1 = a.luminance()
    val l2 = b.luminance()
    val hi = maxOf(l1, l2)
    val lo = minOf(l1, l2)
    return (hi + 0.05f) / (lo + 0.05f)
}

/** Kalıcı tema tercihi; varsayılan minimalist koyu kokpit ([TftThemeId.NIGHT]). */
class TftThemePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("cockpit_v7", Context.MODE_PRIVATE)

    var themeId: TftThemeId
        get() = TftThemeId.fromKey(prefs.getString(KEY_THEME, null)) ?: TftThemeId.NIGHT
        set(v) = prefs.edit().putString(KEY_THEME, v.key).apply()

    fun toggleLightDark(): TftThemeId {
        val next = if (themeId == TftThemeId.DAYLIGHT) TftThemeId.NIGHT else TftThemeId.DAYLIGHT
        themeId = next
        return next
    }

    private companion object {
        const val KEY_THEME = "theme_id"
    }
}

/** null ise minimalist koyu kokpit ([TftColorScheme.Night]) varsayılır. */
val LocalTftColorScheme = compositionLocalOf<TftColorScheme?> { null }

/** Tüm canlı sayılar için tabular rakam (`tnum`) zorunluluğu. */
fun TextStyle.live(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun tftScheme(@Suppress("UNUSED_PARAMETER") systemDark: Boolean): TftColorScheme =
    LocalTftColorScheme.current ?: TftColorScheme.Night
