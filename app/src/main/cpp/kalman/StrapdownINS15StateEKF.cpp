#include "StrapdownINS15StateEKF.hpp"
#include <cmath>
#include <algorithm>

namespace oemcluster::kalman {

/*
 * EKSEN VE İŞARET KURALLARI (şasi ekseni: X_b ileri, Y_b sol, Z_b yukarı, sağ-el kuralı)
 *  - Pitch (phi_pitch): burun YUKARI pozitif. Sağ-el kuralına göre +w_y burnu AŞAĞI çevirir,
 *    bu yüzden d(phi_pitch)/dt = -w_y.
 *  - Lean (theta_lean): SAĞA yatış pozitif (+w_x sol tarafı kaldırır = sağa yatış).
 *  - Yaw: +w_z sola dönüş. Sola dönüşte motosiklet sola yatar (negatif theta), dolayısıyla
 *    kinematik yatış = arctan(-(v * w_yaw) / g). (Şartnamedeki formül işaret kuralından bağımsız
 *    büyüklüğü verir; burada işaret bu eksen tanımına göre uygulanır.)
 *  - İvmeölçer özgül kuvvet ölçer: dururken burun-yukarı phi eğiminde a_x = +g*sin(phi).
 */

StrapdownINS15StateEKF::StrapdownINS15StateEKF() noexcept {
    reset();
}

void StrapdownINS15StateEKF::reset() noexcept {
    state_.fill(0.0);
    // Başlangıç kovaryans değerleri
    P_[0] = 1.0;  P_[1] = 1.0;  P_[2] = 1.0;        // Konum
    P_[3] = 0.25; P_[4] = 0.10; P_[5] = 0.10;       // Hız
    P_[6] = 0.01; P_[7] = 0.01; P_[8] = 0.05;       // Roll (Lean), Pitch, Yaw
    P_[9] = 0.08; P_[10] = 0.08; P_[11] = 0.08;     // İvmeölçer Bias
    P_[12] = 0.002; P_[13] = 0.002; P_[14] = 0.002; // Jiroskop Bias

    P_v_bax_ = 0.0;
    P_v_pitch_ = 0.0;
    lastTrueAxMs2_ = 0.0;
    stationaryResidualAxMs2_ = 0.0;
    prevTrueAxMs2_ = 0.0;
    lastTrueAyMs2_ = 0.0;
    filteredJerkXMs3_ = 0.0;
    ringHead_ = 0;
    ringCount_ = 0;

    gnssSpeedMs_ = 0.0;
    hasGnssFix_ = false;
    gnssSpeedAccuracyMs_ = 0.0;
    gnssAgeSec_ = 0.0;
    lastPredictTimestampNanos_ = 0;
    lastGnssArrivalNanos_ = 0;
    lastGnssMeasurementNanos_ = 0;
    stationaryTimerSec_ = 0.0;
    gnssStillTimerSec_ = 0.0;
    stationary_ = true;
    lastAcceptedGnssMs_ = 0.0;
    filteredGnssAccelMs2_ = 0.0;
    outputSpeedMs_ = 0.0;
}

double StrapdownINS15StateEKF::getGnssAgeSec() const noexcept {
    if (!hasGnssFix_) return 1.0e9;
    return std::max(0.0, gnssAgeSec_);
}

double StrapdownINS15StateEKF::getSpeedSourceBlend() const noexcept {
    if (!hasGnssFix_) return 0.0;
    const double age = getGnssAgeSec();
    if (age <= 2.5) return 1.0;
    if (age >= 4.5) return 0.0;
    return 1.0 - ((age - 2.5) / 2.0);
}

double StrapdownINS15StateEKF::getTrueSpeedMs() const noexcept {
    return std::clamp(outputSpeedMs_, 0.0, SPEED_HARD_LIMIT_MS);
}

double StrapdownINS15StateEKF::computeRawTrueSpeedMs() const noexcept {
    if (!hasGnssFix_) {
        return 0.0;
    }
    const double age = getGnssAgeSec();
    if (age <= 2.5) {
        return std::clamp(gnssSpeedMs_, 0.0, SPEED_HARD_LIMIT_MS);
    }
    const double fade = std::clamp(1.0 - ((age - 2.5) / 2.0), 0.0, 1.0);
    return std::clamp(gnssSpeedMs_ * fade, 0.0, SPEED_HARD_LIMIT_MS);
}

void StrapdownINS15StateEKF::stepSpeedAndFreshness120Hz(double dtSec) noexcept {
    const double safeDt = std::clamp(dtSec, 0.0, 0.25);
    if (!hasGnssFix_) {
        gnssSpeedMs_ = 0.0;
        state_[3] = 0.0;
        outputSpeedMs_ = 0.0;
        filteredGnssAccelMs2_ = 0.0;
        stationary_ = true;
        return;
    }

    gnssAgeSec_ += safeDt;
    const double effectiveTarget = computeRawTrueSpeedMs();
    if (gnssAgeSec_ > 4.5) {
        filteredGnssAccelMs2_ = 0.0;
    }

    const double tau = (effectiveTarget <= 0.05 || effectiveTarget < outputSpeedMs_) ? 0.10 : 0.13;
    const double alpha = (safeDt > 0.0) ? (1.0 - std::exp(-safeDt / tau)) : 0.0;
    outputSpeedMs_ += (effectiveTarget - outputSpeedMs_) * alpha;

    if (effectiveTarget == 0.0 && outputSpeedMs_ < 0.20) {
        outputSpeedMs_ = 0.0;
        filteredGnssAccelMs2_ = 0.0;
    }

    state_[3] = outputSpeedMs_;
    state_[0] += outputSpeedMs_ * safeDt;
    stationary_ = (outputSpeedMs_ < 0.22 && effectiveTarget < 0.22);
}

void StrapdownINS15StateEKF::zeroLeanAndPitchNow() noexcept {
    state_[6] = 0.0;
    state_[7] = 0.0;
}

void StrapdownINS15StateEKF::propagateSingleStep(
    double dt,
    const math::Vec3d& accelBike,
    const math::Vec3d& gyroBike,
    bool speedIntegrationAllowed
) noexcept {
    // 400 Hz'lik IMU akışında zaman damgası boşlukları (ör. GC/thread pause) hızın
    // tek adımda fırlamasına yol açmasın. 20 ms'den büyük boşluklar alt adımlara
    // bölünmüş gibi kabul edilir.
    const double safeDt = std::clamp(dt, 0.0005, 0.020);

    // Jiroskop bias arındırılmış açısal hızlar [rad/s]
    const double wx = gyroBike.x - state_[12]; // Roll rate (Yatış açısal hızı)
    const double wy = gyroBike.y - state_[13]; // Pitch rate (Y_b sola bakar: +wy = burun aşağı)
    const double wz = gyroBike.z - state_[14]; // Yaw rate (Sapma açısal hızı)

    const double totalAccelNorm = accelBike.norm();
    const double gyroNorm = gyroBike.norm();
    const double accelDeviation = std::abs(totalAccelNorm - GRAVITY_MPS2);
    const double locationSpeed = std::clamp(outputSpeedMs_, 0.0, SPEED_HARD_LIMIT_MS);

    // Duruş yargısı (yalnızca eğim/bias hizalaması için): hız IMU'dan asla entegre edilmez.
    const bool imuQuiet = (gyroNorm < 0.045) && (accelDeviation < 0.22);
    const bool imuStationary = (locationSpeed < 0.35) && imuQuiet;

    if (imuStationary) {
        stationaryTimerSec_ += safeDt;
    } else if (locationSpeed > 0.6 || gyroNorm > 0.08 || accelDeviation > 0.35) {
        stationaryTimerSec_ = 0.0;
    }

    // -------------------------------------------------------------------------
    // Yokuş eğimi (phi_pitch): jiroskop entegrasyonu (burun-yukarı pozitif => -wy)
    // İvmeölçerden mutlak eğim düzeltmesi YALNIZCA hareketsizken yapılır.
    // -------------------------------------------------------------------------
    double pitchRad = state_[7] - wy * safeDt;
    if (imuStationary) {
        const double accelPitch = std::asin(std::clamp(accelBike.x / GRAVITY_MPS2, -0.7, 0.7));
        pitchRad = 0.985 * pitchRad + 0.015 * accelPitch;
    }
    state_[7] = std::clamp(pitchRad, -1.20, 1.20);

    // -------------------------------------------------------------------------
    // İvme çıktısı (G-metre / ECU): duruşta sıfırlanır, hareket halinde hizalanmış
    // IMU veya GNSS dv/dt ivmesi kullanılır. Hız durumu IMU entegrasyonuna kapalıdır.
    // -------------------------------------------------------------------------
    const double rawUnbiasedAx = accelBike.x - GRAVITY_MPS2 * std::sin(state_[7]) - state_[9];
    const double axTrue = stationary_
        ? 0.0
        : (speedIntegrationAllowed
               ? std::clamp(rawUnbiasedAx, -11.5, 11.5)
               : filteredGnssAccelMs2_);
    const double ayTrue = std::clamp(accelBike.y - state_[10], -12.0, 12.0);

    if (imuStationary) {
        stationaryResidualAxMs2_ = 0.90 * stationaryResidualAxMs2_ + 0.10 * std::clamp(rawUnbiasedAx, -2.0, 2.0);
    } else {
        stationaryResidualAxMs2_ = 0.0;
    }

    const double rawJerkX = (axTrue - prevTrueAxMs2_) / safeDt;
    filteredJerkXMs3_ = stationary_ ? 0.0 : (0.82 * filteredJerkXMs3_ + 0.18 * std::clamp(rawJerkX, -80.0, 80.0));
    prevTrueAxMs2_ = axTrue;
    lastTrueAxMs2_ = axTrue;
    lastTrueAyMs2_ = ayTrue;

    // Hız daima konum tabanlıdır (IMU ivmeölçer hızı sürüklemez).
    state_[3] = computeRawTrueSpeedMs();

    // -------------------------------------------------------------------------
    // Bölüm 2.4: Gerçek Viraj Yatış Açısı (True Lean Angle - theta_lean)
    // -------------------------------------------------------------------------
    const double leanPrev = state_[6];
    const double yawRateWorld = wz * std::cos(leanPrev) + wy * std::sin(leanPrev);
    state_[8] += yawRateWorld * safeDt;

    const double thetaKinematic = std::atan(-(locationSpeed * yawRateWorld) / GRAVITY_MPS2);
    const double thetaGyroIntegrated = leanPrev + wx * safeDt;
    double thetaLean = 0.985 * thetaGyroIntegrated + 0.015 * thetaKinematic;

    if (locationSpeed < 1.5 && std::abs(wz) < 0.08) {
        const double staticRoll = std::atan2(accelBike.y, std::max(1.0, accelBike.z));
        thetaLean = 0.98 * thetaLean + 0.02 * staticRoll;
    }
    state_[6] = std::clamp(thetaLean, -1.22, 1.22);

    // Duruş / bias kovaryans güncellemesi
    const double qBiasA = 1e-4 * safeDt;
    const double qPitch = 5e-4 * safeDt;
    P_[7] += qPitch;
    P_[9] += qBiasA;
}

void StrapdownINS15StateEKF::predict400Hz(
    int64_t timestampNanos,
    double dtSec,
    const math::Vec3d& accelBike,
    const math::Vec3d& gyroBike,
    bool speedIntegrationAllowed
) noexcept {
    lastPredictTimestampNanos_ = std::max(lastPredictTimestampNanos_, timestampNanos);
    propagateSingleStep(dtSec, accelBike, gyroBike, speedIntegrationAllowed);

    // OOSM Halka Tamponuna (Ring Buffer) kaydet
    EkfHistorySlot& slot = ringBuffer_[ringHead_];
    slot.timestampNanos = timestampNanos;
    slot.dtSec = dtSec;
    slot.accelBike = accelBike;
    slot.gyroBike = gyroBike;
    slot.state = state_;
    slot.diagP = P_;

    ringHead_ = (ringHead_ + 1) % OOSM_RING_BUFFER_SIZE;
    if (ringCount_ < OOSM_RING_BUFFER_SIZE) {
        ringCount_++;
    }
}

void StrapdownINS15StateEKF::updateGnssDopplerOosm(
    int64_t measurementTimestampNanos,
    double vNorthMs,
    double vEastMs,
    double /*vDownMs*/,
    double speedAccuracyMs,
    double gnssLagSec
) noexcept {
    // -------------------------------------------------------------------------
    // 1) Ölçüm kapısı (gating): bozuk/absürt GNSS paketleri hızı asla kirletmesin.
    //    Yatay Doppler büyüklüğü kullanılır; düşey bileşen (vDown) tek başına
    //    GPS yükseklik gürültüsü nedeniyle hız sıçraması üretir.
    // -------------------------------------------------------------------------
    if (!std::isfinite(vNorthMs) || !std::isfinite(vEastMs) || !std::isfinite(speedAccuracyMs)) {
        return;
    }
    const double vGnss = std::sqrt(vNorthMs * vNorthMs + vEastMs * vEastMs);
    if (!std::isfinite(vGnss) || vGnss < 0.0 || vGnss > 105.0) {
        return;
    }
    const double acceptedSpeedMs = std::min(vGnss, SPEED_HARD_LIMIT_MS);
    const double acc = std::clamp(
        std::isfinite(speedAccuracyMs) ? speedAccuracyMs : 2.0,
        0.05,
        8.0
    );

    const int64_t previousGnssMeasurementNanos = lastGnssMeasurementNanos_;
    const double fixDtSec =
        (previousGnssMeasurementNanos > 0 && measurementTimestampNanos > previousGnssMeasurementNanos)
        ? std::clamp(
              static_cast<double>(measurementTimestampNanos - previousGnssMeasurementNanos) * 1e-9,
              0.04,
              2.5)
        : 0.20;

    if (hasGnssFix_ && fixDtSec >= 0.04 && fixDtSec <= 2.5) {
        const double rawAccel = std::clamp((acceptedSpeedMs - gnssSpeedMs_) / fixDtSec, -16.0, 14.0);
        const double accAlpha = 1.0 - std::exp(-fixDtSec / 0.25);
        filteredGnssAccelMs2_ += accAlpha * (rawAccel - filteredGnssAccelMs2_);
    } else if (acceptedSpeedMs < 0.1) {
        filteredGnssAccelMs2_ = 0.0;
    }

    hasGnssFix_ = true;
    gnssSpeedMs_ = acceptedSpeedMs;
    lastAcceptedGnssMs_ = acceptedSpeedMs;
    gnssSpeedAccuracyMs_ = acc;
    gnssAgeSec_ = std::clamp(std::isfinite(gnssLagSec) ? gnssLagSec : 0.08, 0.0, 1.5);
    lastGnssMeasurementNanos_ = measurementTimestampNanos;
    lastGnssArrivalNanos_ = std::max<int64_t>(1, lastPredictTimestampNanos_);
    state_[3] = acceptedSpeedMs;

    if (acceptedSpeedMs < 0.1) {
        gnssStillTimerSec_ += fixDtSec;
        if (gnssStillTimerSec_ >= 0.5) {
            state_[9] = std::clamp(state_[9] + stationaryResidualAxMs2_ * 0.02, -1.5, 1.5);
        }
        if (outputSpeedMs_ < 0.25) {
            outputSpeedMs_ = 0.0;
            filteredGnssAccelMs2_ = 0.0;
            stationary_ = true;
        }
    } else {
        gnssStillTimerSec_ = 0.0;
        stationaryTimerSec_ = 0.0;
        stationary_ = false;
    }
}

double StrapdownINS15StateEKF::computeDisplayedSpeedKmh(
    bool useOemFactoryBiasMode,
    double oemBiasRatio,
    bool enableJapan299Lock,
    bool& outIs299Locked
) const noexcept {
    const double vTrueKmh = getTrueSpeedMs() * 3.6;
    if (vTrueKmh < 1.0) {
        outIs299Locked = false;
        return 0.0;
    }

    double vDisplayKmh = vTrueKmh;
    if (useOemFactoryBiasMode) {
        // Bölüm 2.3.2: OEM Fabrika Kalibrasyonu Modu (ECE-R39 Standardı)
        // v_display = v_true * (1.0 + bias) + 1.5 km/s (Varsayılan +%5 + 1.5 km/s)
        const double clampedBias = std::clamp(oemBiasRatio, 0.0, 0.10);
        vDisplayKmh = vTrueKmh * (1.0 + clampedBias) + 1.5;
    }

    if (enableJapan299Lock && vDisplayKmh >= 299.0) {
        outIs299Locked = true;
        return 299.0;
    }

    outIs299Locked = false;
    return vDisplayKmh;
}

} // namespace oemcluster::kalman
