package com.oemcluster.pro.cockpit

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.R

/**
 * M3 TFT cockpit design tokens (ADR: spec §3.2 + §5).
 *
 * Industrial motorcycle-TFT language: sharp corners, segmented bars,
 * tabular numerals. Day palette stays readable in sunlight (light
 * silver ground, near-black ink); night palette is near-black ground
 * with white/amber/cyan accents. All interactive targets ≥ 56 dp.
 */
object CockpitTokens {

    data class Palette(
        val bg: Color,
        val panel: Color,
        val ink: Color,
        val dimInk: Color,
        val accent: Color,
        val amber: Color,
        val red: Color,
        val green: Color,
        val cyan: Color,
        val line: Color,
    )

    val Day = Palette(
        bg = Color(0xFFE8ECEF),
        panel = Color(0xFFD6DCE2),
        ink = Color(0xFF14181D),
        dimInk = Color(0xFF4A5560),
        accent = Color(0xFFB45309),
        amber = Color(0xFFB45309),
        red = Color(0xFFB91C1C),
        green = Color(0xFF15803D),
        cyan = Color(0xFF0E7490),
        line = Color(0xFF3A444E),
    )

    val Night = Palette(
        bg = Color(0xFF05070A),
        panel = Color(0xFF0D1117),
        ink = Color(0xFFF2F5F7),
        dimInk = Color(0xFF8A94A0),
        accent = Color(0xFFF59E0B),
        amber = Color(0xFFF59E0B),
        red = Color(0xFFEF4444),
        green = Color(0xFF34D399),
        cyan = Color(0xFF22D3EE),
        line = Color(0xFF2A323C),
    )

    @Composable
    fun palette(): Palette = scheme().toPalette()

    @Composable
    fun scheme(): TftColorScheme = tftScheme(isSystemInDarkTheme())

    val BarlowCondensed = FontFamily(
        Font(R.font.barlow_condensed_regular, FontWeight.Normal),
        Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
        Font(R.font.barlow_condensed_bold, FontWeight.Bold),
        Font(R.font.barlow_condensed_bold_italic, FontWeight.Bold, FontStyle.Italic),
    )

    val PlexSans = FontFamily(
        Font(R.font.plexsans_regular, FontWeight.Normal),
        Font(R.font.plexsans_medium, FontWeight.Medium),
        Font(R.font.plexsans_semibold, FontWeight.SemiBold),
        Font(R.font.plexsans_bold, FontWeight.Bold),
    )

    val PlexMono = FontFamily(
        Font(R.font.plexmono_regular, FontWeight.Normal),
        Font(R.font.plexmono_medium, FontWeight.Medium),
        Font(R.font.plexmono_semibold, FontWeight.SemiBold),
    )

    // Tabular figures for every numeric readout.
    private val tnum = "tnum"

    val speedHero = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Italic,
        fontSize = 84.sp,
        color = Color.Unspecified,
    )

    val navDistance = TextStyle(
        fontFamily = PlexMono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        fontFeatureSettings = tnum,
    )

    val navManeuver = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        letterSpacing = 1.sp,
    )

    val sideValue = TextStyle(
        fontFamily = PlexMono,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        fontFeatureSettings = tnum,
    )

    val sideLabel = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 1.5.sp,
    )

    val monoMicro = TextStyle(
        fontFamily = PlexMono,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 1.sp,
        fontFeatureSettings = tnum,
    )

    val phaseStatus = TextStyle(
        fontFamily = PlexMono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 1.2.sp,
        fontFeatureSettings = tnum,
    )

    val railLabel = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 1.sp,
    )

    val stripLabel = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        letterSpacing = 2.sp,
    )

    val body = TextStyle(
        fontFamily = PlexSans,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    )

    val minTouchTarget = 56.dp
    val railExpandedWidth = 108.dp
    val railCollapsedWidth = 26.dp
    val screenPadding = 16.dp
    val sharpCorner = 4.dp
    val stripHeight = 54.dp
}
