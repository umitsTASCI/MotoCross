// MotoCross parity harness.
//
// Builds the C++20 NDK core for the host, drives it through deterministic
// scenarios and writes the exact values the Rust port must reproduce.
//
//   reference.exe <output-directory>
//
// The generated CSV files are committed under rust/parity/golden/ and are read
// by `cargo test -p motocross-core --test parity`.
//
// This file is a development tool: it is not part of the Android build.

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <iomanip>
#include <locale>
#include <string>
#include <vector>

#include "acoustic/AcousticFftRpmDetector.hpp"
#include "kalman/MountCalibrator.hpp"
#include "kalman/StrapdownINS15StateEKF.hpp"
#include "math/Matrix3x3.hpp"
#include "physics/VirtualEcuPhysicsEngine.hpp"

namespace {

constexpr double PI = 3.14159265358979323846;
constexpr double GRAVITY = 9.80665;
constexpr double DT_IMU = 1.0 / 400.0;
constexpr double DT_PHYSICS = 1.0 / 120.0;

using oemcluster::math::Mat3d;
using oemcluster::math::Vec3d;

std::ofstream openCsv(const std::string& path, const std::string& header) {
    std::ofstream out(path, std::ios::binary);
    out.imbue(std::locale::classic());
    out << std::setprecision(17);
    out << header << "\n";
    return out;
}

void row(std::ofstream& out, const double* values, int count) {
    for (int i = 0; i < count; ++i) {
        if (i != 0) out << ',';
        out << values[i];
    }
    out << "\n";
}

// Rotation from bike frame to phone frame: Rz(yaw) * Ry(pitch) * Rx(roll).
Mat3d bikeToPhone(double rollDeg, double pitchDeg, double yawDeg) {
    const double r = rollDeg * PI / 180.0;
    const double p = pitchDeg * PI / 180.0;
    const double y = yawDeg * PI / 180.0;

    const double cr = std::cos(r), sr = std::sin(r);
    const double cp = std::cos(p), sp = std::sin(p);
    const double cy = std::cos(y), sy = std::sin(y);

    Mat3d m;
    m.m[0][0] = cy * cp;
    m.m[0][1] = cy * sp * sr - sy * cr;
    m.m[0][2] = cy * sp * cr + sy * sr;
    m.m[1][0] = sy * cp;
    m.m[1][1] = sy * sp * sr + cy * cr;
    m.m[1][2] = sy * sp * cr - cy * sr;
    m.m[2][0] = -sp;
    m.m[2][1] = cp * sr;
    m.m[2][2] = cp * cr;
    return m;
}

double smoothstep(double t) {
    const double x = std::clamp(t, 0.0, 1.0);
    return x * x * (3.0 - 2.0 * x);
}

// Speed profile shared by every scenario: idle, ramp to 50 m/s, cruise,
// brake to a stop. Returns m/s; `ax` receives the analytic derivative.
double speedProfile(double t, double* ax) {
    constexpr double vMax = 50.0;
    if (t < 1.0) {
        if (ax) *ax = 0.0;
        return 0.0;
    }
    if (t < 6.0) {
        const double u = (t - 1.0) / 5.0;
        if (ax) *ax = vMax * 6.0 * u * (1.0 - u) / 5.0;
        return vMax * smoothstep(u);
    }
    if (t < 7.0) {
        const double u = (t - 6.0) / 1.0;
        if (ax) *ax = -vMax * 6.0 * u * (1.0 - u) / 1.0;
        return vMax * (1.0 - smoothstep(u));
    }
    if (ax) *ax = 0.0;
    return 0.0;
}

double leanProfile(double t) {
    if (t < 1.0) return 0.0;
    return 24.0 * PI / 180.0 * std::sin((t - 1.0) * 1.9);
}

double pitchProfile(double t) {
    // A 12 degree wheelie between t=3.2 and t=4.4, with smooth ramps.
    if (t < 3.2 || t > 4.4) return 0.0;
    if (t < 3.4) return 12.0 * PI / 180.0 * smoothstep((t - 3.2) / 0.2);
    if (t < 4.2) return 12.0 * PI / 180.0;
    return 12.0 * PI / 180.0 * (1.0 - smoothstep((t - 4.2) / 0.2));
}

void configureBike(oemcluster::physics::VirtualEcuPhysicsEngine& ecu) {
    oemcluster::physics::NativeBikeMechanicalConfig cfg{};
    cfg.cylinderCount = 2;
    cfg.frontSprocketTeeth = 16;
    cfg.rearSprocketTeeth = 43;
    cfg.primaryReductionRatio = 2.647;
    cfg.gearCount = 6;
    cfg.transmissionTypeCode = 1;
    cfg.drivetrainEfficiency = 0.93;
    cfg.gearRatios = {2.846, 1.947, 1.545, 1.300, 1.130, 0.967, 0.844, 0.760};
    cfg.rearTireWidthMm = 180.0;
    cfg.rearTireAspectPercent = 55.0;
    cfg.rearTireRimInch = 17.0;
    cfg.rearTireCrownRadiusMm = 84.0;
    cfg.rearTireSquishFactor = 0.974;
    cfg.idleRpm = 1250.0;
    cfg.maxTorqueRpm = 6500.0;
    cfg.maxTorqueNm = 68.0;
    cfg.maxPowerRpm = 9000.0;
    cfg.redlineRpm = 10000.0;
    cfg.revLimiterRpm = 10500.0;
    cfg.totalMassKg = 184.0;
    cfg.dragCdA = 0.39;
    cfg.torqueCurveCount = 16;
    cfg.torqueRpmPoints = {1000, 2000, 3000, 4000, 5000, 6000, 6500, 7000,
                           7500, 8000, 8500, 9000, 9500, 10000, 10300, 10500};
    cfg.torqueNmPoints = {42, 52, 58, 62, 66, 68, 68, 66,
                          63, 59, 55, 51, 46, 39, 32, 24};
    ecu.setBikeMechanicalConfig(cfg);
    ecu.setShiftLightSettings(true, 8800.0, 9800.0, 0.18, 1000.0);
    ecu.setDriveModeSettings(1, 0.45, 0.90, 0.30, 0.60);
    ecu.setRideAnalyzerSettings(true, 5.0, 3.8);
}

void writeMount(const std::string& dir) {
    auto out = openCsv(dir + "/mount.csv",
                       "sample,zx,zy,zz,xx,xy,xz,yx,yy,yz,gravity_aligned,forward_pca_aligned");

    oemcluster::kalman::MountCalibrator mount;
    const Mat3d r = bikeToPhone(8.0, 20.0, 5.0);

    double t = 0.0;
    int sample = 0;
    for (; sample < 2000; ++sample, t += DT_IMU) {
        double ax = 0.0;
        const double speed = speedProfile(t, &ax);
        const double lean = leanProfile(t);
        const Vec3d aBike{ax, speed * speed * std::tan(lean) / 30.0, GRAVITY};
        const Vec3d aPhone = r.multiply(aBike);
        mount.ingestImuSample(aPhone, Vec3d{0.0, 0.0, 0.0}, speed);

        if (sample % 100 == 0 || sample == 1999) {
            const Mat3d m = mount.getRotationPhoneToBike();
            const double values[12] = {
                static_cast<double>(sample),
                m.m[0][0], m.m[0][1], m.m[0][2],
                m.m[1][0], m.m[1][1], m.m[1][2],
                m.m[2][0], m.m[2][1], m.m[2][2],
                mount.isGravityAligned() ? 1.0 : 0.0,
                mount.isForwardPcaAligned() ? 1.0 : 0.0,
            };
            row(out, values, 12);
        }
    }
}

void writeEkf(const std::string& dir) {
    auto out = openCsv(dir + "/ekf.csv",
                       "frame,true_speed_ms,true_ax,true_ay,jerk,lean_deg,pitch_deg,"
                       "gnss_age,gnss_acc,stationary,blend,disp_kmh,disp_299_kmh,is299");

    oemcluster::kalman::MountCalibrator mount;
    oemcluster::kalman::StrapdownINS15StateEKF ekf;
    const Mat3d r = bikeToPhone(8.0, 20.0, 5.0);

    constexpr int frames = 960;  // 8 seconds at 120 Hz
    int imuSample = 0;
    int frame = 0;
    for (; frame < frames; ++frame) {
        const double frameTime = frame * DT_PHYSICS;
        // Feed every 400 Hz sample that precedes this 120 Hz frame.
        while (imuSample * DT_IMU < frameTime) {
            const double t = imuSample * DT_IMU;
            double ax = 0.0;
            const double speed = speedProfile(t, &ax);
            const double lean = leanProfile(t);
            const double lateral = speed * speed * std::tan(lean) / 30.0;
            const Vec3d aBike{ax, lateral, GRAVITY};
            mount.ingestImuSample(r.multiply(aBike), Vec3d{0.0, 0.0, 0.0}, speed);
            ekf.predict400Hz(
                static_cast<int64_t>(t * 1e9),
                DT_IMU,
                mount.transformAccelToBikeFrame(r.multiply(aBike)),
                Vec3d{0.0, 0.0, 0.0},
                mount.isGravityAligned());
            ++imuSample;
        }

        // 10 Hz GNSS Doppler with 50 ms transport lag.
        if (frame % 12 == 0) {
            const double gnssTime = frameTime - 0.05;
            double ignored = 0.0;
            const double gnssSpeed = gnssTime > 0.0 ? speedProfile(gnssTime, &ignored) : 0.0;
            ekf.updateGnssDopplerOosm(
                static_cast<int64_t>(frameTime * 1e9),
                gnssSpeed,
                0.0,
                0.0,
                0.18,
                0.05);
        }

        ekf.stepSpeedAndFreshness120Hz(DT_PHYSICS);
        bool is299 = false;
        const double displayed = ekf.computeDisplayedSpeedKmh(false, 0.05, false, is299);
        bool is299Jp = false;
        const double displayedJp = ekf.computeDisplayedSpeedKmh(true, 0.05, true, is299Jp);

        const double values[14] = {
            static_cast<double>(frame),
            ekf.getTrueSpeedMs(),
            ekf.getTrueLongitudinalAccelMs2(),
            ekf.getLateralAccelMs2(),
            ekf.getLongitudinalJerkMs3(),
            ekf.getLeanAngleDeg(),
            ekf.getPitchAngleDeg(),
            ekf.getGnssAgeSec(),
            ekf.getGnssSpeedAccuracyMs(),
            ekf.isStationary() ? 1.0 : 0.0,
            ekf.getSpeedSourceBlend(),
            displayed,
            displayedJp,
            is299Jp ? 1.0 : 0.0,
        };
        row(out, values, 14);
    }
}

void writeEcu(const std::string& dir) {
    auto out = openCsv(dir + "/ecu.csv",
                       "frame,rpm,norm,peak,deriv,stage1,stage2,shift_state,flash,invert,"
                       "gear,neutral,clutch,trans_state,anim,tire_r,slip,night,ign_phase,"
                       "ign_progress,hp,torque,tc,wheelie_active,summary,wheelie_angle,"
                       "wheelie_dur,wheelie_dist,max_angle,longest_dur,longest_dist,confidence");

    oemcluster::physics::VirtualEcuPhysicsEngine ecu;
    configureBike(ecu);
    ecu.triggerIgnitionNeedleSweep(0);

    constexpr int frames = 960;
    for (int frame = 0; frame < frames; ++frame) {
        const double t = frame * DT_PHYSICS;
        double ax = 0.0;
        const double speed = speedProfile(t, &ax);

        if (frame == 540) ecu.updateAmbientLightLux(2.0f, 0);   // 4.5 s: night
        if (frame == 600) ecu.updateAmbientLightLux(8000.0f, 0); // 5.0 s: day

        const auto o = ecu.stepPhysics120Hz(
            static_cast<int64_t>(t * 1e9),
            DT_PHYSICS,
            speed,
            ax,
            leanProfile(t),
            pitchProfile(t),
            0.0,
            0.0);

        const double values[32] = {
            static_cast<double>(frame),
            o.actualEngineRpm,
            o.normalizedRpmRatio,
            o.peakHoldRpm,
            o.rpmDerivativePerSec,
            o.stage1ShiftRpm,
            o.stage2ShiftRpm,
            static_cast<double>(o.shiftLightStateCode),
            o.shiftFlashPhaseOn ? 1.0 : 0.0,
            o.fullColorInversionActive ? 1.0 : 0.0,
            static_cast<double>(o.currentGear),
            o.isNeutral ? 1.0 : 0.0,
            o.isClutchPulled ? 1.0 : 0.0,
            static_cast<double>(o.transmissionStateCode),
            static_cast<double>(o.gearShiftAnimProgress),
            o.effectiveTireRadiusMm,
            o.slipRatioLambda,
            static_cast<double>(o.nightModeFactor),
            static_cast<double>(o.ignitionBootPhaseCode),
            static_cast<double>(o.ignitionSweepProgress),
            o.estimatedWheelHp,
            o.estimatedWheelTorqueNm,
            o.tractionControlActive ? 1.0 : 0.0,
            o.isWheelieActive ? 1.0 : 0.0,
            o.isWheelieSummaryVisible ? 1.0 : 0.0,
            o.wheelieAngleDeg,
            o.currentWheelieDurationSec,
            o.currentWheelieDistanceMeters,
            o.maxWheelieAngleDeg,
            o.longestWheelieDurationSec,
            o.longestWheelieDistanceMeters,
            o.gearConfidence,
        };
        row(out, values, 32);
    }
}

void writeAcoustic(const std::string& dir) {
    auto out = openCsv(dir + "/acoustic.csv", "case,window,rpm,confidence");

    constexpr size_t block = oemcluster::acoustic::AcousticFftRpmDetector::FFT_SIZE;
    std::vector<float> buffer(block);

    // Deterministic pseudo-noise so the spectrum is not perfectly clean.
    uint32_t lcg = 0x12345678u;
    const auto noise = [&lcg]() {
        lcg = lcg * 1664525u + 1013904223u;
        return (static_cast<double>(lcg >> 8) / 16777216.0) * 2.0 - 1.0;
    };

    const double frequencies[3] = {60.0, 90.0, 150.0};  // 2-cyl: 3600, 5400, 9000 rpm
    int caseIndex = 0;
    for (double frequency : frequencies) {
        oemcluster::acoustic::AcousticFftRpmDetector detector;
        detector.setEngineConfiguration(2, 1000.0, 11000.0);
        for (int window = 0; window < 3; ++window) {
            for (size_t i = 0; i < block; ++i) {
                const double phase = 2.0 * PI * frequency * static_cast<double>(i) / 48000.0;
                buffer[i] = static_cast<float>(0.55 * std::sin(phase) + 0.08 * noise());
            }
            detector.processAudioSamples(buffer.data(), buffer.size());
            const double values[4] = {
                static_cast<double>(caseIndex),
                static_cast<double>(window),
                detector.getDetectedAcousticRpm(),
                detector.getSignalConfidence(),
            };
            row(out, values, 4);
        }
        ++caseIndex;
    }

    // Silence must not invent an RPM.
    oemcluster::acoustic::AcousticFftRpmDetector silent;
    silent.setEngineConfiguration(4, 1000.0, 14000.0);
    std::fill(buffer.begin(), buffer.end(), 0.0f);
    silent.processAudioSamples(buffer.data(), buffer.size());
    const double values[4] = {3.0, 0.0, silent.getDetectedAcousticRpm(), silent.getSignalConfidence()};
    row(out, values, 4);
}

void writePack(const std::string& dir) {
    std::string header = "frame";
    for (int i = 0; i < 46; ++i) header += ",p" + std::to_string(i);
    auto out = openCsv(dir + "/pack.csv", header);

    oemcluster::kalman::MountCalibrator mount;
    oemcluster::kalman::StrapdownINS15StateEKF ekf;
    oemcluster::acoustic::AcousticFftRpmDetector acoustic;
    oemcluster::physics::VirtualEcuPhysicsEngine ecu;
    configureBike(ecu);
    acoustic.setEngineConfiguration(2, 1250.0, 10500.0);

    const Mat3d r = bikeToPhone(8.0, 20.0, 5.0);

    constexpr int frames = 960;
    int imuSample = 0;
    for (int frame = 0; frame < frames; ++frame) {
        const double frameTime = frame * DT_PHYSICS;
        while (imuSample * DT_IMU < frameTime) {
            const double t = imuSample * DT_IMU;
            double ax = 0.0;
            const double speed = speedProfile(t, &ax);
            const double lean = leanProfile(t);
            const double lateral = speed * speed * std::tan(lean) / 30.0;
            const Vec3d aBike{ax, lateral, GRAVITY};
            const Vec3d aPhone = r.multiply(aBike);
            mount.ingestImuSample(aPhone, Vec3d{0.0, 0.0, 0.0}, ekf.getTrueSpeedMs());
            ekf.predict400Hz(
                static_cast<int64_t>(t * 1e9),
                DT_IMU,
                mount.transformAccelToBikeFrame(aPhone),
                mount.transformGyroToBikeFrame(Vec3d{0.0, 0.0, 0.0}),
                mount.isGravityAligned());
            ++imuSample;
        }

        if (frame % 12 == 0) {
            const double gnssTime = frameTime - 0.05;
            double ignored = 0.0;
            const double gnssSpeed = gnssTime > 0.0 ? speedProfile(gnssTime, &ignored) : 0.0;
            ekf.updateGnssDopplerOosm(
                static_cast<int64_t>(frameTime * 1e9), gnssSpeed, 0.0, 0.0, 0.18, 0.05);
        }

        ekf.stepSpeedAndFreshness120Hz(DT_PHYSICS);

        const double trueSpeed = ekf.getTrueSpeedMs();
        const auto e = ecu.stepPhysics120Hz(
            static_cast<int64_t>(frameTime * 1e9),
            DT_PHYSICS,
            trueSpeed,
            ekf.getTrueLongitudinalAccelMs2(),
            ekf.getLeanAngleRad(),
            ekf.getPitchAngleRad(),
            0.0,
            0.0);

        bool is299 = false;
        const double displayed = ekf.computeDisplayedSpeedKmh(false, 0.05, false, is299);

        double pack[46];
        pack[0] = trueSpeed;
        pack[1] = trueSpeed * 3.6;
        pack[2] = (e.ignitionBootPhaseCode == 2) ? 299.0 : displayed;
        pack[3] = is299 ? 1.0 : 0.0;
        pack[4] = e.actualEngineRpm;
        pack[5] = e.normalizedRpmRatio;
        pack[6] = e.peakHoldRpm;
        pack[7] = e.rpmDerivativePerSec;
        pack[8] = e.stage1ShiftRpm;
        pack[9] = e.stage2ShiftRpm;
        pack[10] = static_cast<double>(e.shiftLightStateCode);
        pack[11] = e.shiftFlashPhaseOn ? 1.0 : 0.0;
        pack[12] = e.fullColorInversionActive ? 1.0 : 0.0;
        pack[13] = static_cast<double>(e.currentGear);
        pack[14] = e.isNeutral ? 1.0 : 0.0;
        pack[15] = e.isClutchPulled ? 1.0 : 0.0;
        pack[16] = static_cast<double>(e.transmissionStateCode);
        pack[17] = static_cast<double>(e.gearShiftAnimProgress);
        pack[18] = ekf.getLeanAngleDeg();
        pack[19] = ekf.getPitchAngleDeg();
        pack[20] = ekf.getTrueLongitudinalAccelMs2();
        pack[21] = ekf.getLateralAccelMs2() / GRAVITY;
        pack[22] = ekf.getLongitudinalJerkMs3();
        pack[23] = e.effectiveTireRadiusMm;
        pack[24] = e.slipRatioLambda;
        pack[25] = static_cast<double>(e.nightModeFactor);
        pack[26] = static_cast<double>(e.ignitionBootPhaseCode);
        pack[27] = static_cast<double>(e.ignitionSweepProgress);
        pack[28] = e.estimatedWheelHp;
        pack[29] = e.estimatedWheelTorqueNm;
        pack[30] = e.tractionControlActive ? 1.0 : 0.0;
        pack[31] = e.isWheelieActive ? 1.0 : 0.0;
        pack[32] = e.isWheelieSummaryVisible ? 1.0 : 0.0;
        pack[33] = e.wheelieAngleDeg;
        pack[34] = e.currentWheelieDurationSec;
        pack[35] = e.currentWheelieDistanceMeters;
        pack[36] = e.maxWheelieAngleDeg;
        pack[37] = e.longestWheelieDurationSec;
        pack[38] = e.longestWheelieDistanceMeters;
        pack[39] = e.gearConfidence;
        pack[40] = ekf.getGnssAgeSec();
        pack[41] = ekf.getGnssSpeedAccuracyMs();
        pack[42] = ekf.isStationary() ? 1.0 : 0.0;
        pack[43] = ekf.getSpeedSourceBlend();
        pack[44] = 0.0;
        pack[45] = 99.0;

        double values[47];
        values[0] = static_cast<double>(frame);
        for (int i = 0; i < 46; ++i) values[i + 1] = pack[i];
        row(out, values, 47);
    }
}

}  // namespace

int main(int argc, char** argv) {
    const std::string dir = argc > 1 ? argv[1] : ".";
    writeMount(dir);
    writeEkf(dir);
    writeEcu(dir);
    writeAcoustic(dir);
    writePack(dir);
    std::printf("wrote parity fixtures to %s\n", dir.c_str());
    return 0;
}
