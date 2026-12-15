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

private val BrandChips = listOf(
    "TÜMÜ", "KTM", "BMW", "DUCATI", "YAMAHA", "KAWASAKI", "HONDA", "SUZUKI",
    "APRILIA", "TRIUMPH", "HUSQVARNA", "MV AGUSTA", "CFMOTO", "ROYAL ENFIELD", "INDIAN", "HARLEY"
)

/**
 * 307+ OEM kadran kataloğu için minimalist hızlı seçici.
 * Doğal klavyeli arama + marka filtresi + tek dokunuşla seçim.
 */
@Composable
fun OemGaugeQuickPicker(
    catalog: List<DeclarativeGaugeSpec>,
    selectedIndex: Int,
    scheme: TftColorScheme,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var brandFilter by remember { mutableStateOf("TÜMÜ") }

    BackHandler(onBack = onDismiss)

    val filtered = remember(catalog, query, brandFilter) {
        val q = query.trim().lowercase()
        catalog.mapIndexed { idx, spec -> idx to spec }.filter { (_, spec) ->
            val brandOk = brandFilter == "TÜMÜ" || spec.brand.contains(brandFilter, ignoreCase = true)
            val queryOk = q.isEmpty() ||
                spec.brand.lowercase().contains(q) ||
                spec.modelName.lowercase().contains(q) ||
                spec.skinId.lowercase().contains(q)
            brandOk && queryOk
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, scheme.accent, CutCornerShape(4.dp))
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("KAPAT", style = CockpitTokens.railLabel, color = scheme.accent, maxLines = 1)
                }
            }

            // Doğal klavyeli anlık arama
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
                            text = "Marka veya model ara (örn. KTM 390, S1000RR, Panigale...)",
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

            // Marka filtresi
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BrandChips) { brand ->
                    val active = brandFilter == brand
                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .background(if (active) scheme.accent else scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, if (active) scheme.accent else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Tab) { brandFilter = brand }
                            .padding(horizontal = 14.dp),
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

            // Kadran listesi
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(filtered, key = { _, pair -> pair.second.skinId }) { _, (index, item) ->
                    val selected = index == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .background(if (selected) scheme.panelRaised else scheme.bg, CutCornerShape(4.dp))
                            .border(1.dp, if (selected) scheme.accent else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Button) { onSelect(index) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) {
                            Box(Modifier.width(4.dp).fillMaxHeight().background(scheme.accent))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "#%03d".format(item.modelNumber),
                            style = CockpitTokens.monoMicro,
                            color = if (selected) scheme.accent else scheme.dimInk,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.brand.uppercase()}  ${item.modelName}",
                                style = CockpitTokens.railLabel,
                                color = scheme.ink,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = "${item.generationYears} · ${item.availableSubModes.joinToString(" / ")}",
                                style = CockpitTokens.monoMicro,
                                color = scheme.dimInk,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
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
