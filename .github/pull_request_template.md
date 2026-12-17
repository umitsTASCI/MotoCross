## Summary
Describe the scope of this change and which layers (`app/`, `rust/`, `docs/`) it touches.

## Verification Checklist
- [ ] `cargo +msvc test --workspace` passes (`exit 0`)
- [ ] `cargo +msvc clippy --workspace --all-targets -- -D warnings` passes (`exit 0`)
- [ ] `cargo +msvc test -p motocross-core --test golden_replay` passes (`0` diff)
- [ ] `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` passes (`exit 0`)
- [ ] `aapt2 dump permissions` confirms `INTERNET` count is `0`
- [ ] All modified `.kt`, `.rs`, and `.md` files are BOM-free UTF-8
- [ ] Every new `unsafe` block in `motocross-ffi` / `motocross-jni` has a verified `// SAFETY:` comment
