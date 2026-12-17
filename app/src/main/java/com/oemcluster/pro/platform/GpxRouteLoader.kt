package com.oemcluster.pro.platform

import androidx.compose.runtime.Immutable
import com.oemcluster.pro.cockpit.GpxCornerAlert
import com.oemcluster.pro.cockpit.TurnByTurnState
import com.oemcluster.pro.cockpit.TurnDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Immutable
data class GpxPoint(
    val latDeg: Double,
    val lonDeg: Double,
    val cumulativeDistanceM: Double,
)

@Immutable
data class GpxTurnHint(
    val pointIndex: Int,
    val distanceFromStartM: Double,
    val direction: TurnDirection,
    val maneuverLabel: String,
    val isBlindCorner: Boolean,
    val recommendedSpeedKmh: Int,
)

@Immutable
data class GpxRoute(
    val name: String,
    val points: List<GpxPoint>,
    val totalDistanceM: Double,
    val turns: List<GpxTurnHint>,
)

private val POINT_TAG_REGEX = Regex("""<(?:trkpt|rtept)\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
private val LAT_ATTR_REGEX = Regex("""\blat\s*=\s*["']([-+]?\d+(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
private val LON_ATTR_REGEX = Regex("""\blon\s*=\s*["']([-+]?\d+(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
private val NAME_TAG_REGEX = Regex("""<name>\s*([^<]{1,64})\s*</name>""", RegexOption.IGNORE_CASE)

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dPhi = Math.toRadians(lat2 - lat1)
    val dLambda = Math.toRadians(lon2 - lon1)
    val a = sin(dPhi * 0.5).let { it * it } + cos(phi1) * cos(phi2) * sin(dLambda * 0.5).let { it * it }
    val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    return r * c
}

private fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dLon = Math.toRadians(lon2 - lon1)
    val y = sin(dLon) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
    return ((atan2(y, x) * 180.0 / PI) + 360.0) % 360.0
}

private fun normalizeTurnDelta(prevBearing: Double, nextBearing: Double): Double {
    var d = (nextBearing - prevBearing + 540.0) % 360.0 - 180.0
    if (d < -180.0) d += 360.0
    return d
}

/**
 * %100 offline GPX 1.1 rota çözücüsü.
 * // TODO(rust-ffi): mc_gpx_evaluate_route — Rust `motocross-core::gpx` FFI ucu
 * açıldığında viraj geometrisi ve önerilen hız hesabı doğrudan Rust'tan okunacaktır.
 */
fun parseGpxDocument(xml: String, routeNameFallback: String = "GPX ROTA"): GpxRoute? {
    if (xml.isBlank()) return null
    val rawPoints = ArrayList<Pair<Double, Double>>(64)
    POINT_TAG_REGEX.findAll(xml).forEach { match ->
        val attrs = match.groupValues[1]
        val lat = LAT_ATTR_REGEX.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()
        val lon = LON_ATTR_REGEX.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()
        if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
            rawPoints.add(lat to lon)
        }
    }
    if (rawPoints.size < 2) return null

    val points = ArrayList<GpxPoint>(rawPoints.size)
    var cumDist = 0.0
    points.add(GpxPoint(rawPoints[0].first, rawPoints[0].second, 0.0))
    for (i in 1 until rawPoints.size) {
        val prev = points.last()
        val (lat, lon) = rawPoints[i]
        val stepM = haversineMeters(prev.latDeg, prev.lonDeg, lat, lon)
        if (stepM >= 3.0 || i == rawPoints.lastIndex) {
            cumDist += stepM
            points.add(GpxPoint(lat, lon, cumDist))
        }
    }
    if (points.size < 2) return null

    val turns = ArrayList<GpxTurnHint>()
    for (i in 1 until points.lastIndex) {
        val pPrev = points[i - 1]
        val pCur = points[i]
        val pNext = points[i + 1]
        val bIn = bearingDeg(pPrev.latDeg, pPrev.lonDeg, pCur.latDeg, pCur.lonDeg)
        val bOut = bearingDeg(pCur.latDeg, pCur.lonDeg, pNext.latDeg, pNext.lonDeg)
        val delta = normalizeTurnDelta(bIn, bOut)
        val absD = abs(delta)
        if (absD < 28.0) continue

        val dir = when {
            absD >= 135.0 -> TurnDirection.UTURN
            delta >= 58.0 -> TurnDirection.SHARP_RIGHT
            delta <= -58.0 -> TurnDirection.SHARP_LEFT
            delta > 0.0 -> TurnDirection.RIGHT
            else -> TurnDirection.LEFT
        }
        val blind = absD >= 58.0
        val recSpeed = when {
            absD >= 135.0 -> 30
            absD >= 85.0 -> 45
            absD >= 58.0 -> 60
            else -> 75
        }
        val label = when (dir) {
            TurnDirection.UTURN -> "U DÖNÜŞÜ"
            TurnDirection.SHARP_RIGHT -> "SERT SAĞ VİRAJ"
            TurnDirection.SHARP_LEFT -> "SERT SOL VİRAJ"
            TurnDirection.RIGHT -> "SAĞA DÖN"
            TurnDirection.LEFT -> "SOLA DÖN"
            else -> "DÜZ DEVAM"
        }
        turns.add(
            GpxTurnHint(
                pointIndex = i,
                distanceFromStartM = pCur.cumulativeDistanceM,
                direction = dir,
                maneuverLabel = label,
                isBlindCorner = blind,
                recommendedSpeedKmh = recSpeed,
            ),
        )
    }

    val routeName = NAME_TAG_REGEX.find(xml)?.groupValues?.get(1)?.trim()?.take(24)
        ?.ifBlank { null } ?: routeNameFallback
    return GpxRoute(
        name = routeName,
        points = points,
        totalDistanceM = cumDist,
        turns = turns,
    )
}

fun evaluateRouteTurnByTurn(
    route: GpxRoute,
    progressDistanceM: Double,
    avgSpeedKmh: Int,
    elapsedSec: Int,
    peakLeanDeg: Int,
    reserveWarning: Boolean,
): TurnByTurnState {
    val pos = progressDistanceM.coerceIn(0.0, route.totalDistanceM)
    val remainingTotal = (route.totalDistanceM - pos).roundToInt().coerceAtLeast(0)
    if (route.totalDistanceM > 30.0 && remainingTotal <= 25) {
        return TurnByTurnState(
            hasRoute = true,
            direction = TurnDirection.ARRIVED,
            distanceM = remainingTotal,
            maneuverText = "HEDEFE ULAŞILDI",
            avgSpeedKmh = avgSpeedKmh,
            elapsedSec = elapsedSec,
            peakLeanDeg = peakLeanDeg,
            reserveWarning = reserveWarning,
        )
    }

    val nextTurn = route.turns.firstOrNull { it.distanceFromStartM > pos + 5.0 }
    if (nextTurn != null) {
        val distM = (nextTurn.distanceFromStartM - pos).roundToInt().coerceAtLeast(1)
        val alert = if (nextTurn.isBlindCorner && distM <= 300) {
            GpxCornerAlert(
                direction = nextTurn.direction,
                distanceM = distM,
                recommendedSpeedKmh = nextTurn.recommendedSpeedKmh,
                isBlindCorner = true,
            )
        } else null
        return TurnByTurnState(
            hasRoute = true,
            direction = nextTurn.direction,
            distanceM = distM,
            maneuverText = nextTurn.maneuverLabel,
            cornerAlert = alert,
            avgSpeedKmh = avgSpeedKmh,
            elapsedSec = elapsedSec,
            peakLeanDeg = peakLeanDeg,
            reserveWarning = reserveWarning,
        )
    }

    return TurnByTurnState(
        hasRoute = true,
        direction = TurnDirection.STRAIGHT,
        distanceM = remainingTotal.coerceAtLeast(1),
        maneuverText = "${route.name} · DÜZ",
        avgSpeedKmh = avgSpeedKmh,
        elapsedSec = elapsedSec,
        peakLeanDeg = peakLeanDeg,
        reserveWarning = reserveWarning,
    )
}

/**
 * Geçici hafif GPS segment eşleyicisi: canlı `(lat, lon)` koordinatını rota
 * üzerindeki en yakın noktaya bağlayıp kümülatif mesafeyi döndürür.
 * `maxOffRouteM` dışında veya geçersiz koordinatta `null` döner.
 */
fun snapGpsToRouteProgressM(
    route: GpxRoute,
    latDeg: Double,
    lonDeg: Double,
    maxOffRouteM: Double = 250.0,
): Double? {
    if (!latDeg.isFinite() || !lonDeg.isFinite() || route.points.isEmpty()) return null
    var bestDistM = Double.MAX_VALUE
    var bestCumM = 0.0
    for (pt in route.points) {
        val d = haversineMeters(latDeg, lonDeg, pt.latDeg, pt.lonDeg)
        if (d < bestDistM) {
            bestDistM = d
            bestCumM = pt.cumulativeDistanceM
        }
    }
    return if (bestDistM <= maxOffRouteM) bestCumM else null
}
