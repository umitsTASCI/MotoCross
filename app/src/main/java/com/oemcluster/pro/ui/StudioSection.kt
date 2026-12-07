package com.oemcluster.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.catalog.toDeclarativeSpec
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import com.oemcluster.pro.runtime.RideSessionState
import com.oemcluster.pro.ui.theme.McAction
import com.oemcluster.pro.ui.theme.McPanel
import com.oemcluster.pro.ui.theme.McSectionHeader
import com.oemcluster.pro.ui.theme.McStat
import com.oemcluster.pro.ui.theme.McTheme
import java.util.Locale

/**
 * STUDIO — kullanıcı kadranlarının atölyesi.
 *
 * RIDE sekmesi "hangi kadranı takayım" sorusunu yanıtlar; STUDIO "kadranımı
 * nasıl kurarım" sorusunu. Aynı `CustomGaugeBuilderDialog`'u açar, ama girişi
 * kataloğun içine gömülü bir kart olmaktan çıkarıp kendi bölümüne taşır:
 * oluştur, düzenle, çoğalt, sil ve stüdyonun yeteneklerini tek listede gör.
 */
@Composable
internal fun StudioSection(
    prefs: ClusterPreferences,
    activeBike: BikeMechanicalProfile,
    session: RideSessionState,
    language: AppLanguage,
    onPrefsChange: (transform: (ClusterPreferences) -> ClusterPreferences) -> Unit,
    onSelectGauge: (Int) -> Unit
) {
    var builderOpen by remember { mutableStateOf(false) }
    var builderInitial by remember { mutableStateOf<CustomGaugeConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<CustomGaugeConfig?>(null) }
    val customs = prefs.customGauges
    val userBaseIndex = OemGaugeCatalog.allModels.size + CustomGaugeCatalog.builtInSpecs.size

    fun persist(next: List<CustomGaugeConfig>) = onPrefsChange { it.copy(customGauges = next) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(McTheme.Space.lg),
        contentPadding = PaddingValues(bottom = McTheme.Space.xxl2)
    ) {
        item { McSectionHeader("07", "STUDIO", "GAUGE WORKSHOP") }

        item {
            McPanel(accent = McTheme.Colors.accent) {
                Column(modifier = Modifier.padding(McTheme.Space.xl2)) {
                    Text(
                        text = "KENDİ KADRANIN",
                        color = McTheme.Colors.dim,
                        fontSize = McTheme.Type.micro,
                        fontFamily = McTheme.Type.Mono,
                        letterSpacing = McTheme.Tracking.wide
                    )
                    Spacer(Modifier.height(McTheme.Space.base))
                    Text(
                        text = "${customs.size} tasarım  ·  31 bölüm  ·  28 efekt ekseni",
                        color = McTheme.Colors.text,
                        fontSize = McTheme.Type.subtitle,
                        fontWeight = McTheme.Type.titleWeight,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(McTheme.Space.base))
                    Text(
                        text = "Form, palet, ölçek, iğne, LED ve yerleşim: hepsi tek pencerede. " +
                            "Değişiklikler yalnızca sen kaydettiğinde yazılır.",
                        color = McTheme.Colors.muted,
                        fontSize = McTheme.Type.caption,
                        lineHeight = McTheme.Type.title
                    )
                    Spacer(Modifier.height(McTheme.Space.lg))
                    Row(horizontalArrangement = Arrangement.spacedBy(McTheme.Space.base)) {
                        McAction(
                            label = "＋  YENİ GÖSTERGE",
                            onClick = {
                                builderInitial = null
                                builderOpen = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                        McAction(
                            label = "HAZIR ÖRNEKLER",
                            onClick = { onSelectGauge(OemGaugeCatalog.allModels.size) },
                            accent = McTheme.Colors.info
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(McTheme.Space.base)) {
                McStat(
                    label = "TASARIM",
                    value = "${customs.size}",
                    unit = "/ ${CustomGaugeCatalog.builtInSpecs.size + customs.size}",
                    tone = McTheme.Colors.text,
                    modifier = Modifier.weight(1f)
                )
                McStat(
                    label = "OEM KADRAN",
                    value = "${OemGaugeCatalog.allModels.size}",
                    unit = "hazır",
                    tone = McTheme.Colors.info,
                    modifier = Modifier.weight(1f)
                )
                McStat(
                    label = "EKSEN",
                    value = "31",
                    unit = "bölüm",
                    tone = McTheme.Colors.ok,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (customs.isEmpty()) {
            item {
                McPanel(accent = McTheme.Colors.info, showTopEdge = false) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(McTheme.Space.xxl2),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Henüz tasarım yok",
                            color = McTheme.Colors.text,
                            fontSize = McTheme.Type.titleLg,
                            fontWeight = McTheme.Type.titleWeight,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(McTheme.Space.base))
                        Text(
                            text = "İlk kadranını oluştur; 8 hazır örneği başlangıç noktası " +
                                "olarak da kullanabilirsin.",
                            color = McTheme.Colors.muted,
                            fontSize = McTheme.Type.caption,
                            lineHeight = McTheme.Type.title
                        )
                    }
                }
            }
        }

        itemsIndexed(customs, key = { _, item -> item.id }) { index, config ->
            StudioCard(
                config = config,
                prefs = prefs,
                activeBike = activeBike,
                session = session,
                language = language,
                modelNumber = OemGaugeCatalog.CUSTOM_USER_MODEL_NUMBER_BASE + index,
                active = prefs.selectedGaugeSkinId == config.id,
                onApply = { onSelectGauge(userBaseIndex + index) },
                onEdit = {
                    builderInitial = config
                    builderOpen = true
                },
                onDuplicate = {
                    val copy = config.copy(
                        id = "user_${System.currentTimeMillis()}",
                        name = "${config.name} KOPYA",
                        isBuiltIn = false
                    )
                    persist(customs + copy)
                },
                onDelete = { deleteTarget = config }
            )
        }

        item {
            McPanel(accent = McTheme.Colors.ok, showTopEdge = false) {
                Column(modifier = Modifier.padding(McTheme.Space.xl2)) {
                    Text(
                        text = "STÜDYO NE YAPABİLİR",
                        color = McTheme.Colors.dim,
                        fontSize = McTheme.Type.micro,
                        fontFamily = McTheme.Type.Mono,
                        letterSpacing = McTheme.Tracking.wide
                    )
                    Spacer(Modifier.height(McTheme.Space.md))
                    STUDIO_CAPABILITIES.forEach { capability ->
                        Row(
                            modifier = Modifier.padding(vertical = McTheme.Space.xs),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "▸",
                                color = McTheme.Colors.accent,
                                fontSize = McTheme.Type.caption,
                                modifier = Modifier.width(McTheme.Space.lg)
                            )
                            Text(
                                text = capability,
                                color = McTheme.Colors.muted,
                                fontSize = McTheme.Type.caption,
                                lineHeight = McTheme.Type.title
                            )
                        }
                    }
                }
            }
        }
    }

    if (builderOpen) {
        CustomGaugeBuilderDialog(
            initial = builderInitial,
            onDismiss = { builderOpen = false },
            language = language,
            onSave = { saved ->
                val existing = customs.indexOfFirst { it.id == saved.id }
                val next = customs.toMutableList()
                if (existing >= 0) next[existing] = saved else next.add(saved)
                persist(next)
                val userIndex = if (existing >= 0) existing else next.lastIndex
                onSelectGauge(userBaseIndex + userIndex)
                builderOpen = false
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = "Tasarımı sil",
                    color = McTheme.Colors.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "\"${target.name}\" kalıcı olarak silinsin mi? " +
                        "Hazır örnekler ve OEM kadranlar silinemez.",
                    color = McTheme.Colors.muted,
                    fontSize = McTheme.Type.bodyLg
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        persist(customs.filterNot { it.id == target.id })
                        if (prefs.selectedGaugeSkinId == target.id) onSelectGauge(0)
                        deleteTarget = null
                    }
                ) {
                    Text(
                        text = "SİL",
                        color = McTheme.Colors.danger,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(text = "VAZGEÇ", color = McTheme.Colors.muted)
                }
            },
            containerColor = McTheme.Colors.panel
        )
    }
}

/** Stüdyonun gerçekten sunduğu yetenekler; pazarlama metni değil, envanter. */
private val STUDIO_CAPABILITIES = listOf(
    "31 bölümlük özellik denetçisi: form, tipografi, gövde, ölçek, renk, veri, yerleşim",
    "12 form ailesi: yay, çubuk, halka, dikey, adım, matris ve bölünmüş kolonlar",
    "Palet, kanal renkleri ve hex girişiyle tam renk denetimi",
    "Serbest yerleşim: her bileşeni yüzdeyle taşı, ölçekle, döndür, eğ",
    "Katman ağacı: sırala, gizle, kilitle; kopyala ve çoğalt",
    "Geri al / yinele: her düzenleme adımı geri alınabilir",
    "Hizalama ve ızgaraya yapışma; tam sayı yüzde hassasiyeti",
    "Canlı önizleme: gerçek telemetriyle, kaydetmeden önce"
)

@Composable
private fun StudioCard(
    config: CustomGaugeConfig,
    prefs: ClusterPreferences,
    activeBike: BikeMechanicalProfile,
    session: RideSessionState,
    language: AppLanguage,
    modelNumber: Int,
    active: Boolean,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val spec = remember(config, modelNumber) { config.toDeclarativeSpec(modelNumber) }
    val demo = remember(spec.skinId) {
        demoTelemetryFor(spec).copy(fuelLevelRatio = prefs.fuelLevelRatio)
    }
    Surface(
        color = McTheme.Colors.panel,
        shape = RoundedCornerShape(McTheme.Radius.xxl),
        border = BorderStroke(
            if (active) McTheme.Dim.strokeThick else McTheme.Dim.stroke,
            if (active) McTheme.Colors.accent else McTheme.Colors.border
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(McTheme.Dim.n148)
                    .clip(
                        RoundedCornerShape(
                            topStart = McTheme.Radius.xl2,
                            topEnd = McTheme.Radius.xl2
                        )
                    )
                    .background(Color.Black)
            ) {
                OemClusterCanvasRenderer(
                    spec = spec,
                    subModeIndex = 0,
                    telemetry = demo,
                    rpmScalingMode = prefs.rpmScalingMode,
                    wheelieDisplayMode = prefs.wheelieDisplayMode,
                    useMph = prefs.useMph,
                    useFahrenheit = prefs.useFahrenheit,
                    clock24h = prefs.clock24h,
                    fuelUnitCode = prefs.fuelUnitCode,
                    chromaKeyGreenScreen = false,
                    oledPixelShiftOffset = Offset.Zero,
                    language = language,
                    tripKm = session.tripAKm,
                    odometerKm = session.odometerKm,
                    sessionKm = session.sessionKm,
                    tripBKm = session.tripBKm,
                    showStatusRail = prefs.showStatusRail,
                    activeBike = activeBike,
                    best0to60Sec = session.best0to60Sec,
                    best0to100Sec = session.best0to100Sec,
                    peakSpeedKmh = session.peakSpeedKmh,
                    peakLeanLeftDeg = session.peakLeanLeftDeg,
                    peakLeanRightDeg = session.peakLeanRightDeg,
                    avgSpeedKmh = session.avgSpeedKmh,
                    rideTimeSeconds = session.rideTimeSeconds,
                    modifier = Modifier.fillMaxSize()
                )
                if (active) {
                    Text(
                        text = "AKTİF",
                        color = McTheme.Colors.onAccent,
                        fontSize = McTheme.Type.tiny,
                        fontWeight = McTheme.Type.heroWeight,
                        letterSpacing = McTheme.Tracking.snug,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(McTheme.Space.base)
                            .clip(RoundedCornerShape(McTheme.Radius.s))
                            .background(McTheme.Colors.accent)
                            .padding(
                                horizontal = McTheme.Space.m7,
                                vertical = McTheme.Space.xs
                            )
                    )
                }
            }
            Column(modifier = Modifier.padding(McTheme.Space.lg)) {
                Text(
                    text = config.name,
                    color = McTheme.Colors.text,
                    fontSize = McTheme.Type.title,
                    fontWeight = McTheme.Type.labelWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(McTheme.Space.xs))
                Text(
                    text = "%s  ·  %d bileşen  ·  %d LED".format(
                        Locale.US,
                        formLabel(config),
                        config.widgets.size,
                        config.shiftLedCount
                    ),
                    color = McTheme.Colors.dim,
                    fontSize = McTheme.Type.caption,
                    fontFamily = McTheme.Type.Mono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(McTheme.Space.md))
                Row(horizontalArrangement = Arrangement.spacedBy(McTheme.Space.base)) {
                    McAction(
                        label = if (active) "SEÇİLİ" else "TAK",
                        onClick = onApply,
                        enabled = !active,
                        modifier = Modifier.weight(1f)
                    )
                    McAction(
                        label = "DÜZENLE",
                        onClick = onEdit,
                        accent = McTheme.Colors.info,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(McTheme.Space.base))
                Row(horizontalArrangement = Arrangement.spacedBy(McTheme.Space.base)) {
                    McAction(
                        label = "KOPYALA",
                        onClick = onDuplicate,
                        accent = McTheme.Colors.ok,
                        modifier = Modifier.weight(1f)
                    )
                    McAction(
                        label = "SİL",
                        onClick = onDelete,
                        accent = McTheme.Colors.danger,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** Form etiketi; enum adını okunur biçime çevirir (ARC_RIGHT → ARC RIGHT). */
internal fun formLabel(config: CustomGaugeConfig): String =
    config.form.name.replace('_', ' ')
