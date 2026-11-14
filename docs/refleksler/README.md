# Refleksler

Her motosiklet için bir `.md` dosyası. Dosya adı, `docs/gostergeler/` altındaki referans
görselle birebir aynıdır.

## İçerik

1. **Donanım özeti** — ekran teknolojisi, yerleşim, redline, maksimum skala, shift deseni.
2. **Açılış ve kendini test** — kontak ON davranışı, iğne süpürmesi, ikaz testi.
3. **Refleksler ve tepkiler** — gaz, vites, redline, ABS/TC, yakıt, gece modu vb.
4. **Shift-light evreleri** — NORMAL / STAGE 1 / STAGE 2 / OVER-REV.
5. **Renk paleti** — gündüz/gece, marka vurgusu, stage renkleri.
6. **Araştırma notları** — marka kılavuzlarından çıkarılan davranışlar.
7. **Kaynaklar** — üretici kılavuzu ve referans görselin kaynağı.

## Metod

- Marka davranışları üretici kullanım kılavuzlarından ve basın bültenlerinden alındı.
- Milisaniye değerleri, flaş frekansları ve renk geçişleri MotoCross simülasyon spec'idir;
  OEM kılavuzunda bu süreler yayımlanmadığı için "uygulama davranışı" olarak işaretlendi.
- Referans görseller Yandex Images üzerinden, model adı + "instrument cluster" sorgusuyla
  toplandı. Görsellerin telif hakkı kaynak sayfalarına aittir; `docs/gostergeler/sources.json`
  her görselin kaynak sayfasını listeler.

## Yeniden üretme

```bash
python tools/gen_refleksler.py
node docs/gostergeler/fetch-references.mjs
```
