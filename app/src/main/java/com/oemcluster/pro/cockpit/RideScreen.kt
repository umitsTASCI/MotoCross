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
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.oemcluster.pro.bridge.GaugeSurfaceView

/**
 * Demo ride state for the M3 skeleton. Real telemetry (Rust snapshot via
 * JNI) replaces this in FAZ 2; GPX routing arrives with the navigation layer.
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
    val scheme = CockpitTokens.scheme()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg)
    ) {
        RpmStrip(state, scheme)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LeftRailInfo(state, scheme)
            Box(Modifier.width(1.dp).fillMaxHeight().background(scheme.line))
            CenterViewport(state, scheme, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(scheme.line))
            RightRailInfo(state, scheme)
        }
    }
}

@Composable
private fun RpmStrip(state: RideDemoState, scheme: TftColorScheme) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CockpitTokens.stripHeight)
            .background(scheme.panel)
            .padding(horizontal = CockpitTokens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val segments = 32
        for (i in 0 until segments) {
            val frac = i.toFloat() / segments
            val base = when {
                frac < 0.55f -> scheme.green
                frac < 0.80f -> scheme.amber
                else -> scheme.red
            }
            val color = if (frac < state.rpmRatio) base else scheme.line.copy(alpha = 0.45f)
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
            color = scheme.accent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .border(1.dp, scheme.accent, RoundedCornerShape(CockpitTokens.sharpCorner))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(scheme.line)
    )
}

@Composable
private fun LeftRailInfo(state: RideDemoState, scheme: TftColorScheme) {
    Column(
        modifier = Modifier
            .width(126.dp)
            .fillMaxHeight()
            .background(scheme.panel)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("YAKIT", style = CockpitTokens.sideLabel, color = scheme.dimInk, maxLines = 1, softWrap = false)
        Spacer(modifier = Modifier.height(4.dp))
        Text("F", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            val levels = 8
            val lit = (state.fuelPercent * levels + 50) / 100
            for (i in levels - 1 downTo 0) {
                val color = when {
                    i < lit && state.fuelPercent <= 15 -> scheme.red
                    i < lit -> scheme.amber
                    else -> scheme.line
                }
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(11.dp)
                        .background(color)
                )
            }
        }
        Text("E", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = state.clock,
            style = CockpitTokens.sideValue,
            color = scheme.ink,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = state.rideMode,
            style = CockpitTokens.sideLabel,
            color = scheme.accent,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun CenterViewport(
    state: RideDemoState,
    scheme: TftColorScheme,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxHeight()) {
        // Rust wgpu kadran yüzeyi (Turn-by-Turn altta sabitlendiği için kadranı kapatmaz).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { context -> GaugeSurfaceView(context) },
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(scheme.line)
        )
        NavCardDocked(state, scheme)
    }
}

@Composable
private fun NavCardDocked(state: RideDemoState, scheme: TftColorScheme) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .background(scheme.panel)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TurnArrow(if (state.hasRoute) scheme.accent else scheme.ink, modifier = Modifier.size(40.dp))
        Spacer(modifier = Modifier.width(16.dp))
        if (state.hasRoute) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${state.nextTurnDistanceM} m",
                    style = CockpitTokens.sideValue,
                    color = if (state.nextTurnDistanceM < 200) scheme.accent else scheme.ink,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = state.nextTurnText,
                    style = CockpitTokens.navManeuver,
                    color = scheme.accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SONRAKİ VİRAJ · 180 m",
                    style = CockpitTokens.sideValue.copy(fontSize = 20.sp),
                    color = scheme.ink,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "ROTA YOK · GÜZERGÂH BEKLENİYOR",
                    style = CockpitTokens.monoMicro,
                    color = scheme.dimInk,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "ORT HIZ",
                    style = CockpitTokens.sideLabel,
                    color = scheme.dimInk,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "${state.avgSpeedKmh} km/h",
                    style = CockpitTokens.sideValue.copy(fontSize = 20.sp),
                    color = scheme.cyan,
                    maxLines = 1,
                    softWrap = false,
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
private fun RightRailInfo(state: RideDemoState, scheme: TftColorScheme) {
    Column(
        modifier = Modifier
            .width(126.dp)
            .fillMaxHeight()
            .background(scheme.panel)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TRIP", style = CockpitTokens.sideLabel, color = scheme.dimInk, maxLines = 1, softWrap = false)
        Text(
            text = "%.1f".format(state.tripKm),
            style = CockpitTokens.sideValue,
            color = scheme.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
        Text("km", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
        Spacer(modifier = Modifier.height(8.dp))
        Text("ODO", style = CockpitTokens.sideLabel, color = scheme.dimInk, maxLines = 1, softWrap = false)
        Text(
            text = "%.0f".format(state.odoKm),
            style = CockpitTokens.sideValue,
            color = scheme.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.weight(1f))
        val gearShape = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.panelRaised, gearShape)
                .border(1.5.dp, scheme.accent, gearShape)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("GEAR", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
            Text(
                text = if (state.gear == 0) "N" else state.gear.toString(),
                style = CockpitTokens.speedHero.copy(
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontFeatureSettings = "tnum",
                ),
                color = if (state.gear == 0) scheme.green else scheme.accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("BT", scheme)
            Chip("GPS", scheme)
        }
    }
}

@Composable
private fun Chip(text: String, scheme: TftColorScheme) {
    Text(
        text = text,
        style = CockpitTokens.monoMicro,
        color = scheme.dimInk,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}
