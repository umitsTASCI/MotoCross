# T02 — 403 katalog export ve Rust katalog modeli · Kanıt

**Durum:** PASS · 2026-12-11
**Kapsam:** `data/catalog/v7-catalog.json` (403 kayıt), `data/catalog/manifest.json`, `rust/motocross-gauges` katalog modeli ve testleri.

Bu klasördeki ham komut çıktıları:

| Dosya | İçerik |
| --- | --- |
| `catalog_counts.txt` | `catalog_counts` testi — `oem=307 custom=96 total=403`, `oem_source_match=true` |
| `catalog_ids_unique.txt` | `catalog_ids_unique` testi — `ids_unique=true total=403` |
| `catalog_contract.txt` | 3 negatif sözleşme testi — duplicate ID, sayım kayması, manifest hash kayması |
| `catalog_check.txt` | `catalog_check` binary — `manifest=ok source=v6.0.1` |
| `source_audit.txt` | Kaynak ref, commit, metinsel `DeclarativeGaugeSpec(` sayımı, dosya hash'leri, varlık politikası |
| `workspace_gates.txt` | `cargo fmt --check`, `cargo test --workspace`, workspace clippy — üçü de `EXIT=0` |

Tüm komutlar `EXIT=0` ile kapanmıştır.

## 1. Kaynak referansları

| Kaynak | Ref | Commit | Neden |
| --- | --- | --- | --- |
| OEM | `v6.0.1` (tag nesnesi `ae7bfb205698220080bb83a2bc09a56d3c90db4e`) | `ed8a3ec444f672ec82eecf68f927da1644927fde` | 307 OEM kümesinin yayınlanmış, temiz tabanı |
| Custom | `umitsTASCI/v6-studio-expand` | `85ebc6f6c504993351c610ae815a724837b60b33` | 96 stüdyo tasarımının bulunduğu dal; `v6.0.1` yalnızca 8 tasarım içeriyor |

İki ref ayrı ayrı `manifest.json` içinde kayıtlıdır. Sessiz ikame yoktur: OEM her zaman `v6.0.1` tag'inden, custom her zaman dal commit'inden gelir.

> Not: dal üzerindeki `OemGaugeCatalog.kt` 210.019 bayt / `d6f61dd3…` iken tag dosyası 206.278 bayt / `f301c1c9…`. Kanonik OEM kaynağı tag'dir; dal OEM dosyası kullanılmaz.

## 2. 307 sayısının kanıtı

`OemGaugeCatalog.kt` içinde `DeclarativeGaugeSpec(` metni **308** kez geçer:

- 1 tanesi `data class DeclarativeGaugeSpec(` deklarasyon satırıdır.
- 307 tanesi gerçek `DeclarativeGaugeSpec(...)` kaydıdır.

Aynı sayım hem `v6.0.1` tag'inde hem dalda 308'dir. Export aracı çalışma zamanında `OemGaugeCatalog.allModels.size == 307` olduğunu assert eder; `catalog_counts` testi JSON sayımını bu değerle karşılaştırır (`oem_source_match=true`).

## 3. Kaynak hash'leri

| Dosya | Bayt | SHA-256 |
| --- | ---: | --- |
| `v6.0.1:…/OemGaugeCatalog.kt` | 206.278 | `f301c1c918853daf253062b13b4e99df5ace5f35d2324d9c46bc004829cead81` |
| `umitsTASCI/v6-studio-expand:…/CustomGaugeCatalog.kt` | 82.854 | `6eb25b3ec9c4c5895fb3eeee9c5a92307bc701b46650ded1a66ef7117a97fff8` |
| `…/CustomGaugeDetail.kt` | 14.693 | `2c318bb519cab4df8f2e22ceeac3a86b2f4fde4b8d3f8f4f4ba21dd3acfdd785` |
| `…/CustomGaugeWidgetOverride.kt` | 16.640 | `8c9a95a49c6b89abee14099fe528685fdad0a3dfc3f9fb9a0c8dbab12a6926c2` |

Manifest bu hash'leri taşır; `catalog_check` ve `manifest_rejects_catalog_hash_drift` testi kaymayı reddeder.

## 4. Çıktılar

| Dosya | Bayt | SHA-256 |
| --- | ---: | --- |
| `data/catalog/v7-catalog.json` | 2.205.459 | `aed5dec62ad1d09c212654a36e16a3abc478b57ba64465bb534e4a15f5ce67e8` |
| `data/catalog/manifest.json` | 1.863 | `f1a15bd588f7588b132f5764923bdca52aeb57bb95153b6e19f5c260f5b9dac9` |

`manifest.generatedAt` her yeniden üretimde değişir; bu yüzden manifest hash'i yeniden export'ta değişebilir. Katalog içeriği değişmediği sürece `v7-catalog.json` hash'i `aed5dec6…` kalır.

Sayımlar: **OEM 307 + custom 96 = 403**, 403 tekil ID.

### Aile dağılımı

| Aile | Adet |
| --- | ---: |
| `tft_bar` | 50 |
| `tft_ring` | 53 |
| `tft_horizontal` | 50 |
| `analog` | 4 |
| `analog_hybrid` | 40 |
| `lcd` | 74 |
| `retro` | 36 |
| `custom` | 96 |
| **Toplam** | **403** |

`lcd_retro` etiketi T09/T10 ile hizalanmak üzere `lcd` ve `retro` olarak ayrıldı; `tft_horizontal` eklendi.

## 5. Kayıt şekli

Her kayıt şu alanları taşır: `id`, `kind`, `brand`, `model`, `year`, `family`, `geometry`, `spec`.

- OEM ID: `oem.<brand>.<model>.<year>.<variant>` — örn. `oem.ktm.390-duke-gen-2.2017-2023.ktm-390-duke-gen2`
- Custom ID: `custom.<slug>` — örn. `custom.builtin-nebula-9000`
- Çakışan ID testte hata verir; otomatik yeniden adlandırma yoktur.
- `geometry` ölçülmemişse `width`/`height`/`aspectRatio` `null`, `source: "unmeasured"` olur. Tahmini değer yazılmaz.
- `spec` ham `serde_json::Value` olarak korunur; v6 yapılandırması kayıpsızdır.

## 6. Komutlar ve beklenen çıktı

`rust/` dizininden:

```powershell
cargo test -p motocross-gauges catalog_counts -- --nocapture
cargo test -p motocross-gauges catalog_ids_unique -- --nocapture
cargo test -p motocross-gauges --test catalog_contract -- --nocapture
cargo run -p motocross-gauges --bin catalog_check -- --manifest data/catalog/manifest.json
```

Beklenen:

```text
oem=307 custom=96 total=403
oem_source_match=true
ids_unique=true total=403
test catalog_rejects_duplicate_id ... ok
test catalog_rejects_count_drift ... ok
test manifest_rejects_catalog_hash_drift ... ok
manifest=ok source=v6.0.1
manifest_custom_source=umitsTASCI/v6-studio-expand
```

`catalog_check` `data/catalog/manifest.json` yolunu `rust/` içinden çalışırken `../data` üzerinden de bulur; depo kökünden yazım da geçerlidir.

## 7. Yeniden üretim

Tam yeniden export (geçici worktree açar, kaldırır, JDK 17 bulur, JSON'u üretir, sayım/hash doğrular ve `catalog_check` çalıştırır):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools/catalog/export_catalog.ps1
```

Ayrıntılar ve manuel yedek yol: `tools/catalog/README.md`.

## 8. Negatif bütünlük kanıtı

`catalog_contract` üç bozulmayı da reddeder:

1. **Duplicate ID** — aynı ID iki kez geçerse `catalog_rejects_duplicate_id` fail eder.
2. **Sayım kayması** — JSON sayımı manifest ile uyuşmazsa `catalog_rejects_count_drift` fail eder.
3. **Manifest hash kayması** — katalog içeriği değişip hash güncellenmezse `manifest_rejects_catalog_hash_drift` fail eder.

Bu testler, sonraki 402 kümenin de aynı sözleşmeyi bozmadan eklenmesini garanti eder.

## 9. Varlık politikası

- Kaynak görsel veya OEM varlığı repoya kopyalanmadı: `data/` altında görsel uzantılı dosya sayısı **0**.
- Katalog yalnızca veri + hash taşır; görsel referanslar T03/T08'in ölçüm hattına aittir.
- Export aracı yalnızca build-time'dır; APK'ya girmez. CI yalnızca katalog testlerini ve `catalog_check`'i çalıştırır.
