package com.oemcluster.pro.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Android Donanım Sensör Toplayıcısı (400 Hz IMU + GNSS Doppler + 48 kHz Mikrofon + Işık Sensörü)
 * Tüm verileri sıfır gecikmeyle C++20 NDK motoruna (NativeTelemetryEngineBridge) aktarır.
 */
class AndroidHardwareSensorManager(
    private val context: Context,
    private val scope: CoroutineScope
) : SensorEventListener, LocationListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    private var lastAccelX = 0.0
    private var lastAccelY = 9.5
    private var lastAccelZ = 2.5

    private var lastGyroX = 0.0
    private var lastGyroY = 0.0
    private var lastGyroZ = 0.0

    private var themeOverrideMode: Int = 0 // 0: Auto Sensor, 1: Always Day, 2: Always Night
    private var lastAmbientLux: Float = 1800f
    private var audioCaptureJob: Job? = null

    // GNSS konum tabanlı hız işlemcisi (IMU ivmeölçer hıza asla entegre edilmez)
    private val speedProcessor = GpsSpeedometerProcessor()
    val stationaryDeadbandKmh: Double
        get() = speedProcessor.stationaryDeadbandKmh
    val maxAllowedGpsErrorMeters: Float
        get() = speedProcessor.maxAllowedGpsErrorMeters

    private var lastGnssHorizontalAccuracyM = 99.0
    private var visibleSatellites = 0
    private var usedSatellites = 0
    private var gnssStatusCallback: GnssStatus.Callback? = null
    private var gnssStarted = false

    fun updateGpsFilterConfig(stationaryDeadbandKmh: Double, maxAccuracyMeters: Float) {
        speedProcessor.updateConfig(stationaryDeadbandKmh, maxAccuracyMeters)
    }

    // 400 Hz IMU akışında ivmeölçer ana saat; jiroskop yalnızca son değeri günceller.
    // Böylece aynı örnek iki kez entegre edilmez (eski sürümdeki çift besleme hatası).
    private var lastImuFeedNanos = 0L

    /**
     * 400 Hz (2500 mikrosaniye örnekleme periyodu) IMU ve Işık sensörünü başlatır.
     */
    fun startImuAndLightSensors() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, 2500) // 400 Hz (2500 us)
        }
        gyroscope?.let {
            sensorManager.registerListener(this, it, 2500) // 400 Hz (2500 us)
        }
        lightSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    /**
     * Yüksek frekanslı GNSS (GPS_PROVIDER + FUSED_PROVIDER + GnssStatus) alıcısını başlatır.
     */
    @SuppressLint("MissingPermission")
    fun startGnssUpdates() {
        try {
            // Isınma sayaçları yalnızca ilk başlatmada sıfırlanır. onResume'da
            // tekrar çağrıldığında çalışan bir akışı baştan başlatmayız.
            if (!gnssStarted) {
                speedProcessor.reset()
                GpsSpeedMonitor.clear()
            }

            val gpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val fusedEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
            if (!gpsEnabled && !fusedEnabled) {
                // Sistem konum servisi kapalı: kayıt yapma, onResume'da yeniden dene.
                gnssStarted = false
                return
            }

            if (!gnssStarted) {
                // Her sağlayıcı ayrı denenir: biri ROM tarafından reddedilirse
                // diğerinin akışı ve idempotent başlatma durumu bozulmaz.
                var anyRegistered = false
                if (gpsEnabled && registerProviderUpdates(LocationManager.GPS_PROVIDER, 100L)) {
                    anyRegistered = true
                }
                if (fusedEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    registerProviderUpdates(LocationManager.FUSED_PROVIDER, 200L)
                ) {
                    anyRegistered = true
                }
                gnssStarted = anyRegistered
            }

            // Uydu sayısı yalnızca gösterge amaçlıdır; bazı ROM'larda yalnızca
            // "yaklaşık konum" izniyle bu kayıt SecurityException atar. Bu yüzden
            // konum akışını asla etkilemeyecek şekilde ayrı ele alınır.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && gnssStatusCallback == null) {
                try {
                    val callback = object : GnssStatus.Callback() {
                        override fun onSatelliteStatusChanged(status: GnssStatus) {
                            var visible = 0
                            var used = 0
                            for (i in 0 until status.satelliteCount) {
                                if (status.usedInFix(i)) {
                                    used++
                                    visible++
                                } else if (status.getCn0DbHz(i) > 18f) {
                                    visible++
                                }
                            }
                            visibleSatellites = visible
                            usedSatellites = used
                            NativeTelemetryEngineBridge.nativeUpdateGnssStatus(
                                usedSatellites,
                                lastGnssHorizontalAccuracyM
                            )
                        }
                    }
                    locationManager.registerGnssStatusCallback(
                        callback,
                        Handler(Looper.getMainLooper())
                    )
                    gnssStatusCallback = callback
                } catch (_: SecurityException) {
                    // Yalnızca yaklaşık konum izni var: uydu sayısı gösterilemez,
                    // Doppler hızı GPS_PROVIDER/FUSED üzerinden akmaya devam eder.
                    gnssStatusCallback = null
                } catch (_: Throwable) {
                    gnssStatusCallback = null
                }
            }
        } catch (_: SecurityException) {
            gnssStarted = false
            // İzin verilmediyse sessizce geç
        } catch (_: Throwable) {
            // Bazı üretici ROM'larında FUSED sağlayıcısı patlayabilir; GPS akışı devam eder.
        }
    }

    /**
     * 48 kHz Mikrofon Akustik FFT/HPS motor sesi dinleyicisini başlatır.
     */
    @SuppressLint("MissingPermission")
    fun startAcousticMicrophone48kHz() {
        if (audioCaptureJob?.isActive == true) return

        audioCaptureJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 48000
            val minBufSize = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(4096 * 4)

            val recorder = createBestAudioRecord(sampleRate, minBufSize) ?: return@launch

            val floatBuffer = FloatArray(1024)
            try {
                NativeTelemetryEngineBridge.nativeSetAcousticEnabled(true)
                recorder.startRecording()
                while (isActive) {
                    val readCount = recorder.read(
                        floatBuffer,
                        0,
                        floatBuffer.size,
                        AudioRecord.READ_BLOCKING
                    )
                    if (readCount > 0) {
                        NativeTelemetryEngineBridge.nativeIngestMicrophonePcm48kHz(
                            floatBuffer,
                            readCount
                        )
                    }
                }
            } finally {
                NativeTelemetryEngineBridge.nativeSetAcousticEnabled(false)
                try {
                    recorder.stop()
                } catch (_: Throwable) {
                }
                recorder.release()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRate: Int, minBufSize: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            try {
                val rec = AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_FLOAT,
                    minBufSize
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec
                }
                rec.release()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    fun stopAcousticMicrophone() {
        audioCaptureJob?.cancel()
        audioCaptureJob = null
    }

    fun stopAllSensors() {
        sensorManager.unregisterListener(this)
        try {
            locationManager.removeUpdates(this)
            gnssStatusCallback?.let { locationManager.unregisterGnssStatusCallback(it) }
        } catch (_: SecurityException) {
        } catch (_: Throwable) {
        }
        gnssStatusCallback = null
        gnssStarted = false
        stopAcousticMicrophone()
    }

    fun setThemeOverrideMode(mode: Int) {
        themeOverrideMode = mode
        try {
            NativeTelemetryEngineBridge.nativeUpdateAmbientLight(lastAmbientLux, mode)
        } catch (_: UnsatisfiedLinkError) {
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccelX = event.values[0].toDouble()
                lastAccelY = event.values[1].toDouble()
                lastAccelZ = event.values[2].toDouble()

                NativeTelemetryEngineBridge.nativeIngestImu400Hz(
                    timestampNanos = event.timestamp,
                    axPhone = lastAccelX,
                    ayPhone = lastAccelY,
                    azPhone = lastAccelZ,
                    gxPhone = lastGyroX,
                    gyPhone = lastGyroY,
                    gzPhone = lastGyroZ
                )
            }
            Sensor.TYPE_GYROSCOPE -> {
                // Jiroskop yalnızca önbelleği günceller; native örneklemeyi ivmeölçer
                // zaman damgası sürer. Böylece aynı örnek iki kez entegre edilmez.
                lastGyroX = event.values[0].toDouble()
                lastGyroY = event.values[1].toDouble()
                lastGyroZ = event.values[2].toDouble()
            }
            Sensor.TYPE_LIGHT -> {
                val lux = event.values[0]
                lastAmbientLux = lux
                NativeTelemetryEngineBridge.nativeUpdateAmbientLight(lux, themeOverrideMode)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun registerProviderUpdates(provider: String, intervalMs: Long): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val request = LocationRequest.Builder(intervalMs)
                    .setMinUpdateIntervalMillis(0L)
                    .setMaxUpdateDelayMillis(0L)
                    .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                    .build()
                locationManager.requestLocationUpdates(
                    provider,
                    request,
                    context.mainExecutor,
                    this
                )
            } else {
                locationManager.requestLocationUpdates(
                    provider,
                    intervalMs,
                    0f,
                    this,
                    Looper.getMainLooper()
                )
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Saf GPS Speedometer konumu işleyici (IMU ivmeölçerden tamamen bağımsız):
     * - Doğrudan donanım GNSS Doppler hızını (location.speed) birincil kaynak alır.
     * - Doppler yoksa aynı sağlayıcı içinde dt >= 0.35 s için Haversine/dt yedeği kullanır.
     * - İç mekân / park drift'ini süzüp temiz hız ve yön vektörünü C++ motora iletir.
     */
    override fun onLocationChanged(location: Location) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val rawLocNs = location.elapsedRealtimeNanos
        // Bazı OEM ROM'lar elapsedRealtimeNanos'a farklı saat tabanı koyabilir;
        // 60 s üzeri farkta yerel SystemClock tabanına dönerek sahte yaş reddini önleriz.
        val locNanos = if (rawLocNs > 0L && abs(nowNs - rawLocNs) < 60_000_000_000L) {
            rawLocNs
        } else {
            nowNs
        }

        val horizAcc = if (location.hasAccuracy()) location.accuracy.toDouble() else 99.0
        lastGnssHorizontalAccuracyM = horizAcc

        val hasSpeedAcc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasSpeedAccuracy()
        val speedAcc = if (hasSpeedAcc) location.speedAccuracyMetersPerSecond.toDouble() else 0.0

        val sample = LocationFixSample(
            latitudeDeg = location.latitude,
            longitudeDeg = location.longitude,
            accuracyM = horizAcc,
            hasSpeed = location.hasSpeed(),
            speedMs = if (location.hasSpeed()) location.speed.toDouble() else 0.0,
            hasSpeedAccuracy = hasSpeedAcc,
            speedAccuracyMs = speedAcc,
            hasBearing = location.hasBearing(),
            bearingDeg = if (location.hasBearing()) location.bearing.toDouble() else 0.0,
            elapsedNanos = locNanos,
            provider = location.provider ?: "",
            hasAltitude = location.hasAltitude(),
            altitudeM = if (location.hasAltitude()) location.altitude else 0.0,
            verticalAccuracyM = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                location.hasVerticalAccuracy()
            ) {
                location.verticalAccuracyMeters.toDouble()
            } else {
                0.0
            },
            satelliteCount = usedSatellites
        )

        val snapshot = speedProcessor.onLocationFix(sample, nowElapsedNanos = nowNs)
        GpsSpeedMonitor.publish(snapshot, nowElapsedNanos = nowNs)
        if (snapshot.accepted) {
            NativeTelemetryEngineBridge.nativeIngestGnssDoppler(
                timestampNanos = locNanos,
                vNorthMs = snapshot.vNorthMs,
                vEastMs = snapshot.vEastMs,
                vDownMs = 0.0,
                speedAccuracyMs = snapshot.speedAccuracyMs,
                gnssLagSec = snapshot.fixAgeSec.coerceIn(0.0, 1.5)
            )
        }
        NativeTelemetryEngineBridge.nativeUpdateGnssStatus(usedSatellites, horizAcc)
    }

    /**
     * 120 Hz çerçeve döngüsünden çağrılır: gösterge hızını yumuşatır ve
     * HUD/panel için güncel değeri yayınlar. Konum fix'i beklenmez; böylece
     * 1 Hz GNSS akışında bile ibre/HUD akıcı kalır.
     */
    fun stepGpsDisplay(nowElapsedNanos: Long): GpsSpeedometerSnapshot {
        val snapshot = speedProcessor.stepDisplay(nowElapsedNanos)
        GpsSpeedMonitor.publish(snapshot, nowElapsedNanos)
        return snapshot
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
}

