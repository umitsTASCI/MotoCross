//! MotoCross v7 Android entry point.
//!
//! The application has no Kotlin or Java application class: Android launches
//! `android.app.NativeActivity`, which loads `libmotocross_app.so` and calls
//! the exported `android_main` symbol below. The first frame is a deliberate
//! clear colour; gauge drawing arrives in the renderer tickets.

#![deny(clippy::undocumented_unsafe_blocks)]

#[cfg(target_os = "android")]
mod platform;

#[cfg(target_os = "android")]
pub use platform::android_main;

/// The version shown by packaging and diagnostics. The Android manifest is
/// packaged by `scripts/build-v7-apk.ps1` from the same 7.0.0 value.
pub const APP_VERSION: &str = "7.0.0";
pub const APP_VERSION_CODE: u32 = 70_000;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn package_version_matches_the_v7_release() {
        assert_eq!(APP_VERSION, env!("CARGO_PKG_VERSION"));
        assert_eq!(APP_VERSION_CODE, 70_000);
    }

    #[test]
    fn manifest_starts_native_activity_without_jvm_code() {
        let manifest = include_str!("../AndroidManifest.xml");
        assert!(manifest.contains("android.app.NativeActivity"));
        assert!(manifest.contains("android:hasCode=\"false\""));
        assert!(!manifest.contains("MainActivity"));
        assert!(!manifest.contains("android:name=\"android.app.Application\""));
    }
}
