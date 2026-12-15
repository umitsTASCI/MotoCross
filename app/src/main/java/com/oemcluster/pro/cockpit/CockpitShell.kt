package com.oemcluster.pro.cockpit

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Five-mode cockpit shell (M3). Replaces the v6 control-center tab bar. */
enum class CockpitMode(val label: String) {
    RIDE("SÜRÜŞ"),
    GARAGE("GARAJ"),
    ENGINE("MOTOR"),
    STUDIO("STÜDYO"),
    SYSTEM("SİSTEM"),
}

/**
 * Cockpit shell: thin left rail + mode content.
 *
 * In RIDE mode the rail auto-collapses to a thin grab handle so the
 * gauge surface owns the screen; tapping the handle re-expands it.
 * GARAJ hosts the existing v6 app content (passed in by MainActivity);
 * the remaining modes are step-1 placeholders until their M3/M4 steps.
 */
@Composable
fun CockpitShell(garageContent: @Composable () -> Unit) {
    val palette = CockpitTokens.palette()
    var mode by remember { mutableStateOf(CockpitMode.RIDE) }
    var railExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(mode) {
        railExpanded = mode != CockpitMode.RIDE
    }

    val railWidth by animateDpAsState(
        targetValue = if (railExpanded) CockpitTokens.railExpandedWidth else CockpitTokens.railCollapsedWidth,
        label = "railWidth"
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Left rail.
        Column(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(palette.panel)
        ) {
            if (railExpanded) {
                CockpitMode.entries.forEach { item ->
                    val selected = item == mode
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clickable { mode = item },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(palette.accent)
                            )
                        }
                        Text(
                            text = item.label,
                            style = CockpitTokens.railLabel,
                            color = if (selected) palette.accent else palette.dimInk,
                            modifier = Modifier.padding(start = 14.dp),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CockpitTokens.minTouchTarget)
                        .clickable { railExpanded = false },
                    contentAlignment = Alignment.Center
                ) {
                    Text("‹", style = CockpitTokens.railLabel, color = palette.dimInk)
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { railExpanded = true },
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = "›",
                        style = CockpitTokens.railLabel,
                        color = palette.dimInk,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            when (mode) {
                CockpitMode.RIDE -> RideScreen()
                CockpitMode.GARAGE -> garageContent()
                CockpitMode.ENGINE -> ModePlaceholder(
                    title = "MOTOR",
                    detail = "Dişli ve lastik hesaplayıcısı, kalibrasyon sihirbazları — M3 Adım 2"
                )
                CockpitMode.STUDIO -> ModePlaceholder(
                    title = "STÜDYO",
                    detail = "Per-pixel kadran stüdyosu ve katalog — M4"
                )
                CockpitMode.SYSTEM -> ModePlaceholder(
                    title = "SİSTEM",
                    detail = "Ayarlar, sensör sağlığı ve teşhis — M3 Adım 2"
                )
            }
        }
    }
}

@Composable
private fun ModePlaceholder(title: String, detail: String) {
    val palette = CockpitTokens.palette()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = CockpitTokens.speedHero,
                color = palette.ink,
                textAlign = TextAlign.Center
            )
            Text(
                text = detail,
                style = CockpitTokens.body,
                color = palette.dimInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
