package com.oemcluster.pro.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.oemcluster.pro.sensors.GpsSpeedMonitor
import com.oemcluster.pro.domain.GpsSpeedSource
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.ui.theme.McPanel
import com.oemcluster.pro.ui.theme.McSectionHeader
import com.oemcluster.pro.ui.theme.McStat
import com.oemcluster.pro.ui.theme.McTheme
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * NAV — sürüşte bakılan tek ekran: pusula, hız, irtifa ve GNSS güvenilirliği.
 *
 * Harita yoktur ve olmayacaktır: uygulamanın `INTERNET` izni yoktur. Bu kart
 * cihazın kendi GNSS alıcısından gelen yön/irtifa/fix kalitesini gösterir.
 */
@Composable
internal fun NavSection(
    telemetry: UnifiedTelemetryState,
    useMph: Boolean,
    language: com.oemcluster.pro.i18n.AppLanguage
) {
    val gps by GpsSpeedMonitor.state.collectAsState()
    val nowNanos = SystemClock.elapsedRealtimeNanos()
    val ageSec = gps.fixAgeSec(nowNanos)
    val fixAlive = gps.hasFix && ageSec < 5.0
    val heading = normalizeBearing(gps.bearingDeg)
    val speed = if (useMph) telemetry.trueSpeedKmh * 0.621371 else telemetry.trueSpeedKmh
    val speedUnit = if (useMph) "mph" else "km/h"
    val altitude = if (useMph) gps.altitudeM * 3.28084 else gps.altitudeM
    val altitudeUnit = if (useMph) "ft" else "m"
    val cardinal = cardinalFor(heading)
    val accuracyTone = when {
        !fixAlive -> McTheme.Colors.danger
        gps.horizontalAccuracyM <= 5.0 -> McTheme.Colors.ok
        gps.horizontalAccuracyM <= 15.0 -> McTheme.Colors.warn
        else -> McTheme.Colors.accent
    }
    val sourceTone = when (gps.source) {
        GpsSpeedSource.DOPPLER -> McTheme.Colors.ok
        GpsSpeedSource.POSITION -> McTheme.Colors.info
        GpsSpeedSource.NONE -> McTheme.Colors.warn
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(McTheme.Space.lg),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            bottom = McTheme.Space.xxl2
        )
    ) {
        item { McSectionHeader("06", "NAVIGATION", "GNSS · COMPASS") }

        item {
            McPanel(accent = McTheme.Colors.info) {
                Column(modifier = Modifier.padding(McTheme.Space.xl2)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (fixAlive) "HEADING" else "NO FIX",
                                color = McTheme.Colors.dim,
                                fontSize = McTheme.Type.micro,
                                fontFamily = McTheme.Type.Mono,
                                letterSpacing = McTheme.Tracking.wide
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = if (fixAlive) "%03d".format(heading.roundToInt()) else "---",
                                    color = McTheme.Colors.text,
                                    fontSize = McTheme.Type.display,
                                    fontWeight = McTheme.Type.heroWeight,
                                    fontFamily = McTheme.Type.Mono,
                                    maxLines = 1
                                )
                                Text(
                                    text = "°  $cardinal",
                                    color = McTheme.Colors.info,
                                    fontSize = McTheme.Type.bodyLg,
                                    fontWeight = McTheme.Type.labelWeight,
                                    fontFamily = McTheme.Type.Mono,
                                    modifier = Modifier.padding(bottom = McTheme.Space.m)
                                )
                            }
                            Text(
                                text = if (fixAlive) {
                                    "fix ${"%.1f".format(Locale.US, ageSec)} s  ·  ${gps.satelliteCount} uydu"
                                } else {
                                    "konum bekleniyor  ·  ${gps.satelliteCount} uydu"
                                },
                                color = McTheme.Colors.muted,
                                fontSize = McTheme.Type.label,
                                fontFamily = McTheme.Type.Mono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(McTheme.Space.xl2))
                        CompassRose(
                            headingDeg = heading,
                            alive = fixAlive,
                            modifier = Modifier
                                .widthIn(max = McTheme.Dim.n128)
                                .aspectRatio(1f)
                                .weight(0.9f, fill = false)
                        )
                    }
                    Spacer(Modifier.height(McTheme.Space.xl2))
                    Row(horizontalArrangement = Arrangement.spacedBy(McTheme.Space.base)) {
                        McStat(
                            label = "SPEED",
                            value = "${speed.roundToInt()}",
                            unit = speedUnit,
                            tone = McTheme.Colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        McStat(
                            label = "ALT",
                            value = if (gps.hasAltitude) "${altitude.roundToInt()}" else "--",
                            unit = altitudeUnit,
                            tone = McTheme.Colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        McStat(
                            label = "ACCURACY",
                            value = if (fixAlive) "%.1f".format(Locale.US, gps.horizontalAccuracyM) else "--",
                            unit = "m",
                            tone = accuracyTone,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            McPanel(accent = McTheme.Colors.accent, showTopEdge = false) {
                Column(modifier = Modifier.padding(McTheme.Space.xl2)) {
                    Text(
                        text = "HIZ KAYNAĞI",
                        color = McTheme.Colors.dim,
                        fontSize = McTheme.Type.micro,
                        fontFamily = McTheme.Type.Mono,
                        letterSpacing = McTheme.Tracking.wide
                    )
                    Spacer(Modifier.height(McTheme.Space.base))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(McTheme.Radius.pill))
                                .background(sourceTone.copy(alpha = 0.16f))
                                .padding(
                                    horizontal = McTheme.Space.md,
                                    vertical = McTheme.Space.s5
                                )
                        ) {
                            Text(
                                text = gps.sourceLabel,
                                color = sourceTone,
                                fontSize = McTheme.Type.label,
                                fontWeight = McTheme.Type.labelWeight,
                                fontFamily = McTheme.Type.Mono,
                                letterSpacing = McTheme.Tracking.snug,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.width(McTheme.Space.lg))
                        Text(
                            text = "ham ${"%.2f".format(Locale.US, gps.targetSpeedMs)} m/s  ·  " +
                                "konum penceresi ${"%.1f".format(Locale.US, gps.positionWindowSec)} s",
                            color = McTheme.Colors.muted,
                            fontSize = McTheme.Type.caption,
                            fontFamily = McTheme.Type.Mono,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(McTheme.Space.md))
                    Text(
                        text = "Hız, GNSS Doppler'inden; Doppler yoksa son saniyelerin konum " +
                            "farkından üretilir. Uydu sayısı 0 olsa da geçerli bir fix hız üretir.",
                        color = McTheme.Colors.dim,
                        fontSize = McTheme.Type.caption,
                        lineHeight = McTheme.Type.title
                    )
                }
            }
        }

        item {
            McPanel(accent = McTheme.Colors.ok, showTopEdge = false) {
                Column(modifier = Modifier.padding(McTheme.Space.xl2)) {
                    Text(
                        text = "SÜRÜŞ VERİSİ",
                        color = McTheme.Colors.dim,
                        fontSize = McTheme.Type.micro,
                        fontFamily = McTheme.Type.Mono,
                        letterSpacing = McTheme.Tracking.wide
                    )
                    Spacer(Modifier.height(McTheme.Space.base))
                    Row(horizontalArrangement = Arrangement.spacedBy(McTheme.Space.base)) {
                        McStat(
                            label = "LEAN",
                            value = "%+.0f".format(Locale.US, telemetry.leanAngleDeg),
                            unit = "°",
                            tone = McTheme.Colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        McStat(
                            label = "PITCH",
                            value = "%+.0f".format(Locale.US, telemetry.pitchAngleDeg),
                            unit = "°",
                            tone = McTheme.Colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        McStat(
                            label = "GEAR",
                            value = telemetry.gearDisplayString,
                            unit = "",
                            tone = McTheme.Colors.info,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/** 0..360 aralığına indirger; negatif ve 360+ değerleri normalize eder. */
internal fun normalizeBearing(deg: Double): Double {
    if (deg.isNaN() || deg.isInfinite()) return 0.0
    val wrapped = deg % 360.0
    return if (wrapped < 0) wrapped + 360.0 else wrapped
}

/** Pusula gülü kısaltması (16 yön). */
internal fun cardinalFor(headingDeg: Double): String {
    val dirs = listOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
    )
    val index = ((normalizeBearing(headingDeg) / 22.5) + 0.5).toInt() % dirs.size
    return dirs[index]
}

/** Pusula gülü: dış halka, 12 ana çentik, kuzey işareti ve yön ibresi. */
@Composable
private fun CompassRose(
    headingDeg: Double,
    alive: Boolean,
    modifier: Modifier = Modifier
) {
    val ring = if (alive) McTheme.Colors.borderStrong else McTheme.Colors.border
    val needle = if (alive) McTheme.Colors.accent else McTheme.Colors.dim
    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = McTheme.Colors.panel2,
            radius = radius,
            center = center
        )
        drawCircle(
            color = ring,
            radius = radius - 1f,
            center = center,
            style = Stroke(width = McTheme.Dim.stroke.toPx())
        )
        // 12 çentik; kuzey (0°) daha uzun ve aksan renginde.
        repeat(12) { i ->
            val angle = Math.toRadians((i * 30).toDouble())
            val major = i % 3 == 0
            val inner = radius * if (major) 0.72f else 0.82f
            val start = Offset(
                (center.x + sin(angle).toFloat() * inner),
                (center.y - cos(angle).toFloat() * inner)
            )
            val end = Offset(
                (center.x + sin(angle).toFloat() * (radius - 2f)),
                (center.y - cos(angle).toFloat() * (radius - 2f))
            )
            drawLine(
                color = if (major) ring else McTheme.Colors.dim.copy(alpha = 0.5f),
                start = start,
                end = end,
                strokeWidth = if (major) McTheme.Dim.strokeThick.toPx() else McTheme.Dim.stroke.toPx()
            )
        }
        rotate(degrees = headingDeg.toFloat(), pivot = center) {
            // Kuzey ucu: dolu üçgen. Güney ucu: ince çizgi.
            val tip = Offset(center.x, center.y - radius * 0.58f)
            val left = Offset(center.x - radius * 0.16f, center.y + radius * 0.10f)
            val right = Offset(center.x + radius * 0.16f, center.y + radius * 0.10f)
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(left.x, left.y)
                lineTo(right.x, right.y)
                close()
            }
            drawPath(path, color = needle)
            drawLine(
                color = McTheme.Colors.dim,
                start = Offset(center.x, center.y + radius * 0.10f),
                end = Offset(center.x, center.y + radius * 0.58f),
                strokeWidth = McTheme.Dim.strokeThick.toPx()
            )
        }
        drawCircle(color = McTheme.Colors.text, radius = radius * 0.045f, center = center)
        drawArc(
            color = McTheme.Colors.hairline,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.62f, center.y - radius * 0.62f),
            size = Size(radius * 1.24f, radius * 1.24f),
            style = Stroke(width = McTheme.Dim.stroke.toPx())
        )
    }
}

/** NAV boş durumu: fix yokken bile ekran boş kalmaz. */
@Composable
internal fun NavPlaceholderHint() {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = "GNSS fix bekleniyor",
            color = McTheme.Colors.dim,
            fontSize = McTheme.Type.caption,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
