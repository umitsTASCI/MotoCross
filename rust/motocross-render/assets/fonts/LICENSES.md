# Bundled font licences

The renderer ships a small, font-licensed type set. No OEM typeface is
redistributed: the BMW reference uses a proprietary typeface and is therefore
matched with an OFL design that shares its condensed, high-contrast proportions.

| File | Family | Source | Licence | SHA-256 |
| --- | --- | --- | --- | --- |
| `Barlow-Regular.ttf` | Barlow Regular | <https://github.com/google/fonts/tree/main/ofl/barlow> | SIL Open Font License 1.1 (`OFL.txt`) | `95AA02C7C43096E0DD44D787BA6216864A67157E402ADAB59B35572E0C1577EA` |
| `Barlow-Medium.ttf` | Barlow Medium | <https://github.com/google/fonts/tree/main/ofl/barlow> | SIL Open Font License 1.1 (`OFL.txt`) | `F8906F762CB73DCA441DA034BC363B2D8E2E68BC10D5C05E58717646C20CC4B4` |
| `Barlow-SemiBold.ttf` | Barlow SemiBold | <https://github.com/google/fonts/tree/main/ofl/barlow> | SIL Open Font License 1.1 (`OFL.txt`) | `86577CB32F8ABE3673DB53CA0F4221E6856751A4F6730C867E00F720F8BB1FC5` |
| `Barlow-Bold.ttf` | Barlow Bold | <https://github.com/google/fonts/tree/main/ofl/barlow> | SIL Open Font License 1.1 (`OFL.txt`) | `84E6A4D61E7C3E21F3C50EA6A4F7E5303A3467864C038BE6EA3759BAB8D547F9` |
| `Barlow-Italic.ttf` | Barlow Italic | <https://github.com/google/fonts/tree/main/ofl/barlow> | SIL Open Font License 1.1 (`OFL.txt`) | `70CF45C354AF39E55082FD506E748CC6A0A1812949875F99DED3F76BF691E4CA` |
| `Barlow-BoldItalic.ttf` | Barlow Bold Italic | <https://github.com/google/fonts/tree/main/ofl/barlow> | SIL Open Font License 1.1 (`OFL.txt`) | `079DCEE4A53544177F3B16354B27B40B521E22861A40084AB4D052F0289ED9E8` |
| `BarlowCondensed-Regular.ttf` | Barlow Condensed Regular | <https://github.com/google/fonts/tree/main/ofl/barlowcondensed> | SIL Open Font License 1.1 (`OFL.txt`) | `583CEC5DA3B84BC4DC7C9C72E2A565C94D34E431518B19D7E250B7830AD5F996` |
| `BarlowCondensed-SemiBold.ttf` | Barlow Condensed SemiBold | <https://github.com/google/fonts/tree/main/ofl/barlowcondensed> | SIL Open Font License 1.1 (`OFL.txt`) | `7B619D14BC2327509A9EF32B0890F709626F7ECC9FF61191C2A4314C5499D2D9` |
| `BarlowCondensed-Bold.ttf` | Barlow Condensed Bold | <https://github.com/google/fonts/tree/main/ofl/barlowcondensed> | SIL Open Font License 1.1 (`OFL.txt`) | `E476562EC9C1E16CF16475895B511F08C804F438CC9A9F80A44EA50A0EEB5B65` |
| `BarlowCondensed-BoldItalic.ttf` | Barlow Condensed Bold Italic | <https://github.com/google/fonts/tree/main/ofl/barlowcondensed> | SIL Open Font License 1.1 (`OFL.txt`) | `D8694F65CD70C3E5E600EAD37657AAB0ADB5F63B275D0C1F6F4A7046DE222145` |
| `NotoSansArabic-Variable.ttf` | Noto Sans Arabic (variable, `wght` 100–900) | <https://github.com/google/fonts/tree/main/ofl/notosansarabic> | SIL Open Font License 1.1 (`OFL.txt`) | `63111B5B2E074DD48CC67692E0A2726D86EE94C1C37FE8598257B7B4E87E869E` |

`OFL.txt` in this directory is the canonical SIL Open Font License 1.1 text
shipped with the Barlow release and covers every Barlow member of this set.

## Why these fonts

- **Barlow** in five weights plus two italics supplies the Latin glyphs for
  numbers, units, mode names and labels. Its tall x-height and cut terminals are
  the closest OFL match to the OEM cluster's lettering, and the wide weights are
  what the RACE bar's labels are measured against.
- **Barlow Condensed** supplies the narrow numeric columns where the OEM face is
  squeezed; it is also the renderer's default sans family.
- **Noto Sans Arabic** supplies Arabic shaping and the RTL fallback so the text
  pipeline can be tested in both directions without depending on platform
  fonts. It is never used to imitate an OEM Arabic face.

The T05 BMW RACE scene states in its ticket that the OEM font is unavailable;
the metrics measured against the OFL face are recorded in `PARITY.md` and are
not claimed to be the OEM typeface.
