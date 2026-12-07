package com.oemcluster.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * MotoCross tek tasarım sistemi. Tüm renk, yazı, boşluk, köşe yuvarlatma ve
 * hareket değerleri ControlCenterScreen.kt'deki mevcut kullanımdan türetilmiştir;
 * görsel kimlik (CcColors değerleri) birebir aynı kalır.
 */
object McTheme {
    object Colors {
        val bg = Color(0xFF06080D)
        val panel = Color(0xFF11161F)
        val panel2 = Color(0xFF181E29)
        val panel3 = Color(0xFF202837)
        val border = Color(0xFF273041)
        val borderAccent = Color(0x55FF6A00)
        val orange = Color(0xFFFF6A00)
        val orangeSoft = Color(0x26FF6A00)
        val cyan = Color(0xFF00E5FF)
        val green = Color(0xFF00E676)
        val red = Color(0xFFFF3D2E)
        val gold = Color(0xFFFFC400)
        val text = Color(0xFFF2F5FA)
        val muted = Color(0xFF97A5B9)
    }

    object Type {
        // ControlCenterScreen.kt'te gerçekten kullanılan boyutlardan türetildi.
        // Sayısal değerler FontFamily.Monospace ile birlikte kullanılır.
        val caption = 7.sp      // okuma etiketleri (SPEED, GEAR, RPM, BATTERY...)
        val navHeader = 7.5f.sp // "NAVIGATION" başlığı, aktif motosiklet etiketi
        val detail = 8.sp       // gürültü detayı / sekme açıklaması
        val index = 9.sp        // nav ray ve şerit monospace indeksi
        val buttonCompact = 10.5f.sp // başlık kapatma düğmesi (dar ekran)
        val button = 11.5f.sp   // başlık kapatma düğmesi / şerit etiketi
        val section = 12.sp     // nav ray etiketi, aktif motosiklet modeli
        val display = 17.sp     // başlık başlığı, okuma değeri
    }

    object Space {
        val xxs = 2.dp
        val xs = 3.dp
        val s = 4.dp
        val m = 6.dp
        val base = 8.dp
        val md = 10.dp
        val lg = 12.dp
        val xl = 14.dp
        val xxl = 18.dp
    }

    object Radius {
        val hair = 1.dp
        val s = 4.dp
        val m = 8.dp
        val ml = 9.dp
        val l = 10.dp
        val xl = 14.dp
    }

    object Motion {
        val fast = 160 // ms
        val base = 220 // ms
        val slow = 320 // ms
    }
}

/**
 * Uygulama kök sarmalayıcı. MainActivity'deki mevcut
 * `MaterialTheme(colorScheme = darkColorScheme(primary=0xFFFF6A00, secondary=0xFF00E5FF,
 * background=0xFF000000, surface=0xFF10141C))` değerlerinin aynısını kullanır;
 * içeriği değiştirmez.
 */
@Composable
fun McTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFF6A00),
            secondary = Color(0xFF00E5FF),
            background = Color(0xFF000000),
            surface = Color(0xFF10141C)
        )
    ) {
        content()
    }
}
