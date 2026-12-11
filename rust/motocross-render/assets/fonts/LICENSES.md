# Bundled font licences

The renderer ships a small, font-licensed type set. No OEM typeface is
redistributed: the BMW reference uses a proprietary typeface and is therefore
matched with an OFL design that shares its condensed, high-contrast proportions.

| File | Family | Source | Licence | SHA-256 |
| --- | --- | --- | --- | --- |
| `BarlowCondensed-Regular.ttf` | Barlow Condensed Regular | <https://github.com/google/fonts/tree/main/ofl/barlowcondensed> | SIL Open Font License 1.1 (`OFL.txt`) | `583CEC5DA3B84BC4DC7C9C72E2A565C94D34E431518B19D7E250B7830AD5F996` |
| `BarlowCondensed-SemiBold.ttf` | Barlow Condensed SemiBold | <https://github.com/google/fonts/tree/main/ofl/barlowcondensed> | SIL Open Font License 1.1 (`OFL.txt`) | `7B619D14BC2327509A9EF32B0890F709626F7ECC9FF61191C2A4314C5499D2D9` |
| `NotoSansArabic-Variable.ttf` | Noto Sans Arabic (variable, `wght` 100–900) | <https://github.com/google/fonts/tree/main/ofl/notosansarabic> | SIL Open Font License 1.1 (`OFL.txt`) | `63111B5B2E074DD48CC67692E0A2726D86EE94C1C37FE8598257B7B4E87E869E` |

`OFL.txt` in this directory is the canonical SIL Open Font License 1.1 text
shipped with the Barlow release and covers all three files.

## Why these fonts

- **Barlow Condensed** supplies the Latin glyphs for numbers, units, mode names
  and labels. Its narrow advance and tall x-height are the closest OFL match to
  the OEM cluster's cut; the renderer selects it by family name.
- **Noto Sans Arabic** supplies Arabic shaping and the RTL fallback so the text
  pipeline can be tested in both directions without depending on platform
  fonts. It is never used to imitate an OEM Arabic face.

The T05 BMW RACE scene states in its ticket that the OEM font is unavailable;
the metrics measured against the OFL face are recorded in `PARITY.md` and are
not claimed to be the OEM typeface.
