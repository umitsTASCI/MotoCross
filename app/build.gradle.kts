plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * Sürüm imzası.
 *
 * Android, aynı paket adının üzerine kurulan APK'nın **aynı sertifikayla**
 * imzalanmasını şart koşar. Bu yüzden her sürüm tek bir anahtarla imzalanır:
 * anahtar CI'da GitHub secret'larından gelir, depoda hiçbir zaman durmaz.
 *
 * Environment değişkenleri yoksa (sıradan yerel derleme) release çıktısı
 * imzasız kalır; debug derlemesi etkilenmez.
 */
val releaseKeystorePath = System.getenv("MOTOCROSS_KEYSTORE_PATH")
val releaseKeystorePassword = System.getenv("MOTOCROSS_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("MOTOCROSS_KEY_ALIAS")
val releaseKeyPassword = System.getenv("MOTOCROSS_KEY_PASSWORD") ?: releaseKeystorePassword
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    file(releaseKeystorePath).isFile &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank()

/**
 * Rust çekirdeği.
 *
 * Telemetri/ECU motoru C++20 NDK'den Rust'a taşındı. Gradle artık CMake
 * çalıştırmıyor: her ABI için `cargo build --release` koşar ve üretilen
 * `liboemcluster_native.so` dosyasını `build/rustJniLibs/<abi>/` altına
 * kopyalar. `jniLibs` kaynağı orası olduğu için APK'ya giren kütüphane ile
 * test edilen kütüphane aynı dosyadır.
 *
 * Linker, Android NDK'nın clang sarmalayıcısıdır; yolu `ndkVersion` üzerinden
 * bulunur, böylece depoda makineye özel bir yol durmaz.
 */
val rustDir = rootProject.layout.projectDirectory.dir("rust")
val rustJniLibsDir = layout.buildDirectory.dir("rustJniLibs")
val rustTargets = linkedMapOf(
    "arm64-v8a" to "aarch64-linux-android",
    "armeabi-v7a" to "armv7-linux-androideabi",
    "x86_64" to "x86_64-linux-android"
)
val ndkHostTag = when {
    System.getProperty("os.name").startsWith("Windows", ignoreCase = true) -> "windows-x86_64"
    System.getProperty("os.name").startsWith("Mac", ignoreCase = true) -> "darwin-x86_64"
    else -> "linux-x86_64"
}
val ndkBinDir = android.ndkDirectory.resolve("toolchains/llvm/prebuilt/$ndkHostTag/bin")
val linkerSuffix = if (ndkHostTag.startsWith("windows")) ".cmd" else ""
val cargoExecutable = System.getenv("CARGO")?.takeIf { it.isNotBlank() } ?: "cargo"

/** NDK clang sarmalayıcısının API seviyesi; `defaultConfig.minSdk` ile aynı olmalı. */
val androidMinSdk = 26

/** NDK sarmalayıcısının adı: aarch64-linux-android26-clang, armv7a-linux-androideabi26-clang, ... */
fun ndkLinker(triple: String): File {
    val wrapperTriple = if (triple.startsWith("armv7")) "armv7a-linux-androideabi" else triple
    return ndkBinDir.resolve("$wrapperTriple$androidMinSdk-clang$linkerSuffix")
}

val cargoBuildTasks = rustTargets.map { (abi, triple) ->
    val taskName = "cargoBuild" + abi.split('-', '_').joinToString("") { part ->
        part.replaceFirstChar { it.uppercase() }
    }
    tasks.register<Exec>(taskName) {
        group = "rust"
        description = "motocross-jni ($triple) Release derlemesi"
        workingDir = rustDir.asFile
        environment(
            "CARGO_TARGET_${triple.uppercase().replace('-', '_')}_LINKER",
            ndkLinker(triple).absolutePath
        )
        commandLine(cargoExecutable, "build", "-p", "motocross-jni", "--release", "--target", triple)
        // Cargo kendi artımlı derlemesini yönetir; Gradle yalnızca kaynaklar
        // değiştiğinde görevi yeniden çalıştırmalıdır. `inputs` olmadan Gradle
        // eski .so dosyasını görüp görevi UP-TO-DATE sayıyor ve Rust
        // değişikliği APK'ya hiç girmiyordu.
        inputs.dir(rustDir.dir("crates"))
        inputs.file(rustDir.file("Cargo.toml"))
        inputs.file(rustDir.file("Cargo.lock"))
        outputs.file(rustDir.file("target/$triple/release/liboemcluster_native.so"))
    }
}

val syncRustJniLibs = tasks.register<Sync>("syncRustJniLibs") {
    group = "rust"
    description = "Rust .so dosyalarını jniLibs düzenine kopyalar"
    dependsOn(cargoBuildTasks)
    rustTargets.forEach { (abi, triple) ->
        from(rustDir.file("target/$triple/release/liboemcluster_native.so")) {
            into(abi)
        }
    }
    into(rustJniLibsDir)
}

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
        minSdk = androidMinSdk
        targetSdk = 35
        versionCode = 60000
        versionName = "6.0.0-PRO"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isDebuggable = true
            isJniDebuggable = true
        }
    }

    sourceSets.getByName("main").jniLibs.srcDir(rustJniLibsDir)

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

// APK paketlemeden önce Rust kütüphaneleri hazır olmalı.
tasks.named("preBuild").configure {
    dependsOn(syncRustJniLibs)
}

