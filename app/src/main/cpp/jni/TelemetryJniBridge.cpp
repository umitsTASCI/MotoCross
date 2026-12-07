#include <jni.h>
#include <atomic>
#include <mutex>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include "../kalman/MountCalibrator.hpp"
#include "../kalman/StrapdownINS15StateEKF.hpp"
#include "../acoustic/AcousticFftRpmDetector.hpp"
#include "../physics/VirtualEcuPhysicsEngine.hpp"
#include "TelemetryPack.hpp"
#include "motocross.h"

namespace {

constexpr jsize TELEMETRY_PACK_SIZE = 46;
constexpr jsize CLUSTER_PACK_SIZE = 32;
constexpr jsize SHADOW_STATS_SIZE = 18;
constexpr jsize SHADOW_HISTOGRAM_SIZE = 92;
constexpr int SHADOW_RING_ROWS = 4096;
constexpr int SHADOW_RING_WIDTH = 16;

// docs/SHADOW_MODE.md §1.4, §1.6 ve §3.1: ısınma, dt zarfı, watchdog eşiği ve
// halka kadansı. Eşikler büyütülmez; arm64 ölçümü ayrı bir QA adımıdır.
constexpr double SHADOW_WARMUP_SECONDS = 2.0;
constexpr double SHADOW_MAX_FRAME_DT_SEC = 0.050;
constexpr double SHADOW_STEP_BUDGET_US = 200.0;
constexpr uint32_t SHADOW_WATCHDOG_WINDOW = 1000;
constexpr double SHADOW_SLOW_STEP_RATE = 0.01;
constexpr double SHADOW_MISMATCH_RATE = 0.005;
constexpr int64_t SHADOW_RING_MIN_INTERVAL_MS = 100;
constexpr int32_t SHADOW_DISABLED_REASON_STEP_BUDGET = 1;
constexpr int32_t SHADOW_DISABLED_REASON_MISMATCH_RATE = 2;
constexpr double SHADOW_EXACT_RATIO = 1e9;

/**
 * Shadow oturumunun sayaçları ve halka imleci.
 *
 * Hepsi `NativeEngineInstance::shadowMutex` altında okunur/yazılır; halka da
 * aynı kilidi kullanır. Kotlin bu bloğu `nativeReadShadowStats` /
 * `nativeReadShadowHistogram` / `nativeReadShadowRing` ile kopyalar.
 */
struct ShadowCounters {
    uint64_t frames{0};
    uint64_t compared{0};
    uint64_t warmupSkipped{0};
    uint64_t skipped{0};
    uint64_t mismatchFrames{0};
    uint64_t transportMismatchFrames{0};

    uint32_t slotCount[TELEMETRY_PACK_SIZE]{};
    double slotMaxRatio[TELEMETRY_PACK_SIZE]{};

    uint32_t ringRows{0};
    uint32_t ringOverruns{0};
    bool ringHasRow{false};
    int64_t lastRingMs{0};

    double lastStepUs{0.0};
    double maxStepUs{0.0};
    int32_t disabledReason{0};

    double warmupRemainingSec{SHADOW_WARMUP_SECONDS};
    uint32_t stepWindowFrames{0};
    uint32_t stepWindowSlow{0};
    uint32_t compareWindowFrames{0};
    uint32_t compareWindowMismatch{0};
};

/**
 * Bir yayın çerçevesinin Rust girdileri.
 *
 * `g_engine.mutex` altında doldurulur (C++ adımıyla **aynı** girdiler), sonra
 * kilit bırakılıp shadow hattında tüketilir. `configGeneration` çift sayı
 * değildir: geçiş penceresinde yakalanan kare karşılaştırılmaz.
 */
struct ShadowFramePlan {
    bool wanted{false};
    uint64_t configGeneration{0};
    McStepInput step{};
    double dtSec{1.0 / 120.0};
    double trueSpeedMs{0.0};
    double leanRad{0.0};
    double clusterLoad{0.0};
    float ambientLux{20.0f};
};

struct NativeEngineInstance {
    // IMU/EKF/ECU kilidi (400 Hz sensör iş parçacığı + 120 Hz render iş parçacığı)
    std::mutex mutex;
    // Akustik kilidi ayrı: 4096-nokta FFT birkaç ms sürer ve 400 Hz IMU akışını bloklamamalı
    std::mutex acousticMutex;

    oemcluster::kalman::MountCalibrator mountCalibrator;
    oemcluster::kalman::StrapdownINS15StateEKF ekf15;
    oemcluster::acoustic::AcousticFftRpmDetector acousticDetector;
    oemcluster::physics::VirtualEcuPhysicsEngine virtualEcu;

    // Akustik sonuçlar kilitsiz okunur
    std::atomic<double> acousticRpm{0.0};
    std::atomic<double> acousticConfidence{0.0};

    // GNSS uydu durumu (renderer'da GPS kalitesi göstergesi için)
    std::atomic<int> gnssSatellites{0};
    std::atomic<double> gnssHorizontalAccuracyM{99.0};

    oemcluster::math::Vec3d lastRawPhoneAccel{0.0, 9.5, 2.5};
    int64_t lastImuTimestampNanos{0};
    int64_t lastPhysicsTimestampNanos{0};

    // Hız kalibrasyonu ayarları (Bölüm 2.3)
    bool useOemSpeedBiasMode{false};
    double oemSpeedBiasRatio{0.05};
    bool enableJapan299Lock{false};

    // --- Rust shadow köprüsü (docs/SHADOW_MODE.md §1, §2, §3) ---------------

    // Tüm Rust çağrılarını serileştirir. `mutex` ile **asla** aynı anda
    // tutulmaz: sıra her zaman engine lock → bırak → shadowMutex.
    std::mutex shadowMutex;
    McEngine* rustEngine{nullptr}; // shadowMutex
    std::atomic<bool> shadowEnabled{false};
    std::atomic<bool> shadowSessionDisabled{false};
    std::atomic<bool> rustAvailable{false};

    // --- v6.0 sürüş hattı ---------------------------------------------------
    // `rustDrives`: Rust paketi yayınlanır ve C++ ECU normalde adım atmaz.
    // Release derlemelerde varsayılan `true` (MOTOCROSS_RUST_ENGINE=1), debug'da
    // `false`. Rollback derlemesi (`-Pmotocross.rustEngine=false`) bunu 0 yapar.
    // `nativeActivateRustEngine` açılışta bunu `true` yapar (release) veya
    // `nativeSetShadowEnabled` ile shadow modu açıldığında C++ referans adımı
    // için kullanılır. `shadowEnabled` artık **yalnız** C++ referans adımını ve
    // 46-slot diff'i açar; sürüş kaynağını değiştirmez.
    std::atomic<bool> rustDrives{MOTOCROSS_RUST_ENGINE != 0};
    // Rust adımı cluster yükünü kendi devrinden alır (C++ ECU o karede adım
    // atmadığı için pack[4] yoktur).
    std::atomic<double> lastRustRpm{0.0};
    // Bir Rust step hatasında yayın son sağlıklı kareyi tekrarlar; sıfır hız
    // sıçraması olmaz (shadowMutex).
    double lastDrivePack[TELEMETRY_PACK_SIZE]{};
    bool lastDrivePackValid{false};

    // C ABI sürümleri motor yaratılırken bir kez okunur; panel her yenilendiğinde
    // `mc_*` çağrısı yapılmaz (flag kapalıyken sıfır Rust çağrısı kuralı).
    int rustApiVersion{0};        // shadowMutex
    int rustClusterApiVersion{0}; // shadowMutex

    // Toggle-on tohumu (§2.4): kalıcı tercihlerden bir kez dondurulur. Handle
    // ancak flag açılırken bu tohumla yaratılır (`shadowMutex`).
    double seedTotalKm{0.0};
    double seedTankL{0.0};
    double seedAmbientC{22.0};
    bool hasSeed{false};

    // Son uygulanan uygulama ayarları. Handle tembel yaratıldığı için toggle-on
    // anında Rust'a **bir kez** bu değerler itilir (docs/SHADOW_MODE.md §1.4).
    // Hepsi shadowMutex altındadır.
    McBikeConfig lastBikeConfig{};
    bool hasBikeConfig{false};
    bool lastAutoOptimalShift{false};
    double lastManualStage1Rpm{0.0};
    double lastManualStage2Rpm{0.0};
    double lastHumanReactionTimeSec{0.0};
    bool hasShiftLight{false};
    int lastCeilingMode{0};
    double lastUpshiftLightFraction{0.0};
    double lastUpshiftFullFraction{0.0};
    double lastDownshiftFraction{0.0};
    double lastAggression{0.0};
    bool hasDriveMode{false};
    bool lastWheelieEnabled{false};
    double lastWheelieEnterDeg{0.0};
    double lastWheelieExitDeg{0.0};
    bool hasWheelie{false};
    int64_t lastIgnitionSweepNanos{0};
    bool hasIgnitionSweep{false};
    float lastShadowAmbientLux{20.0f};
    int lastThemeOverrideMode{0};

    // Kanıt sayacı: her `mc_*` çağrısında artar; `nativeReadShadowStats` son
    // alanıdır. Flag kapalıyken (handle yok) 0 kalır. `resetShadowCountersLocked`
    // bunu sıfırlamaz: oturumlar arası toplam kanıttır.
    uint64_t mcCallsTotal{0};

    // Çift artış: C++ config uygulandığında tek (odd), Rust aynası bittiğinde
    // çift (even). Tek değer yakalayan kare eski/yeni karışımı görür ve
    // karşılaştırmadan `skipped` sayılır.
    std::atomic<uint64_t> configGeneration{0};

    // Aynı adım girdisinden türetilen cluster sinyalleri (engine lock).
    float lastAmbientLux{20.0f};
    double bikeIdleRpm{1000.0};
    double bikeRedlineRpm{10000.0};

    // Son geçerli cluster paketi ve halka (shadowMutex).
    double clusterPacket[CLUSTER_PACK_SIZE]{};
    bool clusterValid{false};
    ShadowCounters shadow;
    double shadowRing[SHADOW_RING_ROWS][SHADOW_RING_WIDTH]{};
};

NativeEngineInstance g_engine;

/** Transport (EKF sahipli) slotlar: iki pakete de aynı değer enjekte edilir. */
bool isTransportSlot(int slot) {
    return slot <= 3 || (slot >= 18 && slot <= 22) || slot >= 40;
}

/** Parity toleransı; negatif değer "exact" (bool/enum) slot demektir. */
double parityTolerance(int slot) {
    switch (slot) {
        case 4:
        case 6:
        case 8:
        case 9:
            return 1.0; // rpm ailesi
        case 5:
            return 1e-4;
        case 7:
            return 10.0; // rpm/s
        case 17:
        case 27:
            return 1e-3;
        case 23:
            return 0.01;
        case 24:
            return 1e-9; // G1 sözleşmesi
        case 25:
            return 1e-4;
        case 28:
        case 29:
            return 0.05;
        case 33:
        case 36:
            return 0.01;
        case 34:
        case 37:
            return 0.002;
        case 35:
        case 38:
            return 0.01;
        case 39:
            return 1e-4;
        default:
            return -1.0; // 10-16, 26, 30-32
    }
}

/** Halka satırındaki 14 bitlik boolean/lamp maskesi (§3.1). */
uint32_t telemetryFlags(const double* pack) {
    uint32_t flags = 0;
    if (pack[3] > 0.5) flags |= 1u << 0;   // 299 kilidi
    if (pack[11] > 0.5) flags |= 1u << 1;  // shift flash
    if (pack[12] > 0.5) flags |= 1u << 2;  // tam renk inversiyonu
    if (pack[14] > 0.5) flags |= 1u << 3;  // boşta
    if (pack[15] > 0.5) flags |= 1u << 4;  // debriyaj
    if (pack[30] > 0.5) flags |= 1u << 5;  // TC
    if (pack[31] > 0.5) flags |= 1u << 6;  // teker aktif
    if (pack[32] > 0.5) flags |= 1u << 7;  // teker özeti
    if (pack[42] > 0.5) flags |= 1u << 8;  // duruyor
    if (pack[10] != 0.0) flags |= 1u << 9; // shift state != 0
    if (pack[13] == 0.0) flags |= 1u << 10; // vites == 0
    if (pack[13] > 0.0) flags |= 1u << 11;  // vites > 0
    if (pack[25] > 0.5) flags |= 1u << 12;  // gece faktörü > 0.5
    return flags;
}

/** Sayaçlar, halka imleci, watchdog penceresi ve ısınma; handle/flag korunur. */
void resetShadowCountersLocked() {
    g_engine.shadow = ShadowCounters{};
}

// Aşağıda tanımlı: flag'i düşürür ve handle'ı `mc_engine_destroy` ile bırakır.
void destroyShadowSessionLocked();

void disableShadowLocked(int32_t reason) {
    g_engine.shadow.disabledReason = reason;
    g_engine.shadowSessionDisabled.store(true, std::memory_order_relaxed);
    // §1.4 / A7: watchdog da bir kapatma anahtarıdır. Flag düşerken handle
    // bırakılır; sonraki kare ne C++ ne Rust motoruna dokunur.
    destroyShadowSessionLocked();
}

/**
 * Tek kapı (docs/SHADOW_MODE.md §1.4, §4): Rust handle'ı yalnız oturum
 * açıkken vardır. Oturumu `nativeSetShadowEnabled(true)` **veya** release
 * sürüş hattı `nativeActivateRustEngine` açar; ikisi de `shadowMutex` altında
 * handle'ı yaratır. Bu yüzden kapı handle'a bakar: flag kapalıyken handle da
 * yoktur ve tek bir `mc_*` çağrısı yapılmaz (A1, debug).
 */
bool shadowSessionOpenLocked() {
    return g_engine.rustEngine != nullptr;
}

/**
 * Her `mc_*` çağrısının tek geçidi.
 *
 * İki işi vardır: `shadow_mc_calls_total` kanıt sayacını artırmak (flag
 * kapalıyken 0 kalmalı, A1) ve çağrıyı tek bir yerde toplamak. Çağrılar
 * `shadowMutex` altında yapıldığı için sayaç düz bir `uint64_t`'dir.
 */
template <typename Call>
auto shadowMcCall(Call&& call) -> decltype(call()) {
    ++g_engine.mcCallsTotal;
    return call();
}

/**
 * Oturum açılırken uygulamanın o ana kadar bildirdiği tüm ayarları Rust'a
 * **ilk step'ten önce** iter (docs/SHADOW_MODE.md §1.4).
 *
 * Hiçbir değer uydurulmaz: yalnız gerçekten uygulanmış (`has*`) ayarlar
 * gönderilir. Ambient lux her zaman bilinir (motor varsayılanı 20 lx), o yüzden
 * koşulsuz itilir. `shadowMutex` altında ve yalnız oturum açıkken çağrılır.
 */
void mirrorConfigurationLocked() {
    if (!shadowSessionOpenLocked()) return;
    McEngine* engine = g_engine.rustEngine;

    if (g_engine.hasBikeConfig) {
        shadowMcCall([engine] {
            return mc_engine_configure_bike(engine, &g_engine.lastBikeConfig);
        });
    }
    if (g_engine.hasShiftLight) {
        shadowMcCall([engine] {
            return mc_engine_set_shift_light(
                engine,
                g_engine.lastAutoOptimalShift ? 1 : 0,
                g_engine.lastManualStage1Rpm,
                g_engine.lastManualStage2Rpm,
                g_engine.lastHumanReactionTimeSec,
                1000.0
            );
        });
    }
    if (g_engine.hasDriveMode) {
        shadowMcCall([engine] {
            return mc_engine_set_drive_mode(
                engine,
                g_engine.lastCeilingMode,
                g_engine.lastUpshiftLightFraction,
                g_engine.lastUpshiftFullFraction,
                g_engine.lastDownshiftFraction,
                g_engine.lastAggression
            );
        });
    }
    if (g_engine.hasWheelie) {
        shadowMcCall([engine] {
            return mc_engine_set_wheelie(
                engine,
                g_engine.lastWheelieEnabled ? 1 : 0,
                g_engine.lastWheelieEnterDeg,
                g_engine.lastWheelieExitDeg
            );
        });
    }
    // Aynı zaman damgası tekrar itilir: Rust, C++ ile aynı sweep fazını görür.
    if (g_engine.hasIgnitionSweep) {
        shadowMcCall([engine] {
            return mc_engine_trigger_ignition_sweep(engine, g_engine.lastIgnitionSweepNanos);
        });
    }
    shadowMcCall([engine] {
        return mc_engine_update_ambient_light(
            engine,
            g_engine.lastShadowAmbientLux,
            g_engine.lastThemeOverrideMode
        );
    });
}

/**
 * Oturumu kapatır: önce flag düşer (yeni kare shadow çalıştırmaz), sonra handle
 * `mc_engine_destroy` ile bırakılır. Idempotenttir (§1.4: toggle-off ve Activity
 * sonu aynı yolu kullanır). `shadowMutex` altında çağrılır.
 */
void destroyShadowSessionLocked() {
    g_engine.shadowEnabled.store(false, std::memory_order_relaxed);
    g_engine.rustDrives.store(false, std::memory_order_relaxed);
    g_engine.lastDrivePackValid = false;
    g_engine.lastRustRpm.store(0.0, std::memory_order_relaxed);
    if (g_engine.rustEngine == nullptr) return;
    McEngine* engine = g_engine.rustEngine;
    shadowMcCall([engine] {
        mc_engine_destroy(engine);
        return MC_OK;
    });
    g_engine.rustEngine = nullptr;
    g_engine.clusterValid = false;
    g_engine.rustAvailable.store(false, std::memory_order_relaxed);
    std::fill(g_engine.clusterPacket, g_engine.clusterPacket + CLUSTER_PACK_SIZE, 0.0);
}

/**
 * Handle'ı donmuş tohumla yaratır (§1.4, §2.4).
 *
 * Yalnız flag açılırken ve `shadowMutex` altında, flag yazılmadan **önce**
 * çağrılır: handle ile flag arasında yarı açık bir durum kalmaz. Yaratma
 * başarısızsa flag açılmaz ve hiçbir ayar itilmez.
 */
bool createShadowEngineLocked() {
    if (g_engine.rustEngine != nullptr) return true;

    // ABI kapısı: yanlış sürümden gelen bir `.so` (eski paket boyu, eski
    // yapı hizası) sürüş hattında sessizce yanlış slot yazmasın. Header ile
    // yüklenen kitaplık aynı sözleşmeyi bildirmek zorundadır.
    const uint32_t api = shadowMcCall([] { return mc_engine_api_version(); });
    const size_t slots = shadowMcCall([] { return mc_engine_telemetry_slots(); });
    const size_t stepSize = shadowMcCall([] { return mc_engine_step_input_size(); });
    const uint32_t clusterApi = shadowMcCall([] { return mc_engine_cluster_api_version(); });
    const size_t clusterSlots = shadowMcCall([] { return mc_engine_cluster_slots(); });
    const size_t clusterInputSize = shadowMcCall([] { return mc_engine_cluster_input_size(); });
    if (api != MC_API_VERSION ||
        slots != static_cast<size_t>(TELEMETRY_PACK_SIZE) ||
        stepSize != sizeof(McStepInput) ||
        clusterApi != MC_CLUSTER_API_VERSION ||
        clusterSlots != static_cast<size_t>(CLUSTER_PACK_SIZE) ||
        clusterInputSize != sizeof(McClusterInput)) {
        return false;
    }

    McEngine* engine = shadowMcCall([] { return mc_engine_create(); });
    if (engine == nullptr) return false;

    const double totalKm = g_engine.hasSeed ? g_engine.seedTotalKm : 0.0;
    const double tankL = g_engine.hasSeed ? g_engine.seedTankL : 0.0;
    const double ambientC = g_engine.hasSeed ? g_engine.seedAmbientC : 22.0;
    const int32_t rc = shadowMcCall([engine, totalKm, tankL, ambientC] {
        return mc_engine_cluster_seed(engine, totalKm, tankL, ambientC);
    });
    if (rc != MC_OK) {
        shadowMcCall([engine] {
            mc_engine_destroy(engine);
            return MC_OK;
        });
        return false;
    }

    g_engine.rustEngine = engine;
    g_engine.rustApiVersion = shadowMcCall([] {
        return static_cast<int>(mc_engine_api_version());
    });
    g_engine.rustClusterApiVersion = shadowMcCall([] {
        return static_cast<int>(mc_engine_cluster_api_version());
    });
    g_engine.rustAvailable.store(true, std::memory_order_relaxed);
    return true;
}

/**
 * 46 slotu tolerans tablosuna göre karşılaştırır, sayaç/halka günceller.
 * `shadowMutex` altında çağrılır; `compared` çağrıdan önce artırılmıştır.
 */
void compareAndRecordLocked(
    const ShadowFramePlan& plan,
    const double* cppPack,
    const double* rustPack
) {
    ShadowCounters& stats = g_engine.shadow;
    uint64_t mismatchMask = 0;
    bool parityMismatch = false;
    bool transportMismatch = false;
    double worstRatio = 0.0;

    for (int slot = 0; slot < TELEMETRY_PACK_SIZE; ++slot) {
        const double cppValue = cppPack[slot];
        const double rustValue = rustPack[slot];
        const bool transport = isTransportSlot(slot);
        bool outsideTolerance = false;
        double ratio = 0.0;

        if (std::isnan(cppValue) || std::isnan(rustValue)) {
            // NaN hiçbir zaman "yeterince yakın" değildir.
            outsideTolerance = true;
            ratio = SHADOW_EXACT_RATIO;
        } else if (transport) {
            if (cppValue != rustValue) {
                outsideTolerance = true;
                ratio = SHADOW_EXACT_RATIO;
            }
        } else {
            const double tolerance = parityTolerance(slot);
            if (tolerance < 0.0) {
                if (cppValue != rustValue) {
                    outsideTolerance = true;
                    ratio = SHADOW_EXACT_RATIO;
                }
            } else {
                const double delta = std::fabs(cppValue - rustValue);
                ratio = delta / tolerance;
                outsideTolerance = delta > tolerance;
            }
        }

        // `worst_ratio` yalnız parity slotlarının (toleranslı veya exact) en
        // büyük oranıdır; transport hatası ayrı sayaçtadır.
        if (!transport && ratio > worstRatio) worstRatio = ratio;

        if (!outsideTolerance) continue;
        mismatchMask |= (uint64_t{1} << slot);
        ++stats.slotCount[slot];
        if (ratio > stats.slotMaxRatio[slot]) stats.slotMaxRatio[slot] = ratio;
        if (transport) {
            transportMismatch = true;
        } else {
            parityMismatch = true;
        }
    }

    if (parityMismatch) ++stats.mismatchFrames;
    if (transportMismatch) ++stats.transportMismatchFrames;
    ++stats.compareWindowFrames;
    if (mismatchMask != 0) ++stats.compareWindowMismatch;

    if (mismatchMask == 0) return;

    const int64_t nowMs = plan.step.timestamp_nanos / 1000000;
    const bool ringDue = !stats.ringHasRow ||
        (nowMs - stats.lastRingMs) >= SHADOW_RING_MIN_INTERVAL_MS;
    if (!ringDue) return;
    if (stats.ringRows >= SHADOW_RING_ROWS) {
        ++stats.ringOverruns;
        return;
    }

    double* row = g_engine.shadowRing[stats.ringRows];
    row[0] = static_cast<double>(nowMs);
    row[1] = static_cast<double>(stats.frames);
    row[2] = plan.dtSec * 1000.0;
    row[3] = plan.trueSpeedMs;
    row[4] = cppPack[4];
    row[5] = rustPack[4];
    row[6] = rustPack[4] - cppPack[4];
    row[7] = cppPack[13];
    row[8] = rustPack[13];
    row[9] = cppPack[10];
    row[10] = rustPack[10];
    row[11] = rustPack[24] - cppPack[24];
    row[12] = static_cast<double>(telemetryFlags(cppPack));
    row[13] = static_cast<double>(telemetryFlags(rustPack));
    row[14] = static_cast<double>(mismatchMask);
    row[15] = worstRatio;

    ++stats.ringRows;
    stats.ringHasRow = true;
    stats.lastRingMs = nowMs;
}

/**
 * Rust cluster adımı: aynı karedeki referans paketten far/kontak/tell-tale.
 *
 * Shadow karşılaştırmasında referans C++ paketidir; v6.0 sürüş hattında Rust
 * paketidir. İkisi de aynı 46-slot sözleşmesini taşıdığı için tek fonksiyon
 * kullanılır (docs/SHADOW_MODE.md §2.4).
 */
void stepClusterLocked(const ShadowFramePlan& plan, const double* referencePack) {
    McClusterInput clusterInput{};
    clusterInput.dt_sec = plan.dtSec;
    clusterInput.true_speed_ms = plan.trueSpeedMs;
    clusterInput.lean_angle_rad = plan.leanRad;
    clusterInput.load = plan.clusterLoad;
    clusterInput.ambient_lux = plan.ambientLux;
    clusterInput.lights_on = referencePack[25] > 0.5 ? 1 : 0;
    clusterInput.ignition_on = referencePack[26] > 0.5 ? 1 : 0;

    uint32_t telltales = 0;
    if (referencePack[14] > 0.5) telltales |= MC_TT_NEUTRAL;
    if (referencePack[30] > 0.5) telltales |= MC_TT_TC_ACTIVE;
    if (g_engine.clusterPacket[MC_CLUSTER_SLOT_FUEL_RESERVE] > 0.5) {
        telltales |= MC_TT_FUEL_RESERVE;
    }
    if (std::lround(g_engine.clusterPacket[MC_CLUSTER_SLOT_TEMP_ZONE]) == 3) {
        telltales |= MC_TT_COOLANT_HOT;
    }
    if (referencePack[10] >= 2.0) telltales |= MC_TT_SHIFT_NOW;
    // Bit 12 (master warning) asla girmez: Rust türetir.
    clusterInput.telltale_flags = telltales;

    const int32_t clusterRc = shadowMcCall([&] {
        return mc_engine_cluster_step(
            g_engine.rustEngine, &clusterInput, g_engine.clusterPacket, CLUSTER_PACK_SIZE
        );
    });
    g_engine.clusterValid = (clusterRc == MC_OK);
}

/**
 * Bir yayın çerçevesinin Rust adımı + cluster adımı + karşılaştırma.
 * `g_engine.mutex` **bırakıldıktan sonra** çağrılır; yalnız `shadowMutex`
 * tutulur. `cppPack` o karede Kotlin'e gönderilen C++ sonucudur.
 */
void runShadowFrame(const ShadowFramePlan& plan, const double* cppPack) {
    std::scoped_lock lock(g_engine.shadowMutex);
    if (!shadowSessionOpenLocked()) return;
    if (g_engine.shadowSessionDisabled.load(std::memory_order_relaxed)) return;

    ShadowCounters& stats = g_engine.shadow;
    ++stats.frames;

    const uint64_t generation = g_engine.configGeneration.load(std::memory_order_relaxed);
    if (generation != plan.configGeneration || (plan.configGeneration & 1u) != 0u) {
        // Config geçiş penceresi: eski/yeni karışımı karşılaştırılmaz.
        ++stats.skipped;
        return;
    }

    if (stats.warmupRemainingSec > 0.0) {
        ++stats.warmupSkipped;
        stats.warmupRemainingSec -= plan.dtSec;
        if (stats.warmupRemainingSec <= 0.0) {
            stats.warmupRemainingSec = 0.0;
            // Isınma adımları watchdog penceresine girmez.
            stats.stepWindowFrames = 0;
            stats.stepWindowSlow = 0;
            stats.compareWindowFrames = 0;
            stats.compareWindowMismatch = 0;
        }
        return;
    }

    if (plan.dtSec > SHADOW_MAX_FRAME_DT_SEC) {
        // 50 ms dışı zarf: iki motor da kırpar, ama kanıt sayılmaz.
        ++stats.skipped;
        return;
    }

    double rustPack[TELEMETRY_PACK_SIZE];
    const auto stepStart = std::chrono::steady_clock::now();
    const int32_t stepRc = shadowMcCall([&] {
        return mc_engine_step(g_engine.rustEngine, &plan.step, rustPack, TELEMETRY_PACK_SIZE);
    });
    const auto stepEnd = std::chrono::steady_clock::now();
    const double stepUs =
        std::chrono::duration<double, std::micro>(stepEnd - stepStart).count();

    stats.lastStepUs = stepUs;
    if (stepUs > stats.maxStepUs) stats.maxStepUs = stepUs;
    ++stats.stepWindowFrames;
    if (stepUs > SHADOW_STEP_BUDGET_US) ++stats.stepWindowSlow;

    if (stepRc == MC_OK) {
        ++stats.compared;
        compareAndRecordLocked(plan, cppPack, rustPack);
    } else {
        ++stats.skipped;
    }

    // Cluster girdisi: aynı dt/hız/eğim, rpm proxy yükü ve referans paketin
    // tell-tale'leri. Far ve kontak ayrı bir anahtar girişinden değil, **aynı
    // karedeki** ECU çıktısından gelir (docs/SHADOW_MODE.md §2.4).
    stepClusterLocked(plan, cppPack);

    if (stats.stepWindowFrames >= SHADOW_WATCHDOG_WINDOW) {
        const double slowRate =
            static_cast<double>(stats.stepWindowSlow) / static_cast<double>(stats.stepWindowFrames);
        stats.stepWindowFrames = 0;
        stats.stepWindowSlow = 0;
        if (slowRate > SHADOW_SLOW_STEP_RATE) {
            disableShadowLocked(SHADOW_DISABLED_REASON_STEP_BUDGET);
            return;
        }
    }

    if (stats.compareWindowFrames >= SHADOW_WATCHDOG_WINDOW) {
        const double mismatchRate = static_cast<double>(stats.compareWindowMismatch) /
            static_cast<double>(stats.compareWindowFrames);
        stats.compareWindowFrames = 0;
        stats.compareWindowMismatch = 0;
        if (mismatchRate > SHADOW_MISMATCH_RATE) {
            disableShadowLocked(SHADOW_DISABLED_REASON_MISMATCH_RATE);
        }
    }
}

/**
 * v6.0 sürüş hattı: yayınlanan paket Rust'ındır.
 *
 * C++ ECU o karede adım atmadığı için tek doğruluk kaynağı Rust'tır. Shadow
 * flag açıksa C++ referans paketi (`cppPack`) yine karşılaştırılır; yayınlanan
 * paket değişmez. Bir step hatası veya watchdog sürüşü C++'a bırakır:
 * `rustDrives` düşer, sonraki kare C++ ECU'yu adımlar. Hata anında son
 * sağlıklı paket yayınlanır (sıfır hız sıçraması yok).
 *
 * `shadowMutex` altında çalışır; `outPack` çağıranın 46-slot tamponudur.
 */
void runRustDriveFrame(const ShadowFramePlan& plan, const double* cppPack, double* outPack) {
    std::scoped_lock lock(g_engine.shadowMutex);
    ShadowCounters& stats = g_engine.shadow;
    if (g_engine.rustEngine == nullptr ||
        !g_engine.rustDrives.load(std::memory_order_relaxed)) {
        g_engine.rustDrives.store(false, std::memory_order_relaxed);
        return;
    }

    ++stats.frames;
    double rustPack[TELEMETRY_PACK_SIZE];
    const auto stepStart = std::chrono::steady_clock::now();
    const int32_t stepRc = shadowMcCall([&] {
        return mc_engine_step(g_engine.rustEngine, &plan.step, rustPack, TELEMETRY_PACK_SIZE);
    });
    const auto stepEnd = std::chrono::steady_clock::now();
    const double stepUs = std::chrono::duration<double, std::micro>(stepEnd - stepStart).count();

    stats.lastStepUs = stepUs;
    if (stepUs > stats.maxStepUs) stats.maxStepUs = stepUs;
    ++stats.stepWindowFrames;
    if (stepUs > SHADOW_STEP_BUDGET_US) ++stats.stepWindowSlow;

    if (stepRc != MC_OK) {
        ++stats.skipped;
        g_engine.rustDrives.store(false, std::memory_order_relaxed);
        if (g_engine.lastDrivePackValid) {
            std::copy(
                g_engine.lastDrivePack,
                g_engine.lastDrivePack + TELEMETRY_PACK_SIZE,
                outPack
            );
        }
        return;
    }

    std::copy(rustPack, rustPack + TELEMETRY_PACK_SIZE, outPack);
    std::copy(rustPack, rustPack + TELEMETRY_PACK_SIZE, g_engine.lastDrivePack);
    g_engine.lastDrivePackValid = true;
    g_engine.lastRustRpm.store(rustPack[4], std::memory_order_relaxed);

    stepClusterLocked(plan, rustPack);

    if (cppPack != nullptr) {
        ++stats.compared;
        compareAndRecordLocked(plan, cppPack, rustPack);
    }

    if (stats.stepWindowFrames >= SHADOW_WATCHDOG_WINDOW) {
        const double slowRate =
            static_cast<double>(stats.stepWindowSlow) / static_cast<double>(stats.stepWindowFrames);
        stats.stepWindowFrames = 0;
        stats.stepWindowSlow = 0;
        if (slowRate > SHADOW_SLOW_STEP_RATE) {
            // Sürüş hattı bütçeyi aşıyorsa C++ devralır. Yayınlanan kare
            // yukarıda kopyalandığı için ekranda boşluk oluşmaz.
            disableShadowLocked(SHADOW_DISABLED_REASON_STEP_BUDGET);
            return;
        }
    }

    if (cppPack != nullptr && stats.compareWindowFrames >= SHADOW_WATCHDOG_WINDOW) {
        const double mismatchRate = static_cast<double>(stats.compareWindowMismatch) /
            static_cast<double>(stats.compareWindowFrames);
        stats.compareWindowFrames = 0;
        stats.compareWindowMismatch = 0;
        if (mismatchRate > SHADOW_MISMATCH_RATE) {
            disableShadowLocked(SHADOW_DISABLED_REASON_MISMATCH_RATE);
        }
    }
}

/**
 * C++ motoruna verilen profili Rust `McBikeConfig`'e **alan alan** kopyalar.
 * `reinterpret_cast` yok: iki yapı layout-uyumlu olsa da derleyicinin hizalaması
 * ve gelecekteki alan eklemeleri sessiz bir okuma üretmemelidir.
 *
 * `optimal_shift_rpm_per_gear` Rust tarafından yok sayılır (W1 notu), sıfır kalır.
 */
McBikeConfig toMcBikeConfig(const oemcluster::physics::NativeBikeMechanicalConfig& source) {
    McBikeConfig target{};
    target.cylinder_count = source.cylinderCount;
    target.front_sprocket_teeth = source.frontSprocketTeeth;
    target.rear_sprocket_teeth = source.rearSprocketTeeth;
    target.primary_reduction_ratio = source.primaryReductionRatio;
    target.gear_count = source.gearCount;
    target.transmission_type_code = source.transmissionTypeCode;
    target.drivetrain_efficiency = source.drivetrainEfficiency;
    for (int index = 0; index < MC_MAX_GEARS; ++index) {
        target.gear_ratios[index] = source.gearRatios[index];
    }

    target.rear_tire_width_mm = source.rearTireWidthMm;
    target.rear_tire_aspect_percent = source.rearTireAspectPercent;
    target.rear_tire_rim_inch = source.rearTireRimInch;
    target.rear_tire_crown_radius_mm = source.rearTireCrownRadiusMm;
    target.rear_tire_squish_factor = source.rearTireSquishFactor;

    target.idle_rpm = source.idleRpm;
    target.max_torque_rpm = source.maxTorqueRpm;
    target.max_torque_nm = source.maxTorqueNm;
    target.max_power_rpm = source.maxPowerRpm;
    target.redline_rpm = source.redlineRpm;
    target.rev_limiter_rpm = source.revLimiterRpm;
    target.total_mass_kg = source.totalMassKg;
    target.drag_cda = source.dragCdA;

    target.torque_point_count = source.torqueCurveCount;
    for (int index = 0; index < 16; ++index) {
        target.torque_rpm_points[index] = source.torqueRpmPoints[index];
        target.torque_nm_points[index] = source.torqueNmPoints[index];
    }
    return target;
}

} // anonymous namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetEngine(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    // Yalnız EKF sıfırlanır. C++ ECU'su sıfırlanmadığı için Rust ECU'su da
    // sıfırlanmaz (docs/SHADOW_MODE.md §1.4).
    std::scoped_lock lock(g_engine.mutex);
    g_engine.ekf15.reset();
    g_engine.lastImuTimestampNanos = 0;
    g_engine.lastPhysicsTimestampNanos = 0;
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureBikeProfile(
    JNIEnv* env,
    jobject /*thiz*/,
    jint cylinderCount,
    jint gearCount,
    jint transmissionTypeCode,
    jdouble drivetrainEfficiency,
    jint frontSprocketTeeth,
    jint rearSprocketTeeth,
    jdouble primaryReductionRatio,
    jdoubleArray gearRatiosArray,
    jdouble rearTireWidthMm,
    jdouble rearTireAspectPercent,
    jdouble rearTireRimInch,
    jdouble rearTireCrownRadiusMm,
    jdouble rearTireSquishFactor,
    jdouble idleRpm,
    jdouble maxTorqueRpm,
    jdouble maxTorqueNm,
    jdouble maxPowerRpm,
    jdouble redlineRpm,
    jdouble revLimiterRpm,
    jdouble totalMassKg,
    jdouble dragCdA,
    jdoubleArray torqueRpmPointsArray,
    jdoubleArray torqueNmPointsArray
) {
    oemcluster::physics::NativeBikeMechanicalConfig cfg{};
    cfg.cylinderCount = cylinderCount;
    cfg.gearCount = std::clamp(static_cast<int>(gearCount), 1, 8);
    cfg.transmissionTypeCode = std::clamp(static_cast<int>(transmissionTypeCode), 0, 3);
    cfg.drivetrainEfficiency = std::clamp(static_cast<double>(drivetrainEfficiency), 0.75, 0.99);
    cfg.frontSprocketTeeth = frontSprocketTeeth;
    cfg.rearSprocketTeeth = rearSprocketTeeth;
    cfg.primaryReductionRatio = primaryReductionRatio;

    if (gearRatiosArray != nullptr) {
        const jsize len = std::min<jsize>(8, env->GetArrayLength(gearRatiosArray));
        jdouble* elems = env->GetDoubleArrayElements(gearRatiosArray, nullptr);
        // GetDoubleArrayElements may return null with OutOfMemoryError pending;
        // dereferencing it on the 400 Hz sensor thread would crash the app.
        if (elems == nullptr) {
            env->ExceptionClear();
            return;
        }
        for (jsize i = 0; i < len; ++i) {
            cfg.gearRatios[i] = elems[i];
        }
        env->ReleaseDoubleArrayElements(gearRatiosArray, elems, JNI_ABORT);
    }

    cfg.rearTireWidthMm = rearTireWidthMm;
    cfg.rearTireAspectPercent = rearTireAspectPercent;
    cfg.rearTireRimInch = rearTireRimInch;
    cfg.rearTireCrownRadiusMm = rearTireCrownRadiusMm;
    cfg.rearTireSquishFactor = rearTireSquishFactor;

    cfg.idleRpm = idleRpm;
    cfg.maxTorqueRpm = maxTorqueRpm;
    cfg.maxTorqueNm = maxTorqueNm;
    cfg.maxPowerRpm = maxPowerRpm;
    cfg.redlineRpm = redlineRpm;
    cfg.revLimiterRpm = revLimiterRpm;
    cfg.totalMassKg = totalMassKg;
    cfg.dragCdA = dragCdA;

    if (torqueRpmPointsArray != nullptr && torqueNmPointsArray != nullptr) {
        const jsize count = std::min<jsize>(
            16,
            std::min(env->GetArrayLength(torqueRpmPointsArray), env->GetArrayLength(torqueNmPointsArray))
        );
        cfg.torqueCurveCount = static_cast<int>(count);
        jdouble* rpms = env->GetDoubleArrayElements(torqueRpmPointsArray, nullptr);
        jdouble* trqs = env->GetDoubleArrayElements(torqueNmPointsArray, nullptr);
        if (rpms == nullptr || trqs == nullptr) {
            // One or both acquisitions failed with OutOfMemoryError pending.
            // Release whichever succeeded, clear the exception and leave the
            // previous bike profile untouched instead of reading null.
            if (rpms != nullptr) {
                env->ReleaseDoubleArrayElements(torqueRpmPointsArray, rpms, JNI_ABORT);
            }
            if (trqs != nullptr) {
                env->ReleaseDoubleArrayElements(torqueNmPointsArray, trqs, JNI_ABORT);
            }
            env->ExceptionClear();
            return;
        }
        for (jsize i = 0; i < count; ++i) {
            cfg.torqueRpmPoints[i] = rpms[i];
            cfg.torqueNmPoints[i] = trqs[i];
        }
        env->ReleaseDoubleArrayElements(torqueRpmPointsArray, rpms, JNI_ABORT);
        env->ReleaseDoubleArrayElements(torqueNmPointsArray, trqs, JNI_ABORT);
    }

    {
        std::scoped_lock lock(g_engine.mutex);
        // Config penceresini aç (tek artış): bu arada kare yakalarsa skipped.
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
        g_engine.virtualEcu.setBikeMechanicalConfig(cfg);
        g_engine.bikeIdleRpm = cfg.idleRpm;
        g_engine.bikeRedlineRpm = cfg.redlineRpm;
    }
    {
        std::scoped_lock lock(g_engine.acousticMutex);
        g_engine.acousticDetector.setEngineConfiguration(cylinderCount, idleRpm, revLimiterRpm);
    }
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        // Ayar flag'den bağımsız saklanır: motor toggle-on'da yaratıldığında ilk
        // step'ten önce aynı değer itilir (§1.4). Flag kapalıyken `mc_*` çağrısı
        // yoktur (§4, A1).
        g_engine.lastBikeConfig = toMcBikeConfig(cfg);
        g_engine.hasBikeConfig = true;
        if (shadowSessionOpenLocked()) {
            shadowMcCall([&] {
                return mc_engine_configure_bike(g_engine.rustEngine, &g_engine.lastBikeConfig);
            });
        }
        // Config penceresini kapat (çift artış).
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureCalibrationAndShiftLight(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jboolean useOemSpeedBiasMode,
    jdouble oemSpeedBiasRatio,
    jboolean enableJapan299Lock,
    jboolean autoOptimalShiftMode,
    jdouble manualStage1Rpm,
    jdouble manualStage2Rpm,
    jdouble humanReactionTimeSec
) {
    {
        std::scoped_lock lock(g_engine.mutex);
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
        g_engine.useOemSpeedBiasMode = static_cast<bool>(useOemSpeedBiasMode);
        g_engine.oemSpeedBiasRatio = oemSpeedBiasRatio;
        g_engine.enableJapan299Lock = static_cast<bool>(enableJapan299Lock);

        g_engine.virtualEcu.setShiftLightSettings(
            static_cast<bool>(autoOptimalShiftMode),
            manualStage1Rpm,
            manualStage2Rpm,
            humanReactionTimeSec,
            1000.0
        );
    }
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        g_engine.lastAutoOptimalShift = static_cast<bool>(autoOptimalShiftMode);
        g_engine.lastManualStage1Rpm = manualStage1Rpm;
        g_engine.lastManualStage2Rpm = manualStage2Rpm;
        g_engine.lastHumanReactionTimeSec = humanReactionTimeSec;
        g_engine.hasShiftLight = true;
        if (shadowSessionOpenLocked()) {
            shadowMcCall([&] {
                return mc_engine_set_shift_light(
                    g_engine.rustEngine,
                    autoOptimalShiftMode ? 1 : 0,
                    manualStage1Rpm,
                    manualStage2Rpm,
                    humanReactionTimeSec,
                    1000.0
                );
            });
        }
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureDriveMode(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint ceilingMode,
    jdouble upshiftLightFraction,
    jdouble upshiftFullFraction,
    jdouble downshiftFraction,
    jdouble aggression
) {
    {
        std::scoped_lock lock(g_engine.mutex);
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
        g_engine.virtualEcu.setDriveModeSettings(
            static_cast<int>(ceilingMode),
            upshiftLightFraction,
            upshiftFullFraction,
            downshiftFraction,
            aggression
        );
    }
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        g_engine.lastCeilingMode = static_cast<int>(ceilingMode);
        g_engine.lastUpshiftLightFraction = upshiftLightFraction;
        g_engine.lastUpshiftFullFraction = upshiftFullFraction;
        g_engine.lastDownshiftFraction = downshiftFraction;
        g_engine.lastAggression = aggression;
        g_engine.hasDriveMode = true;
        if (shadowSessionOpenLocked()) {
            shadowMcCall([&] {
                return mc_engine_set_drive_mode(
                    g_engine.rustEngine,
                    static_cast<int>(ceilingMode),
                    upshiftLightFraction,
                    upshiftFullFraction,
                    downshiftFraction,
                    aggression
                );
            });
        }
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureRideAnalyzers(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jboolean wheelieEnabled,
    jdouble wheelieEnterDeg,
    jdouble wheelieExitDeg
) {
    {
        std::scoped_lock lock(g_engine.mutex);
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
        g_engine.virtualEcu.setRideAnalyzerSettings(
            static_cast<bool>(wheelieEnabled),
            static_cast<double>(wheelieEnterDeg),
            static_cast<double>(wheelieExitDeg)
        );
    }
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        g_engine.lastWheelieEnabled = static_cast<bool>(wheelieEnabled);
        g_engine.lastWheelieEnterDeg = wheelieEnterDeg;
        g_engine.lastWheelieExitDeg = wheelieExitDeg;
        g_engine.hasWheelie = true;
        if (shadowSessionOpenLocked()) {
            shadowMcCall([&] {
                return mc_engine_set_wheelie(
                    g_engine.rustEngine,
                    wheelieEnabled ? 1 : 0,
                    wheelieEnterDeg,
                    wheelieExitDeg
                );
            });
        }
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeTriggerZeroLeanCalibrationNow(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    // Rust ECU'da eğim sıfırlama yoktur; bu çağrı yalnız C++ kalibrasyonudur.
    std::scoped_lock lock(g_engine.mutex);
    g_engine.mountCalibrator.triggerManualZeroMountCalibration(g_engine.lastRawPhoneAccel);
    g_engine.ekf15.zeroLeanAndPitchNow();
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeTriggerIgnitionSweep(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong timestampNanos
) {
    {
        std::scoped_lock lock(g_engine.mutex);
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
        g_engine.virtualEcu.triggerIgnitionNeedleSweep(timestampNanos);
    }
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        g_engine.lastIgnitionSweepNanos = timestampNanos;
        g_engine.hasIgnitionSweep = true;
        if (shadowSessionOpenLocked()) {
            shadowMcCall([&] {
                return mc_engine_trigger_ignition_sweep(g_engine.rustEngine, timestampNanos);
            });
        }
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIngestImu400Hz(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong timestampNanos,
    jdouble axPhone,
    jdouble ayPhone,
    jdouble azPhone,
    jdouble gxPhone,
    jdouble gyPhone,
    jdouble gzPhone
) {
    std::scoped_lock lock(g_engine.mutex);
    const oemcluster::math::Vec3d accelPhone{axPhone, ayPhone, azPhone};
    const oemcluster::math::Vec3d gyroPhone{gxPhone, gyPhone, gzPhone};
    g_engine.lastRawPhoneAccel = accelPhone;

    double dtSec = 0.0025; // 400 Hz varsayılan (2.5 ms)
    if (g_engine.lastImuTimestampNanos > 0 && timestampNanos > g_engine.lastImuTimestampNanos) {
        dtSec = static_cast<double>(timestampNanos - g_engine.lastImuTimestampNanos) * 1e-9;
    }
    g_engine.lastImuTimestampNanos = timestampNanos;

    // 1. 3D Gidon/Tutucu Kalibrasyon Matrisini güncelle ve şasi eksenine çevir
    g_engine.mountCalibrator.ingestImuSample(
        accelPhone,
        gyroPhone,
        g_engine.ekf15.getTrueSpeedMs()
    );
    const oemcluster::math::Vec3d accelBike =
        g_engine.mountCalibrator.transformAccelToBikeFrame(accelPhone);
    const oemcluster::math::Vec3d gyroBike =
        g_engine.mountCalibrator.transformGyroToBikeFrame(gyroPhone);

    // 2. 15-Durumlu EKF 400 Hz Tahmin Adımı
    // Hız entegrasyonu yalnızca gidon ekseni yerçekimine göre hizalandıktan
    // sonra açılır; kalibrasyon öncesi yerçekimi bileşeni hız üretemez.
    g_engine.ekf15.predict400Hz(
        timestampNanos,
        dtSec,
        accelBike,
        gyroBike,
        g_engine.mountCalibrator.isGravityAligned()
    );
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIngestGnssDoppler(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong timestampNanos,
    jdouble vNorthMs,
    jdouble vEastMs,
    jdouble vDownMs,
    jdouble speedAccuracyMs,
    jdouble gnssLagSec
) {
    std::scoped_lock lock(g_engine.mutex);
    g_engine.ekf15.updateGnssDopplerOosm(
        timestampNanos,
        vNorthMs,
        vEastMs,
        vDownMs,
        speedAccuracyMs,
        gnssLagSec
    );
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeUpdateGnssStatus(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint visibleSatellites,
    jdouble horizontalAccuracyM
) {
    g_engine.gnssSatellites.store(std::max(0, static_cast<int>(visibleSatellites)), std::memory_order_relaxed);
    if (std::isfinite(horizontalAccuracyM) && horizontalAccuracyM >= 0.0) {
        g_engine.gnssHorizontalAccuracyM.store(horizontalAccuracyM, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIngestMicrophonePcm48kHz(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloatArray pcmBuffer,
    jint sampleCount
) {
    if (pcmBuffer == nullptr || sampleCount <= 0) return;
    const jsize safeCount = std::min<jsize>(sampleCount, env->GetArrayLength(pcmBuffer));
    jfloat* samples = env->GetFloatArrayElements(pcmBuffer, nullptr);
    if (samples == nullptr) {
        env->ExceptionClear();
        return;
    }
    {
        std::scoped_lock lock(g_engine.acousticMutex);
        g_engine.acousticDetector.processAudioSamples(samples, static_cast<size_t>(safeCount));
        g_engine.acousticRpm.store(g_engine.acousticDetector.getDetectedAcousticRpm(), std::memory_order_relaxed);
        g_engine.acousticConfidence.store(g_engine.acousticDetector.getSignalConfidence(), std::memory_order_relaxed);
    }
    env->ReleaseFloatArrayElements(pcmBuffer, samples, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetAcousticEnabled(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jboolean enabled
) {
    // Mikrofon kapatıldığında eski akustik sonuç vites/debriyaj kararlarını etkilemesin
    if (!enabled) {
        g_engine.acousticRpm.store(0.0, std::memory_order_relaxed);
        g_engine.acousticConfidence.store(0.0, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeUpdateAmbientLight(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jfloat ambientLux,
    jint themeOverrideMode
) {
    {
        std::scoped_lock lock(g_engine.mutex);
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
        g_engine.lastAmbientLux = ambientLux;
        g_engine.virtualEcu.updateAmbientLightLux(ambientLux, themeOverrideMode);
    }
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        g_engine.lastShadowAmbientLux = ambientLux;
        g_engine.lastThemeOverrideMode = static_cast<int>(themeOverrideMode);
        if (shadowSessionOpenLocked()) {
            shadowMcCall([&] {
                return mc_engine_update_ambient_light(
                    g_engine.rustEngine, ambientLux, themeOverrideMode
                );
            });
        }
        g_engine.configGeneration.fetch_add(1, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeStepAndReadTelemetry120Hz(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong timestampNanos,
    jdoubleArray outTelemetryBuffer
) {
    if (outTelemetryBuffer == nullptr || env->GetArrayLength(outTelemetryBuffer) < TELEMETRY_PACK_SIZE) return;

    jdouble pack[TELEMETRY_PACK_SIZE]{};
    ShadowFramePlan shadowPlan;

    // v6.0 motor seçimi: release'te `rustDrives` açılışta kurulur; debug'da
    // kapalıdır. Shadow flag artık yalnız C++ referans adımını ister.
    const bool rustDrives = g_engine.rustDrives.load(std::memory_order_relaxed);
    const bool compareRequested = g_engine.shadowEnabled.load(std::memory_order_relaxed);
    const bool runCppEcu = !rustDrives || compareRequested;

    {
        std::scoped_lock lock(g_engine.mutex);

        double dtSec = 1.0 / 120.0;
        if (g_engine.lastPhysicsTimestampNanos > 0 && timestampNanos > g_engine.lastPhysicsTimestampNanos) {
            dtSec = static_cast<double>(timestampNanos - g_engine.lastPhysicsTimestampNanos) * 1e-9;
        }
        g_engine.lastPhysicsTimestampNanos = timestampNanos;

        // Hızı 120 Hz'de doğrudan konum/GNSS tabanlı olarak yumuşat ve sinyal tazeliğini takip et.
        g_engine.ekf15.stepSpeedAndFreshness120Hz(dtSec);

        const double trueSpeedMs = g_engine.ekf15.getTrueSpeedMs();
        const double axTrueMs2 = g_engine.ekf15.getTrueLongitudinalAccelMs2();
        const double ayTrueMs2 = g_engine.ekf15.getLateralAccelMs2();
        const double jerkXMs3 = g_engine.ekf15.getLongitudinalJerkMs3();
        const double leanRad = g_engine.ekf15.getLeanAngleRad();
        const double pitchRad = g_engine.ekf15.getPitchAngleRad();
        const double acousticRpm = g_engine.acousticRpm.load(std::memory_order_relaxed);
        const double acousticConfidence = g_engine.acousticConfidence.load(std::memory_order_relaxed);

        bool is299Locked = false;
        const double displayedSpeedKmh = g_engine.ekf15.computeDisplayedSpeedKmh(
            g_engine.useOemSpeedBiasMode,
            g_engine.oemSpeedBiasRatio,
            g_engine.enableJapan299Lock,
            is299Locked
        );

        oemcluster::jni::TransportFrame transport{};
        transport.true_speed_ms = trueSpeedMs;
        transport.displayed_speed_kmh = displayedSpeedKmh;
        transport.is_299_locked = is299Locked ? 1.0 : 0.0;
        transport.lean_angle_deg = g_engine.ekf15.getLeanAngleDeg();
        transport.pitch_angle_deg = g_engine.ekf15.getPitchAngleDeg();
        transport.longitudinal_accel_ms2 = axTrueMs2;
        transport.lateral_accel_g = ayTrueMs2 / 9.80665;
        transport.longitudinal_jerk_ms3 = jerkXMs3;
        transport.gnss_age_sec = g_engine.ekf15.getGnssAgeSec();
        transport.gnss_speed_accuracy_ms = g_engine.ekf15.getGnssSpeedAccuracyMs();
        transport.is_stationary = g_engine.ekf15.isStationary() ? 1.0 : 0.0;
        transport.speed_source_blend = g_engine.ekf15.getSpeedSourceBlend();
        transport.gnss_satellites =
            static_cast<double>(g_engine.gnssSatellites.load(std::memory_order_relaxed));
        transport.gnss_horizontal_accuracy_m =
            g_engine.gnssHorizontalAccuracyM.load(std::memory_order_relaxed);

        if (runCppEcu) {
            const auto ecuOut = g_engine.virtualEcu.stepPhysics120Hz(
                timestampNanos,
                dtSec,
                trueSpeedMs,
                axTrueMs2,
                leanRad,
                pitchRad,
                acousticRpm,
                acousticConfidence
            );
            // Tek yazıcı (`jni/TelemetryPack.hpp`): sürüş hattı ile host
            // parity aracı aynı 46 slotu aynı ifadelerle üretir.
            oemcluster::jni::writeTelemetryPack(ecuOut, transport, pack);
        } else {
            // Rust sürüşü: paketi `mc_engine_step` yazar. Burada yalnız
            // EKF sahipli transport slotları hazırlanır; step başarısız olursa
            // bir önceki sağlıklı paket yayınlanır (runRustDriveFrame).
            pack[0] = transport.true_speed_ms;
            pack[1] = transport.true_speed_ms * 3.6;
            pack[3] = transport.is_299_locked;
            pack[18] = transport.lean_angle_deg;
            pack[19] = transport.pitch_angle_deg;
            pack[20] = transport.longitudinal_accel_ms2;
            pack[21] = transport.lateral_accel_g;
            pack[22] = transport.longitudinal_jerk_ms3;
            pack[40] = transport.gnss_age_sec;
            pack[41] = transport.gnss_speed_accuracy_ms;
            pack[42] = transport.is_stationary;
            pack[43] = transport.speed_source_blend;
            pack[44] = transport.gnss_satellites;
            pack[45] = transport.gnss_horizontal_accuracy_m;
        }

        // Rust girdisi C++ adımıyla aynı karede, aynı değerlerden hazırlanır;
        // Rust çağrısı kilidin dışında yapılır.
        shadowPlan.wanted = rustDrives || compareRequested;
        if (shadowPlan.wanted) {
            shadowPlan.configGeneration = g_engine.configGeneration.load(std::memory_order_relaxed);
            shadowPlan.dtSec = dtSec;
            shadowPlan.trueSpeedMs = trueSpeedMs;
            shadowPlan.leanRad = leanRad;
            shadowPlan.ambientLux = g_engine.lastAmbientLux;

            // load: rpm proxy'si — (rpm - rölanti) / (kırmızı çizgi - rölanti).
            // C++ referansı yoksa Rust'ın önceki kare devri kullanılır.
            const double loadRpm = runCppEcu
                ? pack[4]
                : g_engine.lastRustRpm.load(std::memory_order_relaxed);
            const double denominator = g_engine.bikeRedlineRpm - g_engine.bikeIdleRpm;
            double clusterLoad = 0.0;
            if (denominator > 1.0) {
                clusterLoad = (loadRpm - g_engine.bikeIdleRpm) / denominator;
            }
            shadowPlan.clusterLoad = std::clamp(clusterLoad, 0.0, 1.0);

            McStepInput& input = shadowPlan.step;
            input.timestamp_nanos = timestampNanos;
            input.dt_sec = dtSec;
            input.true_speed_ms = trueSpeedMs;
            input.longitudinal_accel_ms2 = axTrueMs2;
            input.lean_angle_rad = leanRad;
            input.pitch_angle_rad = pitchRad;
            input.acoustic_rpm = acousticRpm;
            input.acoustic_confidence = acousticConfidence;
            input.is_299_locked = is299Locked ? 1 : 0;
            input.displayed_speed_kmh = displayedSpeedKmh;
            input.longitudinal_jerk_ms3 = jerkXMs3;
            input.lateral_accel_g = ayTrueMs2 / 9.80665;
            input.gnss_age_sec = transport.gnss_age_sec;
            input.gnss_speed_accuracy_ms = transport.gnss_speed_accuracy_ms;
            input.is_stationary = transport.is_stationary > 0.5 ? 1 : 0;
            input.speed_source_blend = transport.speed_source_blend;
            input.gnss_satellites = static_cast<int32_t>(transport.gnss_satellites);
            input.gnss_horizontal_accuracy_m = transport.gnss_horizontal_accuracy_m;
        }
    }

    if (shadowPlan.wanted) {
        if (rustDrives) {
            // Release sürüş hattı: yayınlanan paket Rust'ındır. C++ referansı
            // yalnız shadow flag açıkken adım atmıştır.
            runRustDriveFrame(shadowPlan, runCppEcu ? pack : nullptr, pack);
        } else {
            runShadowFrame(shadowPlan, pack);
        }
    }

    env->SetDoubleArrayRegion(outTelemetryBuffer, 0, TELEMETRY_PACK_SIZE, pack);
}

// --- Rust cluster köprüsü ---------------------------------------------------

JNIEXPORT jboolean JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeEnsureClusterEngine(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jdouble totalKm,
    jdouble tankL,
    jdouble ambientC
) {
    std::scoped_lock lock(g_engine.shadowMutex);
    // §1.4: bu çağrı yalnız tohumu dondurur; handle **flag açılırken** yaratılır.
    // Böylece açılışta flag kapalıyken tek bir `mc_*` çağrısı olmaz (A1).
    g_engine.seedTotalKm = totalKm;
    g_engine.seedTankL = tankL;
    g_engine.seedAmbientC = ambientC;
    g_engine.hasSeed = true;
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeActivateRustEngine(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jdouble totalKm,
    jdouble tankL,
    jdouble ambientC
) {
    std::scoped_lock lock(g_engine.shadowMutex);

    // v6.0: Release builds default to Rust (rustDrives already true via
    // MOTOCROSS_RUST_ENGINE). Rollback (`-Pmotocross.rustEngine=false`)
    // forces C++ by setting MOTOCROSS_RUST_ENGINE=0. This call creates the
    // Rust handle, mirrors config, and ensures the session is armed. In debug
    // builds this is a no-op unless explicitly called for testing. If engine
    // creation fails we fall back to C++ by clearing rustDrives.
    g_engine.seedTotalKm = totalKm;
    g_engine.seedTankL = tankL;
    g_engine.seedAmbientC = ambientC;
    g_engine.hasSeed = true;

    if (!createShadowEngineLocked()) {
        g_engine.rustDrives.store(false, std::memory_order_relaxed);
        return JNI_FALSE;
    }
    g_engine.rustDrives.store(true, std::memory_order_relaxed);
    g_engine.shadowSessionDisabled.store(false, std::memory_order_relaxed);
    mirrorConfigurationLocked();
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIsClusterEngineAvailable(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    std::scoped_lock lock(g_engine.shadowMutex);
    return g_engine.rustEngine != nullptr ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeDestroyClusterEngine(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    // Idempotent: Activity sonu, process sonu ve (debug) toggle-off aynı yolu
    // kullanır. Release sürüş hattında flag kapatmak motoru bırakmaz.
    std::scoped_lock lock(g_engine.shadowMutex);
    destroyShadowSessionLocked();
}

JNIEXPORT jboolean JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetShadowEnabled(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jboolean enabled
) {
    std::scoped_lock lock(g_engine.shadowMutex);
    if (!enabled) {
        if (g_engine.rustDrives.load(std::memory_order_relaxed)) {
            // v6.0: Rust sürüş hattı açıkken flag yalnız karşılaştırmayı
            // kapatır. Motoru bırakmak sürüşü C++'a döndürürdü; o karar
            // `-Pmotocross.rustEngine=false` rollback derlemesinindir.
            g_engine.shadowEnabled.store(false, std::memory_order_relaxed);
            return JNI_TRUE;
        }
        // §1.4: flag kapanınca handle `mc_engine_destroy` ile bırakılır; sonraki
        // kare C++ değerlerini görür (A7, yeniden başlatma gerekmez).
        destroyShadowSessionLocked();
        return JNI_TRUE;
    }
    if (!createShadowEngineLocked()) {
        g_engine.rustAvailable.store(false, std::memory_order_relaxed);
        return JNI_FALSE;
    }
    resetShadowCountersLocked();
    g_engine.clusterValid = false;
    std::fill(g_engine.clusterPacket, g_engine.clusterPacket + CLUSTER_PACK_SIZE, 0.0);
    g_engine.shadowSessionDisabled.store(false, std::memory_order_relaxed);
    g_engine.shadowEnabled.store(true, std::memory_order_relaxed);
    // Toggle-on: uygulamanın o ana kadar bildirdiği **tüm** ayarlar ilk
    // step'ten önce bir kez aynalanır (§1.4). Handle zaten varsa da aynı yol.
    mirrorConfigurationLocked();
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeReadClusterState(
    JNIEnv* env,
    jobject /*thiz*/,
    jdoubleArray out
) {
    if (out == nullptr || env->GetArrayLength(out) < CLUSTER_PACK_SIZE) return JNI_FALSE;
    std::scoped_lock lock(g_engine.shadowMutex);
    if (!g_engine.rustDrives.load(std::memory_order_relaxed) &&
        !g_engine.shadowEnabled.load(std::memory_order_relaxed)) {
        return JNI_FALSE;
    }
    if (g_engine.shadowSessionDisabled.load(std::memory_order_relaxed)) return JNI_FALSE;
    if (!g_engine.clusterValid) return JNI_FALSE;
    env->SetDoubleArrayRegion(out, 0, CLUSTER_PACK_SIZE, g_engine.clusterPacket);
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeReadShadowStats(
    JNIEnv* env,
    jobject /*thiz*/,
    jdoubleArray out
) {
    if (out == nullptr || env->GetArrayLength(out) < SHADOW_STATS_SIZE) return 0;
    jdouble values[SHADOW_STATS_SIZE];
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        const ShadowCounters& stats = g_engine.shadow;
        values[0] = static_cast<double>(stats.frames);
        values[1] = static_cast<double>(stats.compared);
        values[2] = static_cast<double>(stats.warmupSkipped);
        values[3] = static_cast<double>(stats.skipped);
        values[4] = static_cast<double>(stats.mismatchFrames);
        values[5] = static_cast<double>(stats.transportMismatchFrames);
        values[6] = static_cast<double>(stats.ringRows);
        values[7] = static_cast<double>(stats.ringOverruns);
        values[8] = stats.lastStepUs;
        values[9] = stats.maxStepUs;
        values[10] = g_engine.shadowSessionDisabled.load(std::memory_order_relaxed) ? 1.0 : 0.0;
        values[11] = static_cast<double>(stats.disabledReason);
        values[12] = g_engine.rustAvailable.load(std::memory_order_relaxed) ? 1.0 : 0.0;
        values[13] = g_engine.clusterValid ? 1.0 : 0.0;
        values[14] = static_cast<double>(g_engine.rustApiVersion);
        values[15] = static_cast<double>(g_engine.rustClusterApiVersion);
        values[16] = g_engine.shadowEnabled.load(std::memory_order_relaxed) ? 1.0 : 0.0;
        // Kanıt sayacı (A1): flag kapalıyken startup + bike config + drive mode
        // değişimi sonrası 0 kalmalı. `resetShadowCountersLocked` sıfırlamaz.
        values[17] = static_cast<double>(g_engine.mcCallsTotal);
    }
    env->SetDoubleArrayRegion(out, 0, SHADOW_STATS_SIZE, values);
    return SHADOW_STATS_SIZE;
}

JNIEXPORT jint JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeReadShadowHistogram(
    JNIEnv* env,
    jobject /*thiz*/,
    jdoubleArray out
) {
    if (out == nullptr || env->GetArrayLength(out) < SHADOW_HISTOGRAM_SIZE) return 0;
    jdouble values[SHADOW_HISTOGRAM_SIZE];
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        for (int slot = 0; slot < TELEMETRY_PACK_SIZE; ++slot) {
            values[slot] = static_cast<double>(g_engine.shadow.slotCount[slot]);
            values[TELEMETRY_PACK_SIZE + slot] = g_engine.shadow.slotMaxRatio[slot];
        }
    }
    env->SetDoubleArrayRegion(out, 0, SHADOW_HISTOGRAM_SIZE, values);
    return SHADOW_HISTOGRAM_SIZE;
}

JNIEXPORT jint JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeReadShadowRing(
    JNIEnv* env,
    jobject /*thiz*/,
    jdoubleArray out
) {
    if (out == nullptr) return 0;
    const jsize capacityRows = env->GetArrayLength(out) / SHADOW_RING_WIDTH;
    if (capacityRows <= 0) return 0;
    jint rows = 0;
    {
        std::scoped_lock lock(g_engine.shadowMutex);
        rows = std::min<int>(g_engine.shadow.ringRows, static_cast<int>(capacityRows));
        for (int row = 0; row < rows; ++row) {
            env->SetDoubleArrayRegion(
                out,
                row * SHADOW_RING_WIDTH,
                SHADOW_RING_WIDTH,
                g_engine.shadowRing[row]
            );
        }
    }
    return rows;
}

JNIEXPORT void JNICALL
Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetShadowStats(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    std::scoped_lock lock(g_engine.shadowMutex);
    // Flag ve handle korunur; oturum kapanışı yalnız toggle off/on ile açılır.
    const int32_t disabledReason = g_engine.shadow.disabledReason;
    const bool sessionDisabled = g_engine.shadowSessionDisabled.load(std::memory_order_relaxed);
    resetShadowCountersLocked();
    g_engine.shadow.disabledReason = disabledReason;
    g_engine.shadowSessionDisabled.store(sessionDisabled, std::memory_order_relaxed);
}

} // extern "C"
