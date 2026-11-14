# BMW Motorrad G310R - G310GS (Monochrome Bar LCD) 2017-2024

> MotoCross referans profili · Model #52 · `bmw_g310r_gs`
> Referans görsel: `docs/gostergeler/BMW Motorrad G310R - G310GS (Monochrome Bar LCD) 2017-2024.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | BMW Motorrad G310R / G310GS (Monochrome Bar LCD) |
| Yıllar | 2017–2024 |
| Ekran teknolojisi | Negatif/pozitif segment LCD (`NEGATIVE_POSITIVE_LCD`) |
| Yerleşim | F1 tarzı dijital ark/segment bar (`F1_DIGITAL_ARC_BAR`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 10.500 rpm |
| Maksimum skala | 12.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `BMW // G310` |
| Alt modlar | Monochrome LCD |

## 2. Açılış ve kendini test

Kontak ON: Pre-Ride-Check (3 faz), uzun bekemeden sonra açılış animasyonu; ABS ve DTC kendi kendine test yapar. ABS lambası 5 km/h üzerinde söner.

- Açılış: logo/karşılama animasyonu → tüm ikazların kontrolü → son kullanılan ekran.
- Ekran açılışı yaklaşık 1.2 s; bu sırada hız/devir alanları boş kalır, sonra canlı veriye geçer.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | Logo + ikaz testi + son ekran | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İbre/bar devirle birlikte yükselir; dijital hız 120 ms yumuşatma | anlık |
| Redline'a yaklaşma | Shift LED'leri/RPM1 uyarısı devreye girer | redline - 400 rpm |
| Redline | Tüm ekran 8 Hz ters renk flaşına geçer | redline |
| Rev limiter | Devir kesici sınırı gösterilir; aşırı devirde OVER_REV durumu | maks. skala |
| Vites değişimi | Vites rakamı büyüyüp yerine oturur; quickshifter'da 40-80 ms kesinti | 40-80 ms |
| Boş vites | Yeşil `N` ikazı yanar | anlık |
| Yan sehpa açık | Sehpa uyarısı/pop-up | anlık |
| ABS/TC devreye girme | Sarı ikaz flaşı; ABS 5 km/h üzerinde söner | 5 km/h |
| Düşük yakıt | Amber ikaz + kalan menzil | anlık |
| Soğuk motor | Redline/shift eşiği düşer, motor ısındıkça yükselir | sıcaklığa bağlı |
| Gece modu | Arka plan koyulaşır, parlaklık düşer | 80 lux eşiği, 400 ms geçiş |

## 4. Shift-light evreleri

Fiziksel desen: **Tek üst shift LED'i**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 10.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 10.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 10.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 12.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #D8DEE8 | #0B0E14 |
| Ana renk | #10141C | #E5ECF5 |
| Marka vurgusu | #0066B1 | #0066B1 |
| Stage 1 | #E60012 | #E60012 |
| Stage 2 ters | #10141C / #D8DEE8 | aynı |

## 6. Araştırma notları

BMW TFT'de Pure Ride ve Menu görünümü, M modellerinde M açılış animasyonu vardır. Pre-Ride-Check üç fazlıdır: tüm ikazlar yanar, genel uyarı kırmızıdan sarıya döner, ikazlar ters sırayla söner. Shift light ayarlanan devirde yanar/flaşlar; M modellerinde tüm devir saati flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **Monochrome LCD**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [BMW S1000RR Rider's Manual](https://manuals.bmw-motorrad.com/manuals/BA-Extern/IN/BA-INTERNET-COM/PDF/S_0E21_RM_0520_01.pdf)
- [BMW M 1000 RR TFT / M animation](https://www.bmwmotorcyclesofriverside.com/m1000r-for-sale-in-riverside/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
