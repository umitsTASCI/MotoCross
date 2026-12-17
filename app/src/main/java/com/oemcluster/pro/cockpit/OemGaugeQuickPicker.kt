package com.oemcluster.pro.cockpit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.renderer.OemModelExactRegistry

enum class DisplacementTierFilter(val label: String) {
    ALL("TÜMÜ"),
    HEAVY_1200_PLUS("1200+ CC"),
    LITER_900_1199("900–1199 CC"),
    MIDDLE_600_899("600–899 CC"),
    COMPACT_300_599("300–599 CC"),
    SMALL_125_299("125–299 CC"),
    FAVORITES("★ FAVORİ"),
}

internal fun matchesDisplacementTier(
    spec: DeclarativeGaugeSpec,
    tier: DisplacementTierFilter,
    favoriteSkinIds: List<String>,
): Boolean {
    if (tier == DisplacementTierFilter.ALL) return true
    if (tier == DisplacementTierFilter.FAVORITES) return spec.skinId in favoriteSkinIds
    val cc = OemModelExactRegistry.exactSpecFor(spec.skinId)?.displacementCc ?: 0
    return when (tier) {
        DisplacementTierFilter.HEAVY_1200_PLUS -> cc >= 1200
        DisplacementTierFilter.LITER_900_1199 -> cc in 900..1199
        DisplacementTierFilter.MIDDLE_600_899 -> cc in 600..899
        DisplacementTierFilter.COMPACT_300_599 -> cc in 300..599
        DisplacementTierFilter.SMALL_125_299 -> cc in 1..299
        else -> true
    }
}

private val BrandChips = listOf(
    "TÜMÜ", "KTM", "BMW", "DUCATI", "YAMAHA", "KAWASAKI", "HONDA", "SUZUKI",
    "APRILIA", "TRIUMPH", "HUSQVARNA", "MV AGUSTA", "CFMOTO", "ROYAL ENFIELD", "INDIAN", "HARLEY"
)

/**
 * 307+ OEM kadran kataloğu için minimalist hızlı seçici.
 * Doğal klavyeli arama + hacim sınıfı (2458cc→125cc) + marka filtresi + ★ favori.
 */
@Composable
fun OemGaugeQuickPicker(
    catalog: List<DeclarativeGaugeSpec>,
    selectedIndex: Int,
    scheme: TftColorScheme,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val prefs by AppPreferencesRepository.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var brandFilter by remember { mutableStateOf("TÜMÜ") }
    var tierFilter by remember { mutableStateOf(DisplacementTierFilter.ALL) }
    var sortDescCc by remember { mutableStateOf(true) }

    BackHandler(onBack = onDismiss)

    val filtered = remember(catalog, query, brandFilter, tierFilter, sortDescCc, prefs.favoriteSkinIds) {
        val q = query.trim().lowercase()
        val list = catalog.mapIndexed { idx, spec -> idx to spec }.filter { (_, spec) ->
            val brandOk = brandFilter == "TÜMÜ" || spec.brand.contains(brandFilter, ignoreCase = true)
            val tierOk = matchesDisplacementTier(spec, tierFilter, prefs.favoriteSkinIds)
            val queryOk = q.isEmpty() ||
                spec.brand.lowercase().contains(q) ||
                spec.modelName.lowercase().contains(q) ||
                spec.skinId.lowercase().contains(q)
            brandOk && tierOk && queryOk
        }
        if (sortDescCc) {
            list.sortedByDescending { (_, spec) -> OemModelExactRegistry.exactSpecFor(spec.skinId)?.displacementCc ?: 0 }
        } else {
            list
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg.copy(alpha = 0.94f))
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.panel, CutCornerShape(8.dp))
                .border(1.dp, scheme.line, CutCornerShape(8.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "OEM KADRAN KATALOĞU (${filtered.size} / ${catalog.size})",
                    style = CockpitTokens.stripLabel,
                    color = scheme.ink,
                    maxLines = 1,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .background(if (sortDescCc) scheme.accent.copy(alpha = 0.18f) else scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, if (sortDescCc) scheme.accent else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Button) { sortDescCc = !sortDescCc }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (sortDescCc) "BÜYÜKTEN KÜÇÜĞE cc ↓" else "KATALOG SIRASI", style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
                    }
                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .background(scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, scheme.accent, CutCornerShape(4.dp))
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("KAPAT", style = CockpitTokens.railLabel, color = scheme.accent, maxLines = 1)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Marka veya model ara (örn. Rocket 3, KTM 390, Hayabusa, R125...)",
                            style = CockpitTokens.body,
                            color = scheme.dimInk,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = CockpitTokens.body.copy(color = scheme.ink),
                        cursorBrush = SolidColor(scheme.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Text(
                        text = "TEMİZLE",
                        style = CockpitTokens.monoMicro,
                        color = scheme.accent,
                        modifier = Modifier
                            .clickable(role = Role.Button) { query = "" }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(DisplacementTierFilter.entries) { tier ->
                    val active = tierFilter == tier
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .background(if (active) scheme.cyan.copy(alpha = 0.22f) else scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, if (active) scheme.cyan else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Tab) { tierFilter = tier }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tier.label,
                            style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.Bold),
                            color = if (active) scheme.cyan else scheme.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BrandChips) { brand ->
                    val active = brandFilter == brand
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .background(if (active) scheme.accent else scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, if (active) scheme.accent else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Tab) { brandFilter = brand }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = brand,
                            style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = if (active) scheme.bg else scheme.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(filtered, key = { _, pair -> pair.second.skinId }) { _, (index, item) ->
                    val selected = index == selectedIndex
                    val exact = OemModelExactRegistry.exactSpecFor(item.skinId)
                    val isFav = item.skinId in prefs.favoriteSkinIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .background(if (selected) scheme.panelRaised else scheme.bg, CutCornerShape(4.dp))
                            .border(1.dp, if (selected) scheme.accent else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Button) { onSelect(index) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) {
                            Box(Modifier.width(4.dp).fillMaxHeight().background(scheme.accent))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "#%03d".format(item.modelNumber),
                            style = CockpitTokens.monoMicro,
                            color = if (selected) scheme.accent else scheme.dimInk,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.brand.uppercase()}  ${item.modelName}",
                                style = CockpitTokens.railLabel,
                                color = scheme.ink,
                                maxLines = 1,
                                softWrap = false,
                            )
                            val hwInfo = if (exact != null) "${exact.displacementCc}cc · ${exact.archetype.name} · " else ""
                            Text(
                                text = "$hwInfo${item.generationYears}",
                                style = CockpitTokens.monoMicro,
                                color = scheme.dimInk,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Text(
                            text = if (isFav) "★" else "☆",
                            style = CockpitTokens.stripLabel,
                            color = if (isFav) scheme.amber else scheme.dimInk,
                            modifier = Modifier
                                .clickable(role = Role.Button) {
                                    AppPreferencesRepository.update { cur ->
                                        val next = cur.favoriteSkinIds.toMutableList()
                                        if (item.skinId in next) next.remove(item.skinId) else next.add(item.skinId)
                                        cur.copy(favoriteSkinIds = next)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                        if (selected) {
                            Text(
                                text = "AKTİF",
                                style = CockpitTokens.monoMicro,
                                color = scheme.accent,
                                modifier = Modifier.padding(end = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
