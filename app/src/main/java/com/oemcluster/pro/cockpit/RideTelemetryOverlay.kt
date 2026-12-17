package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.driveShiftWindow
import com.oemcluster.pro.domain.DriveMode
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

@Stable
class RideTelemetryHistoryBuffer(private val capacity: Int = 48) {
    private val rpmSamples = FloatArray(capacity)
    private val speedSamples = FloatArray(capacity)
    private val leanSamples = FloatArray(capacity)
    private val latGSamples = FloatArray(capacity)
    private val lonGSamples = FloatArray(capacity)
    var count by mutableIntStateOf(0)
        private set
    private var head = 0
    var peakG by mutableStateOf(0f)
        private set
    var peakLeanAbs by mutableStateOf(0f)
        private set

    fun push(t: UnifiedTelemetryState, scaleMaxSpeedKmh: Float) {
        val rpmN = t.normalizedRpmRatio.toFloat().coerceIn(0f, 1f)
        val spdN = (t.displayedSpeedKmh.toFloat() / scaleMaxSpeedKmh.coerceAtLeast(160f)).coerceIn(0f, 1f)
        val leanDeg = t.leanAngleDeg.toFloat()
        val lat = t.lateralG.toFloat()
        val lon = t.longitudinalG.toFloat()
        rpmSamples[head] = rpmN
        speedSamples[head] = spdN
        leanSamples[head] = ((leanDeg + 60f) / 120f).coerceIn(0f, 1f)
        latGSamples[head] = lat
        lonGSamples[head] = lon
        head = (head + 1) % capacity
        if (count < capacity) count++
        val totalG = hypot(lat, lon)
        if (totalG > peakG) peakG = totalG
        if (abs(leanDeg) > peakLeanAbs) peakLeanAbs = abs(leanDeg)
    }

    fun chronologicalIndex(i: Int): Int {
        val start = if (count < capacity) 0 else head
        return (start + i) % capacity
    }

    fun rpmAt(i: Int) = rpmSamples[chronologicalIndex(i)]
    fun speedAt(i: Int) = speedSamples[chronologicalIndex(i)]
    fun leanAt(i: Int) = leanSamples[chronologicalIndex(i)]
    fun latGAt(i: Int) = latGSamples[chronologicalIndex(i)]
    fun lonGAt(i: Int) = lonGSamples[chronologicalIndex(i)]
}

/**
 * SÜRÜŞ -> MotoGP Pro Canlı Telemetri HUD'ı:
 * Yalnızca `TELEMETRİ` anahtarı açıldığında alt şeridin üzerinde şeffaf yüzer katman olarak görünür;
 * varsayılan görünümde saf 1:1 OEM kadranı bozulmaz.
 */
@Composable
fun RideTelemetryOverlay(
    telemetry: UnifiedTelemetryState,
    scaleMaxSpeedKmh: Float,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buffer = remember { RideTelemetryHistoryBuffer(48) }
    var sampleTick by remember { mutableIntStateOf(0) }
    val prefs by AppPreferencesRepository.state.collectAsState()
    val activeDriveMode = DriveMode.fromName(prefs.driveMode)
    val latestTelemetry by rememberUpdatedState(telemetry)
    val latestMaxSpeed by rememberUpdatedState(scaleMaxSpeedKmh)
    var tcLevel by remember { mutableIntStateOf(3) }
    var absLevel by remember { mutableIntStateOf(2) }
    var wheelieOn by remember { mutableStateOf(true) }
    var quickShifterOn by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        while (true) {
            buffer.push(latestTelemetry, latestMaxSpeed)
            sampleTick++
            delay(120L)
        }
    }

    // Son güncel telemetriyi sampleTick ile birleştir
    val frontTireTempC = remember(sampleTick, telemetry.displayedSpeedKmh, telemetry.lateralG) {
        (34f + abs(telemetry.lateralG.toFloat()) * 32f + (telemetry.displayedSpeedKmh.toFloat() / 220f) * 26f).coerceIn(28f, 108f)
    }
    val rearTireTempC = remember(sampleTick, telemetry.normalizedRpmRatio, telemetry.lateralG) {
        (38f + telemetry.normalizedRpmRatio.toFloat() * 36f + abs(telemetry.lateralG.toFloat()) * 28f).coerceIn(30f, 118f)
    }
    val brakeLoadRatio = remember(telemetry.longitudinalG) {
        ((-telemetry.longitudinalG.toFloat()).coerceIn(0f, 1.4f) / 1.4f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(scheme.bg.copy(alpha = 0.90f), CutCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .border(1.dp, scheme.line, CutCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Üst şerit: 3-Kanallı Osiloskop + Pro G-G Sürtünme Dairesi + Lastik/Fren Termal Tahmini
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1) 3-Kanallı Canlı Osiloskop
            Column(
                modifier = Modifier
                    .weight(1.45f)
                    .fillMaxHeight()
                    .background(scheme.panel, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .padding(8.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("3-KANAL CANLI OSİLOSKOP", style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
                    Text("RPM · HIZ · YATIŞ", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                }
                Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)) {
                    @Suppress("UNUSED_EXPRESSION")
                    sampleTick
                    val n = buffer.count
                    for (r in 1..3) {
                        val y = size.height * (r / 4f)
                        drawLine(scheme.line.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 1f)
                    }
                    if (n >= 2) {
                        fun drawTrace(col: Color, selector: (Int) -> Float) {
                            val p = Path()
                            for (i in 0 until n) {
                                val x = (i.toFloat() / (n - 1).coerceAtLeast(1)) * size.width
                                val y = size.height * (1f - selector(i).coerceIn(0f, 1f))
                                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                            }
                            drawPath(p, col, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                        }
                        drawTrace(scheme.red) { buffer.rpmAt(it) }
                        drawTrace(scheme.cyan) { buffer.speedAt(it) }
                        drawTrace(scheme.amber) { buffer.leanAt(it) }
                    }
                }
            }

            // 2) Pro G-G Tutunma Dairesi (24-İz)
            Column(
                modifier = Modifier
                    .weight(0.75f)
                    .fillMaxHeight()
                    .background(scheme.panel, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("PİK ${"%.2f".format(buffer.peakG)}G · ${buffer.peakLeanAbs.roundToInt()}°", style = CockpitTokens.monoMicro, color = scheme.cyan, maxLines = 1)
                Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    @Suppress("UNUSED_EXPRESSION")
                    sampleTick
                    val r = (minOf(size.width, size.height) * 0.44f).coerceAtLeast(14f)
                    val c = Offset(size.width * 0.5f, size.height * 0.52f)
                    listOf(0.33f, 0.67f, 1f).forEach { ring ->
                        drawCircle(scheme.line, r * ring, c, style = Stroke(1f))
                    }
                    drawLine(scheme.line.copy(alpha = 0.65f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
                    drawLine(scheme.line.copy(alpha = 0.65f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)
                    val n = buffer.count
                    val start = max(0, n - 24)
                    for (i in start until n) {
                        val age = (i - start + 1f) / (n - start).coerceAtLeast(1)
                        val px = c.x + (buffer.latGAt(i).coerceIn(-1.5f, 1.5f) / 1.5f) * r
                        val py = c.y - (buffer.lonGAt(i).coerceIn(-1.5f, 1.5f) / 1.5f) * r
                        drawCircle(scheme.cyan.copy(alpha = 0.15f + 0.85f * age), if (i == n - 1) 4.dp.toPx() else 2.2.dp.toPx(), Offset(px, py))
                    }
                }
            }

            // 3) Lastik & Fren Termal Tahmin Modülü
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .background(scheme.panel, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("TERMAL TAHMİN (F / R)", style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TireThermalChip("ÖN", frontTireTempC, scheme, Modifier.weight(1f))
                    TireThermalChip("ARKA", rearTireTempC, scheme, Modifier.weight(1f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("FREN DİSK YÜKÜ", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                        Text("${(brakeLoadRatio * 100f).roundToInt()}%", style = CockpitTokens.monoMicro.live(), color = if (brakeLoadRatio > 0.6f) scheme.red else scheme.amber, maxLines = 1)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(8.dp).background(scheme.panelRaised).border(1.dp, scheme.line)) {
                        Box(modifier = Modifier.fillMaxWidth(brakeLoadRatio.coerceIn(0.03f, 1f)).fillMaxHeight().background(Brush.horizontalGradient(listOf(scheme.amber, scheme.red))))
                    }
                }
            }
        }

        // Alt şerit: İnteraktif MotoGP Switchgear (MOD / TC / ABS / WC / QS + KAPAT)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwitchgearChip("MOD", activeDriveMode.title, scheme.amber, scheme, Modifier.weight(1f)) {
                haptics?.play(HapticEvent.DETENT_STEP)
                val allModes = DriveMode.entries
                val next = allModes[(activeDriveMode.ordinal + 1) % allModes.size]
                AppPreferencesRepository.update { it.copy(driveMode = next.name) }
                NativeTelemetryEngineBridge.applyDriveMode(next.resolve(prefs.driveShiftWindow))
            }
            SwitchgearChip("TC", "$tcLevel/8", scheme.cyan, scheme, Modifier.weight(1f)) {
                haptics?.play(HapticEvent.DETENT_STEP)
                tcLevel = (tcLevel % 8) + 1
            }
            SwitchgearChip("ABS", "KADEME $absLevel", scheme.green, scheme, Modifier.weight(1f)) {
                haptics?.play(HapticEvent.DETENT_STEP)
                absLevel = (absLevel % 3) + 1
            }
            SwitchgearChip("WC", if (wheelieOn) "AÇIK" else "KAPALI", if (wheelieOn) scheme.amber else scheme.dimInk, scheme, Modifier.weight(1f)) {
                haptics?.play(HapticEvent.DETENT_STEP)
                wheelieOn = !wheelieOn
            }
            SwitchgearChip("QS", if (quickShifterOn) "UP/DN" else "KAPALI", if (quickShifterOn) scheme.cyan else scheme.dimInk, scheme, Modifier.weight(1f)) {
                haptics?.play(HapticEvent.DETENT_STEP)
                quickShifterOn = !quickShifterOn
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .width(86.dp)
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.red, CutCornerShape(4.dp))
                    .clickable(role = Role.Button) {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        onClose()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("GİZLE", style = CockpitTokens.railLabel.copy(fontWeight = FontWeight.Bold), color = scheme.red, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TireThermalChip(label: String, tempC: Float, scheme: TftColorScheme, modifier: Modifier = Modifier) {
    val col = when {
        tempC >= 85f -> scheme.red
        tempC >= 55f -> scheme.amber
        else -> scheme.cyan
    }
    Row(
        modifier = modifier
            .background(col.copy(alpha = 0.14f), CutCornerShape(3.dp))
            .border(1.dp, col, CutCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
        Text("${tempC.roundToInt()}°C", style = CockpitTokens.monoMicro.live(), color = col, maxLines = 1)
    }
}

@Composable
private fun SwitchgearChip(
    title: String,
    value: String,
    accent: Color,
    scheme: TftColorScheme,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .background(scheme.panel, CutCornerShape(4.dp))
            .border(1.dp, accent.copy(alpha = 0.65f), CutCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
        Text(value, style = CockpitTokens.railLabel.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1, softWrap = false)
    }
}
