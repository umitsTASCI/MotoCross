package com.oemcluster.pro.catalog

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CurveSample(
    val point: CustomPathPoint,
    val tangentX: Float,
    val tangentY: Float,
    val fraction: Float,
)

fun presetCurvePoints(preset: CustomCurvePreset): List<CustomPathPoint> = when (preset) {
    CustomCurvePreset.HOCKEY_STICK -> listOf(
        CustomPathPoint(0.04f, 0.92f),
        CustomPathPoint(0.04f, 0.50f),
        CustomPathPoint(0.09f, 0.22f),
        CustomPathPoint(0.25f, 0.14f),
        CustomPathPoint(0.96f, 0.14f),
    )
    CustomCurvePreset.KAWASAKI_SWORD -> listOf(
        CustomPathPoint(0.04f, 0.88f),
        CustomPathPoint(0.28f, 0.42f),
        CustomPathPoint(0.48f, 0.18f),
        CustomPathPoint(0.96f, 0.18f),
    )
    CustomCurvePreset.BMW_K67_RAMP -> listOf(
        CustomPathPoint(0.04f, 0.90f),
        CustomPathPoint(0.14f, 0.30f),
        CustomPathPoint(0.28f, 0.16f),
        CustomPathPoint(0.96f, 0.16f),
    )
    CustomCurvePreset.YAMAHA_L_BEND -> listOf(
        CustomPathPoint(0.04f, 0.84f),
        CustomPathPoint(0.20f, 0.84f),
        CustomPathPoint(0.34f, 0.24f),
        CustomPathPoint(0.96f, 0.20f),
    )
    CustomCurvePreset.APRILIA_BOOMERANG -> listOf(
        CustomPathPoint(0.04f, 0.82f),
        CustomPathPoint(0.18f, 0.38f),
        CustomPathPoint(0.44f, 0.16f),
        CustomPathPoint(0.74f, 0.14f),
        CustomPathPoint(0.96f, 0.26f),
    )
    CustomCurvePreset.CUSTOM_NODES -> listOf(
        CustomPathPoint(0.06f, 0.82f),
        CustomPathPoint(0.28f, 0.34f),
        CustomPathPoint(0.62f, 0.18f),
        CustomPathPoint(0.94f, 0.22f),
    )
}

fun resolveEffectiveCurvePoints(layer: CustomCanvasLayer): List<CustomPathPoint> {
    val raw = if (layer.pathPoints.size >= 2) layer.pathPoints else presetCurvePoints(layer.pathPreset)
    return raw.map { CustomPathPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
}

fun evaluateCatmullRomCurve(
    controlPoints: List<CustomPathPoint>,
    subdivisionsPerSegment: Int = 10,
): List<CustomPathPoint> {
    if (controlPoints.isEmpty()) return emptyList()
    if (controlPoints.size == 1) return listOf(CustomPathPoint(controlPoints[0].x.coerceIn(0f, 1f), controlPoints[0].y.coerceIn(0f, 1f)))
    val steps = subdivisionsPerSegment.coerceIn(2, 32)
    if (controlPoints.size == 2) {
        val a = controlPoints[0]
        val b = controlPoints[1]
        return (0..steps).map { i ->
            val t = i.toFloat() / steps
            CustomPathPoint(
                (a.x + (b.x - a.x) * t).coerceIn(0f, 1f),
                (a.y + (b.y - a.y) * t).coerceIn(0f, 1f),
            )
        }
    }

    val out = ArrayList<CustomPathPoint>((controlPoints.size - 1) * steps + 1)
    for (i in 0 until controlPoints.lastIndex) {
        val p0 = controlPoints[(i - 1).coerceAtLeast(0)]
        val p1 = controlPoints[i]
        val p2 = controlPoints[i + 1]
        val p3 = controlPoints[(i + 2).coerceAtMost(controlPoints.lastIndex)]
        val startStep = if (i == 0) 0 else 1
        for (s in startStep..steps) {
            val t = s.toFloat() / steps
            val t2 = t * t
            val t3 = t2 * t
            val x = 0.5f * (
                (2f * p1.x) +
                    (-p0.x + p2.x) * t +
                    (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
                    (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3
                )
            val y = 0.5f * (
                (2f * p1.y) +
                    (-p0.y + p2.y) * t +
                    (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
                    (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3
                )
            out.add(CustomPathPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)))
        }
    }
    return out
}

fun sampleCurveUniformly(
    points: List<CustomPathPoint>,
    sampleCount: Int,
): List<CurveSample> {
    if (points.size < 2 || sampleCount <= 0) return emptyList()
    val count = sampleCount.coerceAtLeast(2)
    val cumulative = FloatArray(points.size)
    var totalLen = 0f
    for (i in 1 until points.size) {
        val d = hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        totalLen += d
        cumulative[i] = totalLen
    }
    if (totalLen < 1e-5f) {
        val p = points.first()
        return (0 until count).map { idx ->
            CurveSample(p, 1f, 0f, idx.toFloat() / (count - 1).coerceAtLeast(1))
        }
    }

    val samples = ArrayList<CurveSample>(count)
    var segIdx = 0
    for (i in 0 until count) {
        val frac = i.toFloat() / (count - 1).coerceAtLeast(1)
        val targetDist = frac * totalLen
        while (segIdx < points.lastIndex - 1 && cumulative[segIdx + 1] < targetDist) {
            segIdx++
        }
        val d0 = cumulative[segIdx]
        val d1 = cumulative[segIdx + 1]
        val segLen = (d1 - d0).coerceAtLeast(1e-6f)
        val localT = ((targetDist - d0) / segLen).coerceIn(0f, 1f)
        val a = points[segIdx]
        val b = points[segIdx + 1]
        val px = (a.x + (b.x - a.x) * localT).coerceIn(0f, 1f)
        val py = (a.y + (b.y - a.y) * localT).coerceIn(0f, 1f)
        val dx = b.x - a.x
        val dy = b.y - a.y
        val norm = hypot(dx, dy).coerceAtLeast(1e-5f)
        samples.add(
            CurveSample(
                point = CustomPathPoint(px, py),
                tangentX = dx / norm,
                tangentY = dy / norm,
                fraction = frac,
            ),
        )
    }
    return samples
}

fun lerpArgbColor(startHex: Long, endHex: Long, t: Float): Long {
    val f = t.coerceIn(0f, 1f)
    val sa = ((startHex ushr 24) and 0xFFL).toFloat()
    val sr = ((startHex ushr 16) and 0xFFL).toFloat()
    val sg = ((startHex ushr 8) and 0xFFL).toFloat()
    val sb = (startHex and 0xFFL).toFloat()
    val ea = ((endHex ushr 24) and 0xFFL).toFloat()
    val er = ((endHex ushr 16) and 0xFFL).toFloat()
    val eg = ((endHex ushr 8) and 0xFFL).toFloat()
    val eb = (endHex and 0xFFL).toFloat()
    val a = (sa + (ea - sa) * f).roundToInt().coerceIn(0, 255).toLong()
    val r = (sr + (er - sr) * f).roundToInt().coerceIn(0, 255).toLong()
    val g = (sg + (eg - sg) * f).roundToInt().coerceIn(0, 255).toLong()
    val b = (sb + (eb - sb) * f).roundToInt().coerceIn(0, 255).toLong()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

fun hsvToArgbHex(h: Float, s: Float, v: Float): Long {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val valComp = v.coerceIn(0f, 1f)
    val c = valComp * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = valComp - c
    val (rf, gf, bf) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
    val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
    val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
    return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
}

fun argbHexToHsv(hex: Long): Triple<Float, Float, Float> {
    val r = ((hex ushr 16) and 0xFFL).toFloat() / 255f
    val g = ((hex ushr 8) and 0xFFL).toFloat() / 255f
    val b = (hex and 0xFFL).toFloat() / 255f
    val cMax = max(r, max(g, b))
    val cMin = min(r, min(g, b))
    val delta = cMax - cMin
    val h = when {
        delta < 1e-5f -> 0f
        cMax == r -> 60f * (((g - b) / delta) % 6f)
        cMax == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (cMax < 1e-5f) 0f else delta / cMax
    return Triple(h, s, cMax)
}

fun parseHexColorOrNull(raw: String): Long? {
    val cleaned = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (cleaned.length != 6 && cleaned.length != 8) return null
    val parsed = cleaned.toLongOrNull(16) ?: return null
    return if (cleaned.length == 6) (0xFFL shl 24) or parsed else parsed
}
