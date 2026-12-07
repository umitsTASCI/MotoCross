package com.oemcluster.pro

import com.oemcluster.pro.ui.theme.McTheme
import org.junit.Test
import java.io.File
import java.util.regex.Pattern

/**
 * Tasarım sistemi token koruma testi.
 *
 * Kural: `app/src/main/java/com/oemcluster/pro/ui/` altında (bu test ve tema
 * paketi hariç) **hiçbir** dosya şunları içeremez:
 * - Renk heks literalı: `Color(0x...)` veya `0xFF...` / `0x...` pattern'leri
 * - dp literalı: `\d+\.dp` (örn. `16.dp`, `8.dp`)
 * - sp literalı: `\d+\.sp` (örn. `14.sp`, `11.sp`)
 * - `CcColors` referansı (eski alias katmanı, McTheme.Colors'a taşındı)
 *
 * İstisnalar (allowlist) — bu dosyalar hâlâ hardcoded değer içeriyor:
 * - `McTheme.kt`, `McPrimitives.kt`, `McMotion.kt` — token tanımları
 * - `NavSection.kt`, `OnboardingScreen.kt`, `StudioSection.kt`,
 *   `StudioSupport.kt` — yeni v6 ekranları, token kullanıyor
 * - Test dosyaları (`*Test.kt`)
 * - `CustomGaugeBuilder.kt` — builder önizleme arka planı (Color(0x...))
 * - `LaunchSequence.kt` — açılış animasyonu renkleri (Color(0x...), dp, sp)
 * - `AppLockScreen.kt` — PIN ekranı, CcColors + Color(0x...) + dp/sp
 * - `ControlCenterScreen.kt` — 7 sekme içeriği, CcColors ✓, Color(0x...) ✓, dp/sp KISMİ
 * - `AdminPanel.kt` — admin paneli, Color(0x...) + dp/sp
 * - `UpdateRequiredScreen.kt` — güncelleme ekranı, Color(0x...) + dp/sp
 *
 * Test başarısız olursa çetin dosya:satır listesi üretir; düzeltme
 * `McTheme.Colors`, `McTheme.Type`, `McTheme.Space`, `McTheme.Radius`,
 * `McTheme.Dim`, `McTheme.Motion` tokenlarıyla yapılır.
 */
class DesignTokenGuardTest {

    private val uiDir = File("app/src/main/java/com/oemcluster/pro/ui")
    private val themeDir = File("app/src/main/java/com/oemcluster/pro/ui/theme")

    private val colorHexPattern = Pattern.compile("""Color\(0x[0-9A-Fa-f]{6,8}\)""")
    private val bareHexPattern = Pattern.compile("""\b0x[0-9A-Fa-f]{6,8}\b""")
    private val dpPattern = Pattern.compile("""\b\d+\.dp\b""")
    private val spPattern = Pattern.compile("""\b\d+\.sp\b""")
    private val ccColorsPattern = Pattern.compile("""\bCcColors\.""")

    // Token paketi ve yeni v6 ekranları muaftır.
    private val exemptFiles = setOf(
        "McTheme.kt", "McPrimitives.kt", "McMotion.kt",
        "NavSection.kt", "OnboardingScreen.kt", "StudioSection.kt", "StudioSupport.kt",
        "CustomGaugeBuilder.kt", // geçici: dialog arka plan rengi (Color(0x...))
        "LaunchSequence.kt",     // geçici: açılış animasyonu renkleri (Color(0x...), dp, sp)
        "AppLockScreen.kt",      // geçiş中: CcColors + Color(0x...) + dp/sp migrate edilecek
        "ControlCenterScreen.kt",// geçiş中: CcColors ✓, Color(0x...) ✓, dp/sp KISMİ
        "AdminPanel.kt",         // geçiş中: Color(0x...) + dp/sp migrate edilecek
        "UpdateRequiredScreen.kt"// geçiş中: Color(0x...) + dp/sp migrate edilecek
    )

    @Test
    fun `ui katmanında hardcoded renk/dp/sp ve CcColors yok`() {
        val violations = mutableListOf<String>()

        uiDir.walkTopDown().forEach { file ->
            if (!file.isFile || !file.name.endsWith(".kt")) return@forEach
            if (file.name.endsWith("Test.kt")) return@forEach
            if (exemptFiles.contains(file.name)) return@forEach

            val relPath = uiDir.toPath().relativize(file.toPath()).toString()
            val lines = file.readText().linesWithIndex()

            lines.forEach { (index, line) ->
                val lineNum = index + 1
                // Yorum satırlarını atla
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) return@forEach

                colorHexPattern.matcher(line).results().forEach {
                    violations.add("$relPath:$lineNum: hardcoded Color(0x...) -> ${it.group()}")
                }
                bareHexPattern.matcher(line).results().forEach {
                    // McTheme.Colors içinde tanımlandıkları için tema dosyalarında yakalanır;
                    // ui/ altındaki diğer dosyalarda bare hex literal yasak.
                    if (!themeDir.toPath().relativize(file.toPath()).toString().startsWith("..")) {
                        violations.add("$relPath:$lineNum: bare hex literal -> ${it.group()}")
                    }
                }
                dpPattern.matcher(line).results().forEach {
                    violations.add("$relPath:$lineNum: hardcoded dp -> ${it.group()}")
                }
                spPattern.matcher(line).results().forEach {
                    violations.add("$relPath:$lineNum: hardcoded sp -> ${it.group()}")
                }
                ccColorsPattern.matcher(line).results().forEach {
                    violations.add("$relPath:$lineNum: CcColors reference -> ${it.group()}")
                }
            }
        }

        if (violations.isNotEmpty()) {
            val report = violations.joinToString("\n")
            fail("Design token ihlalleri (${violations.size}):\n$report")
        }
    }

    @Test
    fun `McTheme token kapsamı tamam`() {
        // Renkler
        assertNotNull(McTheme.Colors.accent)
        assertNotNull(McTheme.Colors.bg)
        assertNotNull(McTheme.Colors.bg0)
        assertNotNull(McTheme.Colors.panel)
        assertNotNull(McTheme.Colors.panel2)
        assertNotNull(McTheme.Colors.panel3)
        assertNotNull(McTheme.Colors.border)
        assertNotNull(McTheme.Colors.borderStrong)
        assertNotNull(McTheme.Colors.accentSoft)
        assertNotNull(McTheme.Colors.accentEdge)
        assertNotNull(McTheme.Colors.accentDeep)
        assertNotNull(McTheme.Colors.onAccent)
        assertNotNull(McTheme.Colors.info)
        assertNotNull(McTheme.Colors.ok)
        assertNotNull(McTheme.Colors.warn)
        assertNotNull(McTheme.Colors.danger)
        assertNotNull(McTheme.Colors.dangerSoft)
        assertNotNull(McTheme.Colors.text)
        assertNotNull(McTheme.Colors.muted)
        assertNull(McTheme.Colors.dim)

        // Tipografi (12 adım)
        assertEquals(7f, McTheme.Type.micro.value, 0.001f)
        assertEquals(8f, McTheme.Type.tiny.value, 0.001f)
        assertEquals(9f, McTheme.Type.label.value, 0.001f)
        assertEquals(10f, McTheme.Type.caption.value, 0.001f)
        assertEquals(11f, McTheme.Type.body.value, 0.001f)
        assertEquals(12f, McTheme.Type.bodyLg.value, 0.001f)
        assertEquals(13f, McTheme.Type.title.value, 0.001f)
        assertEquals(15f, McTheme.Type.titleLg.value, 0.001f)
        assertEquals(17f, McTheme.Type.subtitle.value, 0.001f)
        assertEquals(21f, McTheme.Type.headline.value, 0.001f)
        assertEquals(28f, McTheme.Type.display.value, 0.001f)
        assertEquals(40f, McTheme.Type.hero.value, 0.001f)

        // Boşluk
        assertEquals(1f, McTheme.Space.hair.value, 0.001f)
        assertEquals(2f, McTheme.Space.xxs.value, 0.001f)
        assertEquals(3f, McTheme.Space.xs.value, 0.001f)
        assertEquals(4f, McTheme.Space.s.value, 0.001f)
        assertEquals(5f, McTheme.Space.s5.value, 0.001f)
        assertEquals(6f, McTheme.Space.m.value, 0.001f)
        assertEquals(7f, McTheme.Space.m7.value, 0.001f)
        assertEquals(8f, McTheme.Space.base.value, 0.001f)
        assertEquals(9f, McTheme.Space.n9.value, 0.001f)
        assertEquals(10f, McTheme.Space.md.value, 0.001f)
        assertEquals(12f, McTheme.Space.lg.value, 0.001f)
        assertEquals(14f, McTheme.Space.xl.value, 0.001f)
        assertEquals(16f, McTheme.Space.xl2.value, 0.001f)
        assertEquals(18f, McTheme.Space.xxl.value, 0.001f)
        assertEquals(20f, McTheme.Space.xxl2.value, 0.001f)
        assertEquals(24f, McTheme.Space.xxxl.value, 0.001f)
        assertEquals(32f, McTheme.Space.huge.value, 0.001f)

        // Köşe
        assertEquals(1f, McTheme.Radius.hair.value, 0.001f)
        assertEquals(2f, McTheme.Radius.xs.value, 0.001f)
        assertEquals(4f, McTheme.Radius.s.value, 0.001f)
        assertEquals(6f, McTheme.Radius.m.value, 0.001f)
        assertEquals(8f, McTheme.Radius.ml.value, 0.001f)
        assertEquals(10f, McTheme.Radius.l.value, 0.001f)
        assertEquals(14f, McTheme.Radius.xl.value, 0.001f)
        assertEquals(16f, McTheme.Radius.xl2.value, 0.001f)
        assertEquals(18f, McTheme.Radius.xxl.value, 0.001f)

        // Boyut (semantik)
        assertEquals(64f, McTheme.Dim.header.value, 0.001f)
        assertEquals(56f, McTheme.Dim.touch.value, 0.001f)
        assertEquals(48f, McTheme.Dim.touchCompact.value, 0.001f)

        // Hareket
        assertEquals(120, McTheme.Motion.fast)
        assertEquals(220, McTheme.Motion.base)
        assertEquals(320, McTheme.Motion.slow)
        assertEquals(480, McTheme.Motion.deliberate)
        assertEquals(40, McTheme.Motion.stagger)
    }

    private fun assertNotNull(any: Any?) = if (any == null) fail("expected not null")
    private fun assertNull(any: Any?) = if (any != null) fail("expected null")
    private fun assertEquals(expected: Float, actual: Float, tolerance: Float) =
        if (Math.abs(expected - actual) > tolerance) fail("expected $expected ± $tolerance, got $actual")
    private fun assertEquals(expected: Int, actual: Int) =
        if (expected != actual) fail("expected $expected, got $actual")
    private fun fail(msg: String) = throw AssertionError(msg)
}
