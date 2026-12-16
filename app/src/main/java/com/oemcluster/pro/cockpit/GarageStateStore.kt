package com.oemcluster.pro.cockpit

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.domain.BikeMechanicalProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val garageExportJson = Json { prettyPrint = true; encodeDefaults = true }

@Immutable
@Serializable
data class MaintenanceTaskItem(
    val id: String,
    val title: String,
    val intervalKm: Double,
    val lastDoneOdoKm: Double = 0.0,
)

@Immutable
@Serializable
data class FuelFillEntry(
    val id: String,
    val dateLabel: String,
    val liters: Double,
    val odometerKm: Double,
    val computedLPer100: Double,
)

@Immutable
@Serializable
data class TripArchiveEntry(
    val id: String,
    val title: String,
    val dateLabel: String,
    val distanceKm: Double,
    val durationSec: Int,
    val avgSpeedKmh: Int,
    val peakSpeedKmh: Int,
    val peakLeanDeg: Int,
)

@Immutable
@Serializable
data class GarageStateSnapshot(
    val tasks: List<MaintenanceTaskItem> = defaultMaintenanceTasks(),
    val fuelLogs: List<FuelFillEntry> = emptyList(),
    val trips: List<TripArchiveEntry> = defaultSampleTrips(),
)

fun defaultMaintenanceTasks(): List<MaintenanceTaskItem> = listOf(
    MaintenanceTaskItem("oil", "Motor Yağı", 5_000.0, 0.0),
    MaintenanceTaskItem("filter", "Yağ Filtresi", 5_000.0, 0.0),
    MaintenanceTaskItem("chain", "Zincir Bakım & Gergi", 1_000.0, 0.0),
    MaintenanceTaskItem("tires", "Ön / Arka Lastik Diş", 12_000.0, 0.0),
    MaintenanceTaskItem("pads", "Fren Balataları", 10_000.0, 0.0),
    MaintenanceTaskItem("brake_fluid", "Fren Hidroliği DOT4", 15_000.0, 0.0),
    MaintenanceTaskItem("plugs_air", "Buji & Hava Filtresi", 12_000.0, 0.0),
    MaintenanceTaskItem("valve", "Ağır Bakım / Supap", 24_000.0, 0.0),
)

fun defaultSampleTrips(): List<TripArchiveEntry> = listOf(
    TripArchiveEntry("trip_sile", "Şile Viraj Etabı", "2026-12-12", 84.6, 4620, 66, 158, 44),
    TripArchiveEntry("trip_uludag", "Uludağ Tırmanış", "2026-12-08", 61.2, 3480, 63, 134, 41),
    TripArchiveEntry("trip_istpark", "İstanbul Park Pist", "2026-11-29", 37.4, 1080, 125, 264, 52),
)

fun markMaintenanceDone(
    tasks: List<MaintenanceTaskItem>,
    taskId: String,
    currentOdoKm: Double,
): List<MaintenanceTaskItem> {
    val safeOdo = currentOdoKm.coerceAtLeast(0.0)
    return tasks.map { task ->
        if (task.id == taskId) task.copy(lastDoneOdoKm = safeOdo) else task
    }
}

fun appendFuelFill(
    logs: List<FuelFillEntry>,
    liters: Double,
    currentOdoKm: Double,
    dateLabel: String,
    fallbackAvgL100: Double,
): List<FuelFillEntry> {
    val safeLiters = liters.coerceIn(0.5, 45.0)
    val safeOdo = currentOdoKm.coerceAtLeast(0.0)
    val prev = logs.firstOrNull()
    val kmDelta = if (prev != null) (safeOdo - prev.odometerKm) else 0.0
    val consumption = if (kmDelta >= 10.0) {
        ((safeLiters / kmDelta) * 100.0).coerceIn(1.5, 22.0)
    } else {
        fallbackAvgL100.coerceIn(1.5, 22.0)
    }
    val entry = FuelFillEntry(
        id = "fill_${System.currentTimeMillis()}_${logs.size}",
        dateLabel = dateLabel,
        liters = safeLiters,
        odometerKm = safeOdo,
        computedLPer100 = consumption,
    )
    return listOf(entry) + logs.take(29)
}

fun estimateDteKm(fuelRatio: Float, tankLiters: Double, avgLPer100: Double): Int {
    val ratio = fuelRatio.coerceIn(0f, 1f).toDouble()
    val safeTank = tankLiters.coerceIn(4.0, 40.0)
    val safeAvg = avgLPer100.coerceIn(1.5, 22.0)
    val remainingLiters = safeTank * ratio
    return ((remainingLiters / safeAvg) * 100.0).roundToInt().coerceAtLeast(0)
}

fun exportTripAsGpx(trip: TripArchiveEntry): String {
    val pts = listOf(
        41.0082 to 28.9784,
        41.0640 to 29.1850,
        41.1520 to 29.4200,
    )
    val trkpts = pts.joinToString("\n") { (lat, lon) ->
        String.format(Locale.US, "      <trkpt lat=\"%.4f\" lon=\"%.4f\"><ele>120.0</ele></trkpt>", lat, lon)
    }
    return """<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="MotoCross v7.0.0">
  <metadata><name>${trip.title}</name><time>${trip.dateLabel}T10:00:00Z</time></metadata>
  <trk><name>${trip.title}</name><trkseg>
$trkpts
  </trkseg></trk>
</gpx>"""
}

fun exportTripAsCsv(trip: TripArchiveEntry): String =
    "id,title,date,distance_km,duration_sec,avg_kmh,peak_kmh,peak_lean_deg\n" +
        String.format(
            Locale.US,
            "%s,%s,%s,%.1f,%d,%d,%d,%d\n",
            trip.id,
            trip.title.replace(",", " "),
            trip.dateLabel,
            trip.distanceKm,
            trip.durationSec,
            trip.avgSpeedKmh,
            trip.peakSpeedKmh,
            trip.peakLeanDeg,
        )

fun exportTripAsJson(trip: TripArchiveEntry): String =
    garageExportJson.encodeToString(trip)

fun matchBestGaugeSkinForBike(
    bike: BikeMechanicalProfile,
    catalog: List<DeclarativeGaugeSpec>,
): Int? {
    val tokens = bike.modelName.lowercase().split(' ', '-', '/', '(', ')')
        .filter { it.length >= 3 }
    val sameBrand = catalog.mapIndexed { idx, spec -> idx to spec }
        .filter { (_, spec) -> spec.brand.equals(bike.brand, ignoreCase = true) }
    if (sameBrand.isEmpty()) return null
    val best = sameBrand.maxByOrNull { (_, spec) ->
        val name = "${spec.modelName} ${spec.skinId}".lowercase()
        tokens.count { tok -> name.contains(tok) }
    }
    return best?.first
}

/** `GARAJ` kalıcı deposu (SharedPreferences + Kotlin Serialization). */
class GaragePreferencesStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }
    private val _snapshot = MutableStateFlow(load())
    val snapshot: StateFlow<GarageStateSnapshot> = _snapshot.asStateFlow()

    private fun load(): GarageStateSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return GarageStateSnapshot()
        return runCatching { json.decodeFromString<GarageStateSnapshot>(raw) }
            .getOrElse { GarageStateSnapshot() }
    }

    private fun save(next: GarageStateSnapshot) {
        _snapshot.value = next
        prefs.edit().putString(KEY_SNAPSHOT, json.encodeToString(next)).apply()
    }

    fun markTaskDone(taskId: String, odoKm: Double) {
        val cur = _snapshot.value
        save(cur.copy(tasks = markMaintenanceDone(cur.tasks, taskId, odoKm)))
    }

    fun addFuelFill(liters: Double, odoKm: Double, dateLabel: String, fallbackAvgL100: Double) {
        val cur = _snapshot.value
        save(cur.copy(fuelLogs = appendFuelFill(cur.fuelLogs, liters, odoKm, dateLabel, fallbackAvgL100)))
    }

    companion object {
        private const val PREFS_NAME = "motocross_v7_garage"
        private const val KEY_SNAPSHOT = "garage_snapshot_json"
    }
}
