package com.oemcluster.pro.cockpit

import com.oemcluster.pro.catalog.CustomCanvasLayer
import kotlin.math.abs
import kotlin.math.roundToInt

data class SnapResult(
    val xPct: Float,
    val yPct: Float,
    val verticalGuides: List<Float> = emptyList(),
    val horizontalGuides: List<Float> = emptyList(),
)

/**
 * Tuval merkezi (%50), komşu görünür katmanların merkez/kenarları ve %5 ızgara
 * için akıllı mıknatıs hizalama motoru.
 */
fun computeSmartSnap(
    dragged: CustomCanvasLayer,
    targetXPct: Float,
    targetYPct: Float,
    allLayers: List<CustomCanvasLayer>,
    snapToGrid: Boolean,
    tolerancePct: Float = 1.2f,
): SnapResult {
    val halfW = dragged.widthPct * 0.5f
    val halfH = dragged.heightPct * 0.5f

    val xTargets = ArrayList<Float>(16)
    val yTargets = ArrayList<Float>(16)
    xTargets.add(50f)
    yTargets.add(50f)

    for (other in allLayers) {
        if (other.id == dragged.id || !other.visible) continue
        val ow = other.widthPct * 0.5f
        val oh = other.heightPct * 0.5f
        xTargets.add(other.xPct)
        xTargets.add(other.xPct - ow)
        xTargets.add(other.xPct + ow)
        yTargets.add(other.yPct)
        yTargets.add(other.yPct - oh)
        yTargets.add(other.yPct + oh)
    }

    var snappedX = targetXPct.coerceIn(0f, 100f)
    var bestXDist = tolerancePct
    var guideX: Float? = null
    val xAnchors = listOf(0f, -halfW, halfW)
    for (t in xTargets) {
        for (offset in xAnchors) {
            val candCenter = t - offset
            val d = abs(targetXPct - candCenter)
            if (d <= bestXDist) {
                bestXDist = d
                snappedX = candCenter.coerceIn(0f, 100f)
                guideX = t
            }
        }
    }
    if (guideX == null && snapToGrid) {
        val gridX = (targetXPct / 5f).roundToInt() * 5f
        if (abs(targetXPct - gridX) <= tolerancePct) {
            snappedX = gridX.coerceIn(0f, 100f)
            guideX = gridX
        }
    }

    var snappedY = targetYPct.coerceIn(0f, 100f)
    var bestYDist = tolerancePct
    var guideY: Float? = null
    val yAnchors = listOf(0f, -halfH, halfH)
    for (t in yTargets) {
        for (offset in yAnchors) {
            val candCenter = t - offset
            val d = abs(targetYPct - candCenter)
            if (d <= bestYDist) {
                bestYDist = d
                snappedY = candCenter.coerceIn(0f, 100f)
                guideY = t
            }
        }
    }
    if (guideY == null && snapToGrid) {
        val gridY = (targetYPct / 5f).roundToInt() * 5f
        if (abs(targetYPct - gridY) <= tolerancePct) {
            snappedY = gridY.coerceIn(0f, 100f)
            guideY = gridY
        }
    }

    return SnapResult(
        xPct = snappedX,
        yPct = snappedY,
        verticalGuides = listOfNotNull(guideX),
        horizontalGuides = listOfNotNull(guideY),
    )
}

/**
 * Merkez odaklı `graphicsLayer(scaleX/scaleY, translationX/translationY)` altındaki
 * ekran dokunuşunu 0..100 tuval yüzdesine geri projekte eder.
 */
fun unprojectCanvasTouch(
    touchX: Float,
    touchY: Float,
    canvasW: Float,
    canvasH: Float,
    zoomScale: Float,
    panOffsetX: Float,
    panOffsetY: Float,
): Pair<Float, Float> {
    val safeW = canvasW.coerceAtLeast(1f)
    val safeH = canvasH.coerceAtLeast(1f)
    val safeZoom = zoomScale.coerceIn(0.25f, 16f)
    val cx = safeW * 0.5f
    val cy = safeH * 0.5f
    val localX = (touchX - cx - panOffsetX) / safeZoom + cx
    val localY = (touchY - cy - panOffsetY) / safeZoom + cy
    val xPct = ((localX / safeW) * 100f).coerceIn(0f, 100f)
    val yPct = ((localY / safeH) * 100f).coerceIn(0f, 100f)
    return xPct to yPct
}
