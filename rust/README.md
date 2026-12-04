# motocross-core

The deterministic engine of MotoCross, in Rust. First lane of the migration
described in [`../docs/RUST_MIGRATION.md`](../docs/RUST_MIGRATION.md).

```powershell
cargo test --workspace --release
cargo clippy --all-targets -- -D warnings
cargo run --release --example replay
```

- No dependencies, no `unsafe`, no allocation inside `Ecu::step`.
- `golden/ride_400hz.csv` is the reference output of a fixed 400 Hz ride. If a
  change moves it, the change must say why.
- Constants are copied from `app/src/main/cpp/physics/VirtualEcuPhysicsEngine.cpp`
  and cite their source in a comment.
