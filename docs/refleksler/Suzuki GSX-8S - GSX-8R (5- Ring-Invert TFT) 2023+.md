# Suzuki GSX-8S - GSX-8R (5- Ring-Invert TFT) 2023+

> MotoCross referans profili · Model #71 · `suzuki_gsx8s_8r`
> Referans görsel: `docs/gostergeler/Suzuki GSX-8S - GSX-8R (5- Ring-Invert TFT) 2023+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Suzuki GSX-8S / GSX-8R (5" Ring-Invert TFT) |
| Yıllar | 2023+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Dairesel ring devir saati + merkez hız (`CIRCULAR_RING_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 9.500 rpm |
| Maksimum skala | 11.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `SUZUKI // GSX-8` |
| Alt modlar | Day White, Night Black |

## 2. Açılış ve kendini test

Kontak ON: tüm kadran iğneleri 0→maksimum→0 süpürür, LCD'de CHECK/logo görünür, ikaz lambaları kısa test yapar. Motor çalışınca yağ basıncı ve FI ikazları söner.

- Açılış: logo/karşılama animasyonu → tüm ikazların kontrolü → son kullanılan ekran.
- Ekran açılışı yaklaşık 1.2 s; bu sırada hız/devir alanları boş kalır, sonra canlı veriye geçer.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | Logo + ikaz testi + son ekran | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İbre/bar devirle birlikte yükselir; dijital hız 120 ms yumuşatma | anlık |
| Vites büyütme | Son tepe devir 1.8 s boyunca ince iz olarak kalır (peak hold) | 1.8 s |
| Redline'a yaklaşma | Devir bandı uyarı rengine döner | redline - 400 rpm |
| Redline | Devir bandı 8 Hz flaş eder | redline |
| Rev limiter | Devir kesici sınırı gösterilir; aşırı devirde OVER_REV durumu | maks. skala |
| Vites değişimi | Vites rakamı büyüyüp yerine oturur; quickshifter'da 40-80 ms kesinti | 40-80 ms |
| Boş vites | Yeşil `N` ikazı yanar | anlık |
| Yan sehpa açık | Sehpa uyarısı/pop-up | anlık |
| ABS/TC devreye girme | Sarı ikaz flaşı; ABS 5 km/h üzerinde söner | 5 km/h |
| Düşük yakıt | Amber ikaz + kalan menzil | anlık |
| Soğuk motor | Redline/shift eşiği düşer, motor ısındıkça yükselir | sıcaklığa bağlı |
| Gece modu | Arka plan koyulaşır, parlaklık düşer | 80 lux eşiği, 400 ms geçiş |

## 4. Shift-light evreleri

Bu modelde ayrı bir fiziksel shift LED'i yoktur. Uyarı, devir bandının rengi ve ekran içi ikazla verilir:

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 9.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 9.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 9.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 11.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F4F6FA | #07090E |
| Ana renk | #0C1018 | #FFFFFF |
| Marka vurgusu | #0091EA | #0091EA |
| Stage 1 | #FF9100 | #FF9100 |
| Stage 2 ters | #FFAB00 / #07090E | aynı |

## 6. Araştırma notları

Hayabusa'da dört analog kadran (tach, speedo, yakıt, sıcaklık) ve merkez LCD bulunur; tüm ibreler kontakta otomatik süpürme yapar. RPM göstergesi 4.000-11.500 rpm arasında programlanır, sabit yanma veya flaş modu seçilir; S-DMS haritası LCD'de gösterilir.

Bu modelde katalog tarafından tanımlı alt modlar: **Day White, Night Black**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Suzuki Hayabusa 1300 catalogue](https://www.globalsuzuki.com/motorcycle/smgs/digital-archive/images/pdf/78-2.pdf)
- [Suzuki GSX1300R owner's manual](https://www.motopetersburg.ru/docs/150-user-manual-suzuki-hayabusa-k8-l13.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
