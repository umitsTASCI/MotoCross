#pragma once

#include "../math/Matrix3x3.hpp"
#include <array>
#include <cstdint>

namespace oemcluster::kalman {

/**
 * 15-Durumlu EKF (15-State Extended Kalman Filter) Durum İndeksleri:
 *  [0..2]   : Konum hatası / yerel yerdeğiştirme [p_x, p_y, p_z] (m)
 *  [3..5]   : Şasi/NED Hız vektörü [v_x (v_true), v_y, v_z] (m/s)
 *  [6..8]   : Duruş (Attitude) açıları [roll (theta_lean), pitch (phi_pitch), yaw (psi)] (rad)
 *  [9..11]  : İvmeölçer sapması (Accelerometer Bias) [b_ax, b_ay, b_az] (m/s^2)
 *  [12..14] : Jiroskop sapması (Gyroscope Bias) [b_gx, b_gy, b_gz] (rad/s)
 */
struct EkfHistorySlot {
    int64_t timestampNanos{0};
    double dtSec{0.0025};
    math::Vec3d accelBike{0.0, 0.0, 0.0};
    math::Vec3d gyroBike{0.0, 0.0, 0.0};
    std::array<double, 15> state{};
    std::array<double, 15> diagP{};
};

class StrapdownINS15StateEKF {
public:
    static constexpr double GRAVITY_MPS2 = 9.80665;
    static constexpr double SPEED_HARD_LIMIT_MS = 100.0; // ~360 km/h fiziksel üst sınır
    static constexpr size_t OOSM_RING_BUFFER_SIZE = 512; // 400 Hz'de 1.28 saniye geçmiş tamponu

    StrapdownINS15StateEKF() noexcept;

    void reset() noexcept;

    /**
     * Bölüm 2.2: Tahmin Adımı (400 Hz / her 2.5 ms'de bir)
     * Yalnızca duruş (lean/pitch/yaw) ve ivme/jiroskop sapmalarını günceller;
     * hız ölçümü 100% konum/GNSS tabanlıdır (IMU ivmeölçer hızı sürüklemez).
     */
    void predict400Hz(
        int64_t timestampNanos,
        double dtSec,
        const math::Vec3d& accelBike,
        const math::Vec3d& gyroBike,
        bool speedIntegrationAllowed = true
    ) noexcept;

    /**
     * 120 Hz ekran/telemetri adımında saf konum hızını yumuşatır ve sinyal
     * kesildiğinde (2.5 s üzeri tazelik kaybı) hızı sıfıra doğru söndürür.
     */
    void stepSpeedAndFreshness120Hz(double dtSec) noexcept;

    /**
     * Bölüm 2.2: Güncelleme Adımı (GNSS Geldiğinde - OOSM Ring Buffer)
     * GPS'ten gelen 3D Doppler hızı v_GNSS = sqrt(v_N^2 + v_E^2 + v_D^2),
     * halka tampon (Ring Buffer) içindeki (t - tau_lag) anındaki durumla kıyaslanarak
     * Kalman Kazancı K_k üzerinden v_true, b_ax ve phi_pitch sapmasını düzeltir ve
     * tamponu şu anki zamana (t) yeniden entegre eder.
     */
    void updateGnssDopplerOosm(
        int64_t measurementTimestampNanos,
        double vNorthMs,
        double vEastMs,
        double vDownMs,
        double speedAccuracyMs,
        double gnssLagSec = 0.085
    ) noexcept;

    /**
     * Bölüm 2.3: "Saf GPS Hızı" vs. "OEM Fabrikasyon Gösterge Hızı" (ECE-R39)
     * ve Japon Superbike 299 km/s Kilidi hesaplaması.
     */
    double computeDisplayedSpeedKmh(
        bool useOemFactoryBiasMode,
        double oemBiasRatio,
        bool enableJapan299Lock,
        bool& outIs299Locked
    ) const noexcept;

    // Anlık Çıktı Erişimcileri
    double getTrueSpeedMs() const noexcept;
    double getTrueSpeedKmh() const noexcept { return getTrueSpeedMs() * 3.6; }    double getTrueLongitudinalAccelMs2() const noexcept { return lastTrueAxMs2_; }
    double getLateralAccelMs2() const noexcept { return lastTrueAyMs2_; }
    double getLongitudinalJerkMs3() const noexcept { return filteredJerkXMs3_; }
    double getLeanAngleRad() const noexcept { return state_[6]; }
    double getLeanAngleDeg() const noexcept { return state_[6] * (180.0 / 3.14159265358979323846); }
    double getPitchAngleRad() const noexcept { return state_[7]; }
    double getPitchAngleDeg() const noexcept { return state_[7] * (180.0 / 3.14159265358979323846); }
    double getAccelBiasX() const noexcept { return state_[9]; }

    /** GNSS Doppler hızının yaşı [s]. Hiç fix yoksa büyük bir değer döner. */
    double getGnssAgeSec() const noexcept;
    /** Son kabul edilen GNSS hız doğruluğu [m/s]. */
    double getGnssSpeedAccuracyMs() const noexcept { return gnssSpeedAccuracyMs_; }
    /** Araç gerçekten duruyor mu? (GNSS + ZUPT histerezisi) */
    bool isStationary() const noexcept { return stationary_; }
    /** 0.0 = sadece EKF/IMU, 1.0 = taze GNSS Doppler. */
    double getSpeedSourceBlend() const noexcept;

    void zeroLeanAndPitchNow() noexcept;

private:
    void propagateSingleStep(
        double dt,
        const math::Vec3d& accelBike,
        const math::Vec3d& gyroBike,
        bool speedIntegrationAllowed
    ) noexcept;

    /** GNSS öncelikli ham hız tahmini (yumuşatma uygulanmadan). */
    double computeRawTrueSpeedMs() const noexcept;

    std::array<double, 15> state_{};
    std::array<double, 15> P_{}; // 15-durumlu hata kovaryansı (köşegen + çapraz kuplaj)
    double P_v_bax_{0.0};        // Hız ve ivmeölçer sapması çapraz kovaryansı P(v_x, b_ax)
    double P_v_pitch_{0.0};      // Hız ve yokuş eğimi çapraz kovaryansı P(v_x, phi_pitch)

    double lastTrueAxMs2_{0.0};
    double stationaryResidualAxMs2_{0.0};
    double prevTrueAxMs2_{0.0};
    double lastTrueAyMs2_{0.0};
    double filteredJerkXMs3_{0.0};

    // OOSM Halka Tampon (Ring Buffer)
    std::array<EkfHistorySlot, OOSM_RING_BUFFER_SIZE> ringBuffer_{};
    size_t ringHead_{0};
    size_t ringCount_{0};

    // GNSS Doppler hızı ve tazelik takibi (100% konum tabanlı hız kaynağı)
    bool hasGnssFix_{false};
    double gnssSpeedMs_{0.0};
    double gnssSpeedAccuracyMs_{0.0};
    double gnssAgeSec_{0.0};
    int64_t lastPredictTimestampNanos_{0};
    int64_t lastGnssArrivalNanos_{0};
    int64_t lastGnssMeasurementNanos_{0};
    double stationaryTimerSec_{0.0};
    double gnssStillTimerSec_{0.0};
    bool stationary_{true};
    double lastAcceptedGnssMs_{0.0};
    double filteredGnssAccelMs2_{0.0};

    // İbre/ekran için yumuşatılmış hız çıktısı (GNSS merdiven gürültüsünü gizler).
    double outputSpeedMs_{0.0};
};

} // namespace oemcluster::kalman

