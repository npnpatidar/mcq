# Importable colour themes

These files are **not built into the app**. To use one, copy it to the phone and
open **Settings → Appearance → Import theme…**, then pick the file. Imported
themes stay in that install's backups and can be removed from the theme picker.

| File | Theme | Palette |
|------|-------|---------|
| `proof.json` | Proof | warm off-white in light mode, warm near-black in dark mode |

Proof is one file with both palettes and a green accent family per mode. Light:
background `#F5F3ED`, surface `#FAF9F5`, panels `#EFEDE6`, text `#2F312D`;
primary `#3D755D`, secondary `#5B65B9`, tertiary `#87691F`, error `#A44B42`.
Dark: background `#1E211E`, surface `#282C27`, panels `#2C302A`, text
`#DEDED5`; primary `#99BC9C`, secondary `#B0AFE0`, tertiary `#D3B45B`, error
`#DC9488`. After import, the light/dark toggle follows the selected appearance
mode and each colour comes from that mode's own palette.

## Credit

The palettes are adapted from [Proof Theme](https://github.com/eugenebokhan/proof-theme)
by Eugene Bokhan, licensed under the MIT License. The upstream licence text is
at `../LICENSES/PROOF-MIT.txt`. Only the palette colours were adapted; the app's
own derivation supplies the remaining Material colour roles and checks
contrast at import time.
