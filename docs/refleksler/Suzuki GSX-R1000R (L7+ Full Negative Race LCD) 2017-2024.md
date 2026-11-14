# Suzuki GSX-R1000R (L7+ Full Negative Race LCD) 2017-2024

> MotoCross referans profili · Model #68 · `suzuki_gsxr1000r_l7`
> Referans görsel: `docs/gostergeler/Suzuki GSX-R1000R (L7+ Full Negative Race LCD) 2017-2024.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Suzuki GSX-R1000R (L7+ Full Negative Race LCD) |
| Yıllar | 2017–2024 |
| Ekran teknolojisi | Negatif/pozitif segment LCD (`NEGATIVE_POSITIVE_LCD`) |
| Yerleşim | F1 tarzı dijital ark/segment bar (`F1_DIGITAL_ARC_BAR`) |
| Shift-LED deseni | İki uçtan merkeze birleşen 5 LED |
| Redline | 14.500 rpm |
| Maksimum skala | 16.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `GSX-R // OWN THE RACETRACK` |
| Alt modlar | L7 Negative Race LCD |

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

Fiziksel desen: **İki uçtan merkeze birleşen 5 LED**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 14.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 14.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 14.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #080A10 | #05070B |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #00B0FF | #00B0FF |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #FFFFFF / #05070B | aynı |

## 6. Araştırma notları

Hayabusa'da dört analog kadran (tach, speedo, yakıt, sıcaklık) ve merkez LCD bulunur; tüm ibreler kontakta otomatik süpürme yapar. RPM göstergesi 4.000-11.500 rpm arasında programlanır, sabit yanma veya flaş modu seçilir; S-DMS haritası LCD'de gösterilir.

Bu modelde katalog tarafından tanımlı alt modlar: **L7 Negative Race LCD**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Suzuki Hayabusa 1300 catalogue](https://www.globalsuzuki.com/motorcycle/smgs/digital-archive/images/pdf/78-2.pdf)
- [Suzuki GSX1300R owner's manual](https://www.motopetersburg.ru/docs/150-user-manual-suzuki-hayabusa-k8-l13.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
