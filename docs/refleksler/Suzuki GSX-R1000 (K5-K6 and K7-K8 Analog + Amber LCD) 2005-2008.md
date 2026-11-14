# Suzuki GSX-R1000 (K5-K6 and K7-K8 Analog + Amber LCD) 2005-2008

> MotoCross referans profili · Model #69 · `suzuki_gsxr1000_k5`
> Referans görsel: `docs/gostergeler/Suzuki GSX-R1000 (K5-K6 and K7-K8 Analog + Amber LCD) 2005-2008.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Suzuki GSX-R1000 (K5/K6 & K7/K8 Analog + Amber LCD) |
| Yıllar | 2005–2008 |
| Ekran teknolojisi | Analog + dijital hibrit (`ANALOG_HYBRID`) |
| Yerleşim | Merkez analog devir saati + LCD hız/veri (`CENTRAL_ANALOG_HYBRID_LCD`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 13.800 rpm |
| Maksimum skala | 16.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `GSX-R1000 // K5` |
| Alt modlar | K5 Amber, K7 White |

## 2. Açılış ve kendini test

Kontak ON: tüm kadran iğneleri 0→maksimum→0 süpürür, LCD'de CHECK/logo görünür, ikaz lambaları kısa test yapar. Motor çalışınca yağ basıncı ve FI ikazları söner.

- İğne/süpürme: kontak ON ile 0 → maksimum → 0, yaklaşık 900 ms, yumuşak yavaşlama.
- Tüm ikaz lambaları aynı anda yanar; motor çalışınca yağ basıncı ve jeneratör ikazları söner.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | İbre süpürmesi + ikaz testi | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İğne doğrusal yükselir; dijital hız 120 ms yumuşatma | anlık |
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
| NORMAL | 0 - 13.400 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 13.400 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 13.800 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0E1016 | #090A0E |
| Ana renk | #FFFFFF | #FFAB00 |
| Marka vurgusu | #FF6D00 | #FF6D00 |
| Stage 1 | #FFFFFF | #FFFFFF |
| Stage 2 ters | #FF3D00 / #FFFFFF | aynı |

## 6. Araştırma notları

Hayabusa'da dört analog kadran (tach, speedo, yakıt, sıcaklık) ve merkez LCD bulunur; tüm ibreler kontakta otomatik süpürme yapar. RPM göstergesi 4.000-11.500 rpm arasında programlanır, sabit yanma veya flaş modu seçilir; S-DMS haritası LCD'de gösterilir.

Bu modelde katalog tarafından tanımlı alt modlar: **K5 Amber, K7 White**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Suzuki Hayabusa 1300 catalogue](https://www.globalsuzuki.com/motorcycle/smgs/digital-archive/images/pdf/78-2.pdf)
- [Suzuki GSX1300R owner's manual](https://www.motopetersburg.ru/docs/150-user-manual-suzuki-hayabusa-k8-l13.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
