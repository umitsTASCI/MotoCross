// G1 golden-replay parity harness: drives the C++ VirtualEcuPhysicsEngine with
// exactly the same 400 Hz input profile as rust/motocross-core/examples/replay.rs
// and prints the same CSV, so the two engines can be diffed line by line.
//
// Usage: parity_replay.exe [output.csv]   (no argument => stdout)

#define _CRT_SECURE_NO_WARNINGS

#include "VirtualEcuPhysicsEngine.hpp"

#include <cmath>
#include <cstdint>
#include <cstdio>

namespace {

constexpr double kDt = 0.0025;
constexpr int kSteps = 24'000;
constexpr int kLogEvery = 40;
constexpr double kSpeedFilter = 0.08;

// Mirrors `fn bike()` in examples/replay.rs: default profile plus the 5-point
// torque curve, then the optimal shift points recomputed from that curve.
oemcluster::physics::NativeBikeMechanicalConfig makeBike() {
    oemcluster::physics::NativeBikeMechanicalConfig bike{};

    constexpr int kPoints = 5;
    const double rpm[kPoints] = {1500.0, 4000.0, 7000.0, 9000.0, 10'000.0};
    const double nm[kPoints] = {20.0, 31.0, 37.0, 33.0, 29.0};
    bike.torqueCurveCount = kPoints;
    for (int i = 0; i < kPoints; ++i) {
        bike.torqueRpmPoints[i] = rpm[i];
        bike.torqueNmPoints[i] = nm[i];
    }

    // setBikeMechanicalConfig() runs recomputeOptimalShiftRpms() itself, just as
    // BikeConfig::recompute_optimal_shift_rpms() is called before Ecu::new().
    return bike;
}

} // namespace

int main(int argc, char** argv) {
    std::FILE* out = stdout;
    if (argc > 1) {
        out = std::fopen(argv[1], "wb");
        if (out == nullptr) {
            std::fprintf(stderr, "parity: cannot open output file '%s'\n", argv[1]);
            return 2;
        }
    }

    oemcluster::physics::VirtualEcuPhysicsEngine engine;
    engine.setBikeMechanicalConfig(makeBike());

    std::fprintf(
        out,
        "t,speed_ms,accel_ms2,rpm,gear,clutch,shift_state,stage1_rpm,stage2_rpm,"
        "peak_hold,night,wheelie_deg,hp,lambda\n");

    double speed = 0.0;
    for (int step = 0; step < kSteps; ++step) {
        const double t = static_cast<double>(step) * kDt;

        // 0-4 s idle, 4-14 s full-throttle pull, 14-20 s cruise, 20-26 s trail
        // brake, 26-32 s closed throttle, then idle again.
        double targetSpeed = 0.0;
        double accel = 0.0;
        if (t < 4.0) {
            targetSpeed = 0.0;
            accel = 0.0;
        } else if (t < 14.0) {
            targetSpeed = 3.0 + 3.2 * (t - 4.0);
            accel = 3.2;
        } else if (t < 20.0) {
            targetSpeed = 35.0;
            accel = 0.0;
        } else if (t < 26.0) {
            targetSpeed = 35.0 - 2.4 * (t - 20.0);
            accel = -2.4;
        } else if (t < 32.0) {
            targetSpeed = 20.6;
            accel = -0.6;
        } else {
            targetSpeed = 0.0;
            accel = 0.0;
        }
        // First-order speed filter stands in for the GNSS/EKF output.
        speed += (targetSpeed - speed) * kSpeedFilter;

        const auto frame = engine.stepPhysics120Hz(
            static_cast<int64_t>(step) * 2'500'000,
            kDt,
            speed,
            accel,
            0.0,
            0.0,
            0.0,
            0.0);

        if (step % kLogEvery == 0) {
            std::fprintf(
                out,
                "%.3f,%.3f,%.2f,%.1f,%d,%d,%d,%.0f,%.0f,%.1f,%.2f,%.2f,%.2f,%.4f\n",
                t,
                speed,
                accel,
                frame.actualEngineRpm,
                frame.currentGear,
                frame.isClutchPulled ? 1 : 0,
                frame.shiftLightStateCode,
                frame.stage1ShiftRpm,
                frame.stage2ShiftRpm,
                frame.peakHoldRpm,
                static_cast<double>(frame.nightModeFactor),
                frame.wheelieAngleDeg,
                frame.estimatedWheelHp,
                frame.slipRatioLambda);
        }
    }

    if (out != stdout) {
        if (std::fclose(out) != 0) {
            std::fprintf(stderr, "parity: failed to flush '%s'\n", argv[1]);
            return 2;
        }
    }
    return 0;
}
