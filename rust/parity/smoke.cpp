#include <cstdio>
#include "kalman/MountCalibrator.hpp"
#include "kalman/StrapdownINS15StateEKF.hpp"
#include "acoustic/AcousticFftRpmDetector.hpp"
#include "physics/VirtualEcuPhysicsEngine.hpp"
int main() {
    oemcluster::kalman::MountCalibrator mount;
    oemcluster::kalman::StrapdownINS15StateEKF ekf;
    oemcluster::acoustic::AcousticFftRpmDetector acoustic;
    oemcluster::physics::VirtualEcuPhysicsEngine ecu;
    oemcluster::physics::NativeBikeMechanicalConfig cfg{};
    ecu.setBikeMechanicalConfig(cfg);
    auto out = ecu.stepPhysics120Hz(0, 1.0/120.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    std::printf("%.6f %.6f %d\n", out.actualEngineRpm, out.effectiveTireRadiusMm, out.currentGear);
    return 0;
}
