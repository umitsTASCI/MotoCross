plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * SÃ¼rÃ¼m imzasÄ±.
 *
 * Android, aynÄ± paket adÄ±nÄ±n Ã¼zerine kurulan APK'nÄ±n **aynÄ± sertifikayla**
 * imzalanmasÄ±nÄ± ÅŸart koÅŸar. Bu yÃ¼zden her sÃ¼rÃ¼m tek bir anahtarla imzalanÄ±r:
 * anahtar CI'da GitHub secret'larÄ±ndan gelir, depoda hiÃ§bir zaman durmaz.
 *
 * Environment deÄŸiÅŸkenleri yoksa (sÄ±radan yerel derleme) release Ã§Ä±ktÄ±sÄ±
 * imzasÄ±z kalÄ±r; debug derlemesi etkilenmez.
 */
/** v6.0 rollback: set `-Pmotocross.rustEngine=false` to force C++ in release. */
val rustEngineEnabled = !project.hasProperty("motocross.rustEngine") ||
    project.property("motocross.rustEngine").toString().toBoolean()

val releaseKeystorePath = System.getenv("MOTOCROSS_KEYSTORE_PATH")
val releaseKeystorePassword = System.getenv("MOTOCROSS_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("MOTOCROSS_KEY_ALIAS")
val releaseKeyPassword = System.getenv("MOTOCROSS_KEY_PASSWORD") ?: releaseKeystorePassword
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    file(releaseKeystorePath).isFile &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank()

android {
    namespace = "com.oemcluster.pro"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.oemcluster.pro"
        minSdk = 26
        targetSdk = 35
        versionCode = 70000
        versionName = "7.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                cppFlags += listOf(
                    "-std=c++20",
                    "-O3",
                    // -ffast-math implies -ffinite-math-only, which lets the
                    // compiler fold std::isfinite() to true. The JNI layer
                    // depends on exactly that call to reject NaN/Inf arriving
                    // from Kotlin, so fast-math is disabled; contract=fast
                    // keeps FMA without giving up the NaN guards.
                    "-fno-fast-math",
                    "-ffp-contract=fast",
                    "-Wall",
                    "-Wextra",
                    "-fexceptions",
                    "-frtti"
                )
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_ARM_NEON=TRUE"
                )
            }
        }
    }

    // v6.0: pass build type to CMake so native code knows if it's release.
    // Release builds use Rust as the primary engine; debug builds keep C++.
    buildTypes {
        release {
            // H-1: R8 kapalÄ±yken APK bÃ¼tÃ¼n teÅŸhis panelini, kullanÄ±lmayan
            // renderer yollarÄ±nÄ± ve sÄ±nÄ±f/method adlarÄ±nÄ± taÅŸÄ±yordu. KÃ¼Ã§Ã¼ltme
            // hem saldÄ±rÄ± yÃ¼zeyini hem indirme boyutunu dÃ¼ÅŸÃ¼rÃ¼r; JNI kÃ¶prÃ¼sÃ¼
            // proguard-rules.pro iÃ§inde adÄ±yla korunur.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            // v6.0: tell native code this is a release build so Rust becomes primary.
            // Rollback with `-Pmotocross.rustEngine=false` forces C++ path.
            externalNativeBuild {
                cmake {
                    arguments += listOf(
                        "-DIS_RELEASE_BUILD=1",
                        "-DMOTOCROSS_RUST_ENGINE=${if (rustEngineEnabled) 1 else 0}"
                    )
                }
            }
        }
        debug {
            isDebuggable = true
            isJniDebuggable = true
            externalNativeBuild {
                cmake {
                    arguments += listOf("-DMOTOCROSS_RUST_ENGINE=0")
                }
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Rust kÃ¶prÃ¼sÃ¼ (v5.11.0): C ABI `.so` dosyalarÄ± CMake import'uyla aynÄ±
    // dizinden paketlenir. Dizin `scripts/build-rust-android.ps1` Ã§Ä±ktÄ±sÄ±dÄ±r ve
    // git'te izlenmez; `verifyRustJniLibs` eksikse APK Ã¼retimini durdurur.
    sourceSets.getByName("main").jniLibs.srcDir(
        rootProject.file("rust/target/android-jniLibs")
    )

    // Debug-only audit asset: v7 catalog JSON for the studio capture mode
    // (ClusterAuditActivity --ei studio 1). Release builds never see it.
    sourceSets.getByName("debug").assets.srcDir(
        rootProject.file("data/catalog")
    )
}

/**
 * Rust JNI kitaplÄ±ÄŸÄ± kapÄ±sÄ±.
 *
 * `gradle assembleDebug` / `assembleRelease` Ã¼Ã§ ABI'nin `.so` dosyasÄ±nÄ±
 * paketlemek zorundadÄ±r: eksik kitaplÄ±kla Ã¼retilen APK sessizce Rust
 * kÃ¶prÃ¼sÃ¼z Ã§Ä±kar ve shadow flag aÃ§Ä±lamaz. `gradle test` bu gÃ¶reve baÄŸlÄ±
 * deÄŸildir (birim testleri native kitaplÄ±k istemez).
 */
val rustJniLibsDir = rootProject.file("rust/target/android-jniLibs")
val rustJniLibsAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")

val verifyRustJniLibs by tasks.registering {
    group = "verification"
    description = "Rust C ABI kitaplÄ±klarÄ±nÄ±n Ã¼Ã§ ABI iÃ§in Ã¼retildiÄŸini doÄŸrular."
    val libraryDir = rustJniLibsDir
    val abis = rustJniLibsAbis
    doLast {
        val missing = abis.filter { abi ->
            !libraryDir.resolve("$abi/libmotocross_ffi.so").isFile
        }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Rust kÃ¶prÃ¼sÃ¼ eksik: " +
                    missing.joinToString(", ") { "$it/libmotocross_ffi.so" } +
                    ". Ã–nce scripts/build-rust-android.ps1 Ã§alÄ±ÅŸtÄ±rÄ±n."
            )
        }
    }
}

tasks.configureEach {
    // KapÄ± **paketleme** zincirine baÄŸlanÄ±r, `preBuild`'e deÄŸil: birim testleri
    // Rust kitaplÄ±ÄŸÄ± istemez (`gradle test`), APK/AAB ise Ã¼Ã§ ABI'yi taÅŸÄ±mak
    // zorundadÄ±r. `merge*JniLibFolders` dÄ±ÅŸ jniLibs dizinini paketleyen adÄ±mdÄ±r.
    if (name.endsWith("JniLibFolders") || name.endsWith("NativeLibs")) {
        dependsOn(verifyRustJniLibs)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation("junit:junit:4.13.2")
}

