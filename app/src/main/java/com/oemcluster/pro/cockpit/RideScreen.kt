package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.oemcluster.pro.bridge.GaugeSurfaceView

/**
 * Demo ride state for the M3 skeleton. Real telemetry (Rust snapshot via
 * JNI) replaces this in the M3 sensor step; GPX routing arrives with the
 * navigation layer — until then [hasRoute] stays false and the nav card
 * shows the contextual summary layout.
 */
data class RideDemoState(
    val fuelPercent: Int = 64,
    val clock: String = "11:25",
    val rideMode: String = "SPORT",
    val tripKm: Double = 106.7,
    val odoKm: Double = 12480.0,
    val gear: Int = 5,
    val rpmRatio: Float = 0.62f,
    val hasRoute: Boolean = false,
    val nextTurnDistanceM: Int = 950,
    val nextTurnText: String = "SAĞA DÖN",
    val avgSpeedKmh: Int = 71,
)

@Composable
fun RideScreen(state: RideDemoState = RideDemoState()) {
    val palette = CockpitTokens.palette()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        RpmStrip(state, palette)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LeftRailInfo(state, palette)
            CenterGauge(state, palette, Modifier.weight(1f))
            RightRailInfo(state, palette)
        }
    }
}

@Composable
private fun RpmStrip(state: RideDemoState, palette: CockpitTokens.Palette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CockpitTokens.stripHeight)
            .background(palette.panel)
            .padding(horizontal = CockpitTokens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val segments = 28
        for (i in 0 until segments) {
            val frac = i.toFloat() / segments
            val base = when {
                frac < 0.55f -> palette.green
                frac < 0.80f -> palette.amber
                else -> palette.red
            }
            val color = if (frac < state.rpmRatio) base else base.copy(alpha = 0.16f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(20.dp)
                    .background(color)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = state.rideMode,
            style = CockpitTokens.stripLabel,
            color = palette.accent,
            modifier = Modifier
                .border(1.dp, palette.accent, RoundedCornerShape(CockpitTokens.sharpCorner))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(palette.line)
    )
}

@Composable
private fun LeftRailInfo(state: RideDemoState, palette: CockpitTokens.Palette) {
    Column(
        modifier = Modifier
            .width(112.dp)
            .fillMaxHeight()
            .background(palette.panel)
            .padding(CockpitTokens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("YAKIT", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Spacer(modifier = Modifier.height(8.dp))
        Text("F", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            val levels = 8
            val lit = (state.fuelPercent * levels + 50) / 100
            for (i in levels - 1 downTo 0) {
                val color = when {
                    i < lit && state.fuelPercent <= 15 -> palette.red
                    i < lit -> palette.amber
                    else -> palette.line
                }
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(14.dp)
                        .background(color)
                )
            }
        }
        Text("E", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Spacer(modifier = Modifier.weight(1f))
        Text(state.clock, style = CockpitTokens.sideValue, color = palette.ink)
        Text(state.rideMode, style = CockpitTokens.sideLabel, color = palette.accent)
    }
}

@Composable
private fun CenterGauge(
    state: RideDemoState,
    palette: CockpitTokens.Palette,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxHeight()) {
        // Rust wgpu gauge surface (BMW RACE bar in M3 skeleton).
        AndroidView(
            factory = { context -> GaugeSurfaceView(context) },
            modifier = Modifier.fillMaxSize()
        )
        TurnByTurnCard(state, palette)
    }
}

@Composable
private fun TurnByTurnCard(state: RideDemoState, palette: CockpitTokens.Palette) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        NavCardContent(state, palette)
    }
}

@Composable
private fun NavCardContent(state: RideDemoState, palette: CockpitTokens.Palette) {
    Row(
        modifier = Modifier
            .padding(bottom = 16.dp)
            .fillMaxWidth(0.72f)
            .background(palette.panel.copy(alpha = 0.92f))
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TurnArrow(palette.ink, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.width(16.dp))
        if (state.hasRoute) {
            Column {
                Text(
                    text = "${state.nextTurnDistanceM} m",
                    style = CockpitTokens.navDistance,
                    color = palette.ink
                )
                Text(
                    text = state.nextTurnText,
                    style = CockpitTokens.navManeuver,
                    color = palette.accent
                )
            }
        } else {
            Column {
                Text(
                    text = "Sonraki viraj · 180 m",
                    style = CockpitTokens.navDistance,
                    color = palette.ink
                )
                Text(
                    text = "ORT ${state.avgSpeedKmh} km/h",
                    style = CockpitTokens.navManeuver,
                    color = palette.dimInk
                )
            }
        }
    }
}

@Composable
private fun TurnArrow(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, h * 0.38f)
            lineTo(w * 0.58f, h * 0.38f)
            lineTo(w * 0.58f, h * 0.16f)
            lineTo(w, h * 0.5f)
            lineTo(w * 0.58f, h * 0.84f)
            lineTo(w * 0.58f, h * 0.62f)
            lineTo(0f, h * 0.62f)
            close()
        }
        drawPath(path, color)
        drawCircle(color, radius = 2.dp.toPx(), center = Offset(w * 0.12f, h * 0.5f))
    }
}

@Composable
private fun RightRailInfo(state: RideDemoState, palette: CockpitTokens.Palette) {
    Column(
        modifier = Modifier
            .width(112.dp)
            .fillMaxHeight()
            .background(palette.panel)
            .padding(CockpitTokens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TRIP", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Text(
            text = "%.1f".format(state.tripKm),
            style = CockpitTokens.sideValue,
            color = palette.ink,
            textAlign = TextAlign.Center
        )
        Text("km", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Spacer(modifier = Modifier.height(12.dp))
        Text("ODO", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Text(
            text = "%.0f".format(state.odoKm),
            style = CockpitTokens.sideValue,
            color = palette.ink,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.weight(1f))
        Text("GEAR", style = CockpitTokens.sideLabel, color = palette.dimInk)
        Text(
            text = state.gear.toString(),
            style = CockpitTokens.speedHero,
            color = palette.accent,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("BT", palette)
            Chip("GPS", palette)
        }
    }
}

@Composable
private fun Chip(text: String, palette: CockpitTokens.Palette) {
    Text(
        text = text,
        style = CockpitTokens.sideLabel,
        color = palette.dimInk,
        modifier = Modifier
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}
