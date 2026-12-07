package com.oemcluster.pro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import com.oemcluster.pro.ui.theme.McAction
import com.oemcluster.pro.ui.theme.McEasing
import com.oemcluster.pro.ui.theme.McTheme
import com.oemcluster.pro.ui.theme.motionDuration
import com.oemcluster.pro.ui.theme.reducedMotion

/**
 * Tek bir karşılama adımı. İçerik sabittir ve ağ/izin gerektirmez: ilk açılış
 * 90 saniyede, hiçbir izin sorulmadan tamamlanabilir.
 */
internal data class OnboardingStep(
    val number: String,
    val title: String,
    val body: String,
    val bullets: List<String>
)

/**
 * Beş adımlı ilk açılış turu. Sıra ve sayı [ONBOARDING_STEPS] içinde tanımlıdır;
 * ekran bu listeyi olduğu gibi çizer, böylece "kaç adım kaldı" hiçbir yerde
 * ikinci kez yazılmaz.
 */
internal val ONBOARDING_STEPS: List<OnboardingStep> = listOf(
    OnboardingStep(
        number = "01",
        title = "HOŞ GELDİN",
        body = "MotoCross, telefonunu motosikletinin gösterge paneli yapar. " +
            "Gerçek motor verisi, gerçek yol; süslenmiş bir ekran değil.",
        bullets = listOf(
            "Kadran sürüş sırasında açık kalır, ayarlar ayrı ekranda",
            "Hız ve devir; ivme, yatış ve teker ölçümleriyle birlikte",
            "Hepsi cihazda çalışır — uygulamanın internet izni yok"
        )
    ),
    OnboardingStep(
        number = "02",
        title = "MOTORUNU SEÇ",
        body = "Garaj, tüm mekanik hesapların tek kaynağıdır: dişli oranları, " +
            "lastik çevresi, rölanti ve kesici devri.",
        bullets = listOf(
            "Hazır profilden seç veya kendi değerlerini gir",
            "Vites, hız ve devir ilişkisi bu profilden hesaplanır",
            "Profil değişince kadran anında uyum sağlar"
        )
    ),
    OnboardingStep(
        number = "03",
        title = "KADRANINI TAK",
        body = "307 OEM kadran, 8 hazır örnek ve kendi tasarımların aynı listede. " +
            "Seçtiğin kadran tam ekran açılır.",
        bullets = listOf(
            "Marka ve kategoriye göre filtrele, ara",
            "Favorine yıldız koy, tek dokunuşla geri dön",
            "Sürüşte sola/sağa kaydır, çift dokun ile alt modu değiştir"
        )
    ),
    OnboardingStep(
        number = "04",
        title = "STÜDYO",
        body = "Kadranı hazır almak zorunda değilsin. Stüdyoda formdan iğneye, " +
            "LED'den yerleşime kadar her eksen senin elinde.",
        bullets = listOf(
            "31 bölüm, 28 efekt ekseni, 12 form ailesi",
            "Serbest yerleşim: bileşenleri taşı, ölçekle, döndür",
            "Katman ağacı, hizalama, geri al / yinele"
        )
    ),
    OnboardingStep(
        number = "05",
        title = "HAZIR",
        body = "Telefonu gidona bağla, kontrol merkezini aç ve sürüşe çık. " +
            "Tüm dokunma hedefleri eldivenle kullanım için en az 56 dp.",
        bullets = listOf(
            "Kadrana dokun: kontrol merkezi açılır",
            "GARAGE · RIDE · ENGINE · SETUP · DATA · NAV · STUDIO",
            "Ayarlar PIN ile kilitlenebilir; kadran sürüşte kapanmaz"
        )
    )
)

/**
 * İlk açılış turu. [onDone] son adımda, [onSkip] herhangi bir adımda çağrılır;
 * ikisi de `onboardingSeen` bayrağını yazar.
 */
@Composable
fun OnboardingScreen(
    bikeName: String,
    onDone: () -> Unit,
    onSkip: () -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    val step = ONBOARDING_STEPS[index]
    val reduced = reducedMotion
    val duration = motionDuration(McTheme.Motion.base, reduced)
    val isLast = index == ONBOARDING_STEPS.lastIndex

    Surface(
        color = McTheme.Colors.bg0,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            McTheme.Colors.bg0,
                            McTheme.Colors.panel,
                            McTheme.Colors.bg0
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = McTheme.Space.xxxl,
                        vertical = McTheme.Space.xxl
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MOTOCROSS",
                        color = McTheme.Colors.text,
                        fontSize = McTheme.Type.bodyLg,
                        fontWeight = McTheme.Type.heroWeight,
                        letterSpacing = McTheme.Tracking.widest,
                        maxLines = 1
                    )
                    Spacer(Modifier.weight(1f))
                    McAction(
                        label = "ATLA",
                        onClick = onSkip,
                        accent = McTheme.Colors.muted
                    )
                }

                Spacer(Modifier.weight(0.6f))

                AnimatedContent(
                    targetState = index,
                    label = "onboarding-step",
                    transitionSpec = {
                        if (duration == 0) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            val forward = targetState > initialState
                            val enter = slideInHorizontally(
                                animationSpec = tween(duration, easing = McEasing.decelerate)
                            ) { width -> if (forward) width / 6 else -width / 6 } +
                                fadeIn(tween(duration))
                            val exit = slideOutHorizontally(
                                animationSpec = tween(duration, easing = McEasing.accelerate)
                            ) { width -> if (forward) -width / 6 else width / 6 } +
                                fadeOut(tween(duration))
                            enter togetherWith exit
                        }
                    }
                ) { shown ->
                    val current = ONBOARDING_STEPS[shown]
                    Column(
                        modifier = Modifier.widthIn(max = McTheme.Dim.n680),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = current.number,
                                color = McTheme.Colors.accent,
                                fontSize = McTheme.Type.subtitle,
                                fontWeight = McTheme.Type.heroWeight,
                                fontFamily = McTheme.Type.Mono
                            )
                            Text(
                                text = " / 05",
                                color = McTheme.Colors.dim,
                                fontSize = McTheme.Type.label,
                                fontFamily = McTheme.Type.Mono
                            )
                        }
                        Spacer(Modifier.height(McTheme.Space.base))
                        Text(
                            text = current.title,
                            color = McTheme.Colors.text,
                            fontSize = McTheme.Type.hero,
                            fontWeight = McTheme.Type.heroWeight,
                            letterSpacing = McTheme.Tracking.tight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(McTheme.Space.base))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(McTheme.Dim.strokeThick)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            McTheme.Colors.accent,
                                            McTheme.Colors.accent.copy(alpha = 0.15f),
                                            McTheme.Colors.panel
                                        )
                                    )
                                )
                        )
                        Spacer(Modifier.height(McTheme.Space.xxl))
                        Text(
                            text = current.body,
                            color = McTheme.Colors.muted,
                            fontSize = McTheme.Type.titleLg,
                            lineHeight = McTheme.Type.headline
                        )
                        Spacer(Modifier.height(McTheme.Space.xxl2))
                        current.bullets.forEach { bullet ->
                            Row(
                                modifier = Modifier.padding(vertical = McTheme.Space.m),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "▸",
                                    color = McTheme.Colors.accent,
                                    fontSize = McTheme.Type.body,
                                    modifier = Modifier.padding(end = McTheme.Space.md)
                                )
                                Text(
                                    text = bullet,
                                    color = McTheme.Colors.text,
                                    fontSize = McTheme.Type.bodyLg,
                                    lineHeight = McTheme.Type.titleLg
                                )
                            }
                        }
                        if (shown == 1) {
                            Spacer(Modifier.height(McTheme.Space.base))
                            Surface(
                                color = McTheme.Colors.panel2,
                                shape = RoundedCornerShape(McTheme.Radius.ml),
                                border = BorderStroke(
                                    McTheme.Dim.stroke,
                                    McTheme.Colors.border
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = McTheme.Space.lg,
                                        vertical = McTheme.Space.base
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "AKTİF MOTOR",
                                        color = McTheme.Colors.dim,
                                        fontSize = McTheme.Type.micro,
                                        fontFamily = McTheme.Type.Mono,
                                        letterSpacing = McTheme.Tracking.normal
                                    )
                                    Spacer(Modifier.width(McTheme.Space.base))
                                    Text(
                                        text = bikeName,
                                        color = McTheme.Colors.info,
                                        fontSize = McTheme.Type.bodyLg,
                                        fontWeight = McTheme.Type.labelWeight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ONBOARDING_STEPS.forEachIndexed { dotIndex, _ ->
                        Box(
                            modifier = Modifier
                                .padding(end = McTheme.Space.base)
                                .clip(RoundedCornerShape(McTheme.Radius.pill))
                                .background(
                                    if (dotIndex == index) McTheme.Colors.accent
                                    else McTheme.Colors.border
                                )
                                .height(McTheme.Dim.n3)
                                .widthIn(
                                    min = if (dotIndex == index) McTheme.Dim.n24
                                    else McTheme.Dim.n8
                                )
                                .padding(end = McTheme.Space.none)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    McAction(
                        label = if (isLast) "BAŞLA" else "DEVAM  ›",
                        onClick = {
                            if (isLast) onDone() else index += 1
                        },
                        accent = McTheme.Colors.accent
                    )
                }
            }
        }
    }
}

/** Adım sayısı; testler 5 sınırını buradan doğrular. */
internal fun onboardingStepCount(): Int = ONBOARDING_STEPS.size

/** Her adımın numarası sıralı ve tek midir? */
internal fun onboardingNumbersAreSequential(): Boolean =
    ONBOARDING_STEPS.mapIndexed { i, s -> s.number == "%02d".format(i + 1) }.all { it }

/** Adımlar boş metin içermez. */
internal fun onboardingContentComplete(): Boolean =
    ONBOARDING_STEPS.all {
        it.title.isNotBlank() && it.body.isNotBlank() && it.bullets.isNotEmpty() &&
            it.bullets.none { b -> b.isBlank() }
    }
