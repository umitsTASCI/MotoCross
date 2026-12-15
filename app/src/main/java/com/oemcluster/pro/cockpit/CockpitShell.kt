package com.oemcluster.pro.cockpit

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
 * Cockpit shell: minimalist left rail + mode content.
 *
 * In RIDE mode the rail auto-collapses to a thin grab handle so the
 * gauge surface owns the screen; tapping the handle re-expands it.
 * GARAJ hosts the existing v6 app content (passed in by MainActivity);
 * the remaining modes are step-1 placeholders until their M3/M4 steps.
 */
@Composable
fun CockpitShell(
    activeTheme: TftThemeId = TftThemeId.NIGHT,
    onToggleTheme: () -> Unit = {},
    garageContent: @Composable () -> Unit,
) {
    val scheme = CockpitTokens.scheme()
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
            .background(scheme.bg)
    ) {
        // Minimalist left rail.
        Row(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(scheme.panel)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (railExpanded) {
                    CockpitMode.entries.forEach { item ->
                        val selected = item == mode
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .background(if (selected) scheme.panelRaised else scheme.panel)
                                .clickable(role = Role.Tab) { mode = item },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(scheme.accent)
                                )
                            }
                            Text(
                                text = item.label,
                                style = CockpitTokens.railLabel,
                                color = if (selected) scheme.accent else scheme.dimInk,
                                modifier = Modifier.padding(start = 14.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    val nextLabel = if (activeTheme == TftThemeId.DAYLIGHT) "GECE" else "GÜNDÜZ"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .height(CockpitTokens.minTouchTarget)
                            .background(scheme.panelRaised, RoundedCornerShape(CockpitTokens.sharpCorner))
                            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                            .clickable(role = Role.Button, onClick = onToggleTheme),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = nextLabel,
                            style = CockpitTokens.monoMicro,
                            color = scheme.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(CockpitTokens.minTouchTarget)
                            .clickable(role = Role.Button) { railExpanded = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("‹", style = CockpitTokens.railLabel, color = scheme.dimInk, maxLines = 1)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(role = Role.Button) { railExpanded = true },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            text = "›",
                            style = CockpitTokens.railLabel,
                            color = scheme.dimInk,
                            modifier = Modifier.padding(top = 14.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(scheme.line)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            when (mode) {
                CockpitMode.RIDE -> RideScreen()
                CockpitMode.GARAGE -> garageContent()
                CockpitMode.ENGINE -> EngineScreen()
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
