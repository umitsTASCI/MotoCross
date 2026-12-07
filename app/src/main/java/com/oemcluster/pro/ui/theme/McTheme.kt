package com.oemcluster.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * MotoCross tek tasarım sistemi — "instrument" dili.
 *
 * Kural: ekran dosyalarında (`ui/` altında, bu paket dışında) **hiçbir** renk
 * heksi, dp veya sp literali bulunmaz. `DesignTokenGuardTest` bunu zorlar.
 * Buradaki `Dim.nNN` üyeleri "tam NN dp" demektir; 1 dp'lik ızgara, kadran
 * kromunun hairline hassasiyeti için korunur. Bir rol varsa (başlık yüksekliği,
 * dokunma hedefi, ikon) semantik takma ad kullanılır.
 */
object McTheme {

    // -----------------------------------------------------------------
    // RENK — tek aksan (turuncu), katmanlı koyu nötrler, anlamsal durumlar
    // -----------------------------------------------------------------
    object Colors {
        /** En derin zemin; tam ekran arka planlar. */
        val bg0 = Color(0xFF04060A)

        /** Uygulama zemini. */
        val bg = Color(0xFF06080D)

        /** Panel / kart yüzeyi. */
        val panel = Color(0xFF11161F)

        /** Panel üstünde yükseltilmiş yüzey (satır, giriş alanı). */
        val panel2 = Color(0xFF181E29)

        /** Seçili/aktif yüzey. */
        val panel3 = Color(0xFF202837)

        /** Ayırıcı çizgi, kart kenarı. */
        val border = Color(0xFF273041)

        /** Vurgulu kenar; seçili kart. */
        val borderStrong = Color(0xFF3A465C)

        /** Aksan rengi ve saydam varyantları. */
        val accent = Color(0xFFFF6A00)
        val accentSoft = Color(0x26FF6A00)
        val accentEdge = Color(0x55FF6A00)
        val accentDeep = Color(0xFFB34A00)

        /** Aksan üstünde okunacak metin (WCAG AA: 6.6:1). */
        val onAccent = Color(0xFF0A0A0A)

        // Anlamsal durumlar. Hepsi `panel` üzerinde AA geçer.
        val info = Color(0xFF00E5FF)
        val ok = Color(0xFF00E676)
        val warn = Color(0xFFFFC400)
        val danger = Color(0xFFFF3D2E)
        val dangerSoft = Color(0xFFFF8A80)

        /** Metin katmanları: birincil, ikincil, üçüncül (AA geçer). */
        val text = Color(0xFFF2F5FA)
        val muted = Color(0xFF97A5B9)
        val dim = Color(0xFF74829A)

        /** Grafiklerde kullanılan nötr. */
        val hairline = Color(0x1FFFFFFF)

        // Eski adlar (CcColors çağrı yerleri için). Yeni kod semantik adları kullanır.
        val orange get() = accent
        val cyan get() = info
        val green get() = ok
        val red get() = danger
        val gold get() = warn
        val borderAccent get() = accentEdge
    }

    // -----------------------------------------------------------------
    // TİPOGRAFİ — 12 adım. Ekranlar yalnızca bu adımları kullanır.
    // -----------------------------------------------------------------
    object Type {
        /** 7 sp — monospace okuma etiketleri (SPEED, GEAR, RPM). */
        val micro: TextUnit = 7.sp

        /** 8 sp — mikro başlık, rozet. */
        val tiny: TextUnit = 8.sp

        /** 9 sp — bölüm indeksi, ray numarası. */
        val label: TextUnit = 9.sp

        /** 10 sp — yardımcı metin, chip. */
        val caption: TextUnit = 10.sp

        /** 11 sp — gövde (yoğun arayüz). */
        val body: TextUnit = 11.sp

        /** 12 sp — gövde (okunaklı). */
        val bodyLg: TextUnit = 12.sp

        /** 13 sp — kart başlığı. */
        val title: TextUnit = 13.sp

        /** 15 sp — bölüm başlığı. */
        val titleLg: TextUnit = 15.sp

        /** 17 sp — ekran başlığı. */
        val subtitle: TextUnit = 17.sp

        /** 21 sp — büyük başlık. */
        val headline: TextUnit = 21.sp

        /** 28 sp — vitrin değeri. */
        val display: TextUnit = 28.sp

        /** 40 sp — hero (onboarding, boş durum). */
        val hero: TextUnit = 40.sp

        /** Sayısal okumalar için tek monospace aile. */
        val Mono: FontFamily = FontFamily.Monospace

        val Default: FontFamily = FontFamily.Default

        val bodyWeight = FontWeight.Medium
        val labelWeight = FontWeight.Bold
        val titleWeight = FontWeight.ExtraBold
        val heroWeight = FontWeight.Black
    }

    /** Harf aralığı ölçeği; 12 adımlı tipografiyle birlikte kullanılır. */
    object Tracking {
        val none = 0.sp
        val tight = 0.5.sp
        val snug = 0.8.sp
        val normal = 1.1.sp
        val wide = 1.5.sp
        val wider = 2.0.sp
        val widest = 3.0.sp
    }

    // -----------------------------------------------------------------
    // BOŞLUK — 1 dp ızgara, semantik adlar
    // -----------------------------------------------------------------
    object Space {
        val none = 0.dp
        val hair = 1.dp
        val xxs = 2.dp
        val xs = 3.dp
        val n4 = 4.dp
        val s = 4.dp
        val s5 = 5.dp
        val n5 = 5.dp
        val m = 6.dp
        val n6 = 6.dp
        val m7 = 7.dp
        val n7 = 7.dp
        val base = 8.dp
        val n9 = 9.dp
        val md = 10.dp
        val n10 = 10.dp
        val n11 = 11.dp
        val lg = 12.dp
        val xl = 14.dp
        val xl2 = 16.dp
        val xxl = 18.dp
        val xxl2 = 20.dp
        val xxxl = 24.dp
        val huge = 32.dp
    }

    // -----------------------------------------------------------------
    // BOYUT — bileşen ölçüleri (ızgara: tam dp)
    // -----------------------------------------------------------------
    object Dim {
        val hair = 1.dp
        val n2 = 2.dp
        val n2_5 = 2.5.dp
        val n3 = 3.dp
        val n4 = 4.dp
        val n5 = 5.dp
        val n6 = 6.dp
        val n7 = 7.dp
        val n8 = 8.dp
        val n9 = 9.dp
        val n10 = 10.dp
        val n11 = 11.dp
        val n12 = 12.dp
        val n13 = 13.dp
        val n14 = 14.dp
        val n15 = 15.dp
        val n16 = 16.dp
        val n18 = 18.dp
        val n20 = 20.dp
        val n22 = 22.dp
        val n24 = 24.dp
        val n26 = 26.dp
        val n28 = 28.dp
        val n30 = 30.dp
        val n34 = 34.dp
        val n40 = 40.dp
        val n42 = 42.dp
        val n44 = 44.dp
        val n46 = 46.dp
        val n48 = 48.dp
        val n52 = 52.dp
        val n56 = 56.dp
        val n62 = 62.dp
        val n72 = 72.dp
        val n78 = 78.dp
        val n108 = 108.dp
        val n128 = 128.dp
        val n148 = 148.dp
        val n180 = 180.dp
        val n196 = 196.dp
        val n198 = 198.dp
        val n230 = 230.dp
        val n232 = 232.dp
        val n260 = 260.dp
        val n300 = 300.dp
        val n320 = 320.dp
        val n360 = 360.dp
        val n380 = 380.dp
        val n460 = 460.dp
        val n560 = 560.dp
        val n680 = 680.dp
        val n720 = 720.dp

        /** Ana kabuk başlığı — 64 dp (glove-friendly, tek satır). */
        val header = 64.dp

        /** Eldivenle kullanım için en küçük dokunma hedefi. */
        val touch = 56.dp

        /** Yoğun listelerde izin verilen en küçük hedef. */
        val touchCompact = 48.dp

        /** İkon ölçeği. */
        val iconXs = 12.dp
        val iconS = 14.dp
        val iconM = 16.dp
        val iconL = 20.dp
        val iconXl = 24.dp
        val iconHero = 34.dp

        /** Çizgi kalınlıkları. */
        val stroke = 1.dp
        val strokeThick = 2.dp
        val strokeHeavy = 3.dp

        /** Galeri kartı önizleme yüksekliği. */
        val previewHeight = 148.dp

        /** Galeri ızgarası kart genişliği. */
        val cardMin = 230.dp
    }

    /** Genişlik eşikleri (BoxWithConstraints). */
    object Breakpoint {
        val phone = 580.dp
        val compact = 600.dp
        val tablet = 680.dp
        val wide = 900.dp
    }

    // -----------------------------------------------------------------
    // KÖŞE — tek ölçek
    // -----------------------------------------------------------------
    object Radius {
        val hair = 1.dp
        val xs = 2.dp
        val s = 4.dp
        val m = 6.dp
        val ml = 8.dp
        val n9 = 9.dp
        val n10 = 10.dp
        val n11 = 11.dp
        val l = 10.dp
        val xl = 14.dp
        val xl2 = 16.dp
        val xxl = 18.dp
        val pill = 999.dp
    }

    // -----------------------------------------------------------------
    // HAREKET — süre + eğri; reduced-motion varyantları
    // -----------------------------------------------------------------
    object Motion {
        /** Animasyon kapalı (reduced motion). */
        const val none = 0

        /** Anlık geri bildirim (dokunma). */
        const val fast = 120

        /** Bölüm geçişi. */
        const val base = 220

        /** Panel/katman açılışı. */
        const val slow = 320

        /** Onboarding adımı. */
        const val deliberate = 480

        /** Kademeli giriş aralığı. */
        const val stagger = 40
    }
}

/**
 * Uygulama kök sarmalayıcı. Material renk şeması tasarım sisteminin
 * aksan/zeminiyle beslenir; Material bileşenleri (Button, Switch, TextField)
 * böylece aynı dili konuşur.
 */
@Composable
fun McTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = McTheme.Colors.accent,
            onPrimary = McTheme.Colors.onAccent,
            secondary = McTheme.Colors.info,
            onSecondary = McTheme.Colors.onAccent,
            tertiary = McTheme.Colors.ok,
            background = McTheme.Colors.bg,
            onBackground = McTheme.Colors.text,
            surface = McTheme.Colors.panel,
            onSurface = McTheme.Colors.text,
            surfaceVariant = McTheme.Colors.panel2,
            onSurfaceVariant = McTheme.Colors.muted,
            outline = McTheme.Colors.border,
            error = McTheme.Colors.danger,
            onError = McTheme.Colors.onAccent
        ),
        typography = McTypography
    ) {
        content()
    }
}

/**
 * Material varsayılan tipografisini tasarım sisteminin 12 adımına bağlar.
 * Ekranlar `McTheme.Type` kullanır; bu eşleme yalnızca Material bileşenlerinin
 * (AlertDialog başlığı, Button etiketi) sızıntı yapmaması içindir.
 */
private val McTypography = Typography(
    titleLarge = Typography().titleLarge.copy(
        fontSize = McTheme.Type.subtitle,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = Typography().titleMedium.copy(
        fontSize = McTheme.Type.titleLg,
        fontWeight = FontWeight.Bold
    ),
    bodyLarge = Typography().bodyLarge.copy(fontSize = McTheme.Type.bodyLg),
    bodyMedium = Typography().bodyMedium.copy(fontSize = McTheme.Type.body),
    labelLarge = Typography().labelLarge.copy(
        fontSize = McTheme.Type.bodyLg,
        fontWeight = FontWeight.Bold
    ),
    labelMedium = Typography().labelMedium.copy(fontSize = McTheme.Type.caption)
)
