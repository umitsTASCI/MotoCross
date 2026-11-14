# Suzuki Katana GSX-S1000 2019

> MotoCross referans profili · Model #174 · `suzuki_katana_gsxs1000`
> Referans görsel: `docs/gostergeler/Suzuki Katana GSX-S1000 2019.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Suzuki Katana GSX-S1000 |
| Yıllar | 2019 |
| Ekran teknolojisi | Negatif/pozitif segment LCD (`NEGATIVE_POSITIVE_LCD`) |
| Yerleşim | Kavisli süpürme barı + asimetrik dijital blok (`CURVED_SWEEP_BAR_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 13.000 rpm |
| Maksimum skala | 14.500 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `KATANA // GSX-S1000` |
| Alt modlar | Street, Sport |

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
| NORMAL | 0 - 12.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 12.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 13.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 14.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0B0E16 | #06080D |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #0091EA | #0091EA |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #0091EA / #06080D | aynı |

## 6. Araştırma notları

Hayabusa'da dört analog kadran (tach, speedo, yakıt, sıcaklık) ve merkez LCD bulunur; tüm ibreler kontakta otomatik süpürme yapar. RPM göstergesi 4.000-11.500 rpm arasında programlanır, sabit yanma veya flaş modu seçilir; S-DMS haritası LCD'de gösterilir.

Bu modelde katalog tarafından tanımlı alt modlar: **Street, Sport**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Suzuki Hayabusa 1300 catalogue](https://www.globalsuzuki.com/motorcycle/smgs/digital-archive/images/pdf/78-2.pdf)
- [Suzuki GSX1300R owner's manual](https://www.motopetersburg.ru/docs/150-user-manual-suzuki-hayabusa-k8-l13.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
