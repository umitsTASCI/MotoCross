cmake_minimum_required(VERSION 3.22.1)
project("oemcluster_native" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# v6.0: IS_RELEASE_BUILD is passed from build.gradle.kts for release builds.
# Default to OFF (debug) if not provided.
if(NOT DEFINED IS_RELEASE_BUILD)
    set(IS_RELEASE_BUILD 0)
endif()

# v6.0: MOTOCROSS_RUST_ENGINE=1 enables Rust as primary in release.
# Rollback with `-Pmotocross.rustEngine=false` sets this to 0.
if(NOT DEFINED MOTOCROSS_RUST_ENGINE)
    set(MOTOCROSS_RUST_ENGINE ${IS_RELEASE_BUILD})
endif()

if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64")
    add_compile_options(-march=armv8-a+simd -O3 -fno-fast-math -ffp-contract=fast -funroll-loops)
elseif(CMAKE_SYSTEM_PROCESSOR MATCHES "arm")
    add_compile_options(-mfpu=neon -O3 -fno-fast-math -ffp-contract=fast -funroll-loops)
else()
    add_compile_options(-O3 -fno-fast-math -ffp-contract=fast -funroll-loops)
endif()

add_compile_options(-DIS_RELEASE_BUILD=${IS_RELEASE_BUILD})
add_compile_options(-DMOTOCROSS_RUST_ENGINE=${MOTOCROSS_RUST_ENGINE})

add_library(
    oemcluster_native
    SHARED
    math/Matrix3x3.cpp
    kalman/MountCalibrator.cpp
    kalman/StrapdownINS15StateEKF.cpp
    acoustic/AcousticFftRpmDetector.cpp
    physics/VirtualEcuPhysicsEngine.cpp
    jni/TelemetryJniBridge.cpp
)

# Rust köprüsü (v5.11.0): C ABI kitaplığı `rust/target/android-jniLibs/<abi>`
# altından **adıyla** (`-lmotocross_ffi`) bağlanır. Tam yolla (imported target
# `IMPORTED_LOCATION`) bağlamak, Rust cdylib'inde SONAME yokken linker'ın
# `DT_NEEDED` satırına cihazda bulunmayan mutlak Windows yolunu gömmesine yol
# açıyordu. `-l` ile bağlandığında `DT_NEEDED` dosya adı olur; `.so`'nun kendi
# SONAME'i build script'te ayrıca garanti edilir. Header kopyalanmaz, donmuş
# kaynaktan kullanılır.
set(MOTOCROSS_FFI_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../../rust/motocross-ffi")
set(MOTOCROSS_FFI_ABI_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../rust/target/android-jniLibs/${ANDROID_ABI}")

target_link_directories(oemcluster_native PRIVATE "${MOTOCROSS_FFI_ABI_DIR}")

target_include_directories(
    oemcluster_native
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/math
    ${CMAKE_CURRENT_SOURCE_DIR}/kalman
    ${CMAKE_CURRENT_SOURCE_DIR}/acoustic
    ${CMAKE_CURRENT_SOURCE_DIR}/physics
    ${CMAKE_CURRENT_SOURCE_DIR}/jni
    ${MOTOCROSS_FFI_ROOT}/include
)

find_library(log-lib log)
find_library(android-lib android)
find_library(gles3-lib GLESv3)
find_library(aaudio-lib aaudio)

target_link_libraries(
    oemcluster_native
    -lmotocross_ffi
    ${log-lib}
    ${android-lib}
    ${gles3-lib}
    ${aaudio-lib}
)

