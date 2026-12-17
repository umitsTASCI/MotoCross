# MotoCross v7.0.0 — OEM 1:1 Donanım Kadran Paritesi Matrisi

Her OEM kadran ailesi gerçek motosiklet gösterge panelinin yerleşimine, tipografik hiyerarşisine, alt-ekran/tema geçişlerine ve telemetri uyarı mantığına göre ayrı bir Kotlin `DrawScope` modülüyle birebir modellenmiştir.

## Doğrulanmış OEM 1:1 Kadran Aileleri (Dalga 1 + Dalga 2)

| # | Marka / Model Ailesi | Donanım Paneli & Modlar | Kotlin Renderer | Durum |
|---|----------------------|-------------------------|-----------------|-------|
| 1 | **BMW** S1000RR / M1000RR (K67) | 6.5" TFT — Pure Ride + Sport 1 / 2 / 3 (Yatış/DTC/Fren Barları) | `BmwK67OemRenderer.kt` | Doğrulandı (Dalga 1) |
| 2 | **Ducati** Panigale V4 / Streetfighter V4 | Track Evo (Yatay Eğimli Devir + Sector/Lap) & Road (Halka) | `DucatiOemRenderer.kt` | Doğrulandı (Dalga 1) |
| 3 | **Yamaha** YZF-R1 / R1M | 4.2" YRC TFT — Track (Lap/Sektör) & Street (P/TCS/SCS/LIF) | `YamahaR1OemRenderer.kt` | Doğrulandı (Dalga 1) |
| 4 | **Honda** CBR1000RR-R Fireblade SP | 5" HRC TFT — 5 Shift LED + P/T/W/EB/S/D/ABS Matrisi | `HondaFirebladeOemRenderer.kt` | Doğrulandı (Dalga 1) |
| 5 | **Kawasaki** Ninja ZX-10R & Ninja H2 | Track / Street + H2 Özel `BOOST PRESSURE` Türbin Barometresi | `KawasakiOemRenderers.kt` | Doğrulandı (Dalga 1) |
| 6 | **Suzuki** Hayabusa Gen 3 (GSX1300R) | 4-Kadran Analog + Orta Kare TFT (SDMS-α / Active Data) | `SuzukiOemRenderers.kt` | Doğrulandı (Dalga 2) |
| 7 | **Suzuki** GSX-8S / GSX-S1000GT | 5" TFT — Night (Koyu) & Day (Gündüz Yüksek Kontrast) + S.I.R.S. | `SuzukiOemRenderers.kt` | Doğrulandı (Dalga 2) |
| 8 | **Triumph** Speed Triple 1200 RS / Street Triple 765 RS | 5" MyTriumph — Çift Kanatlı Kıskaç (Cobalt & Furnace) | `TriumphOemRenderer.kt` | Doğrulandı (Dalga 2) |
| 9 | **Aprilia** RSV4 / Tuono V4 / RS 660 | 5" A-PRC TFT — Track (Lap/Kronometre) & Road (Dynamic) | `ApriliaOemRenderer.kt` | Doğrulandı (Dalga 2) |
| 10 | **Honda** Africa Twin CRF1100L | 6.5" Üst TFT (Gold / Silver / Bronze) + Alt Negatif LCD | `HondaAdventureOemRenderer.kt` | Doğrulandı (Dalga 2) |
| 11 | **KTM** 1290 Super Adventure S / R | 7" 3-Bölmeli TFT (TPMS / WP SAT / Ride Mode Listesi) | `KtmHusqvarnaAdventureOemRenderer.kt` | Doğrulandı (Dalga 2) |
| 12 | **Husqvarna** Norden 901 | 5" Nordic Split TFT + 9-Kademeli `MTC SLIP 1–9` Barı | `KtmHusqvarnaAdventureOemRenderer.kt` | Doğrulandı (Dalga 2) |
| 13 | **Ducati** Multistrada V4 / DesertX | 6.5" ACC/BSD Radar + Skyhook DSS +DTC/DWC/ABS/DQS | `ItalianTouringOemRenderers.kt` | Doğrulandı (Dalga 2) |
| 14 | **MV Agusta** Brutale / Superveloce / F3 | 5.5" Crimson & Gold Ring TFT + MVICS 2.1 Sol Kartı | `ItalianTouringOemRenderers.kt` | Doğrulandı (Dalga 2) |

## Sonraki Dalga (Dalga 3 Kuyruğu)

* **BMW** R1300GS / F900GS (`GS Offroad Sport` + Enduro ABS/DTC matrisi)
* **KTM** 390/990/1390 Duke Gen 3 (`Sniper` tam ekran bonded glass detay yükseltmesi)
* **Yamaha** MT-09 / MT-10 SP & Tracer 9 GT+ (`YRC Theme 1–4` + Radar)
* **Kawasaki** Z900 / Ninja 650 & **Honda** CB650R E-Clutch / Gold Wing GL1800
* **Retro & Cruiser**: Triumph Rocket 3, Ducati Scrambler, Royal Enfield Tripper Dash, Moto Guzzi V100 Mandello, Indian Ride Command.
