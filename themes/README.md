# Importable colour themes

These files are **not built into the app**. To use one, copy it to the phone and
open **Settings → Appearance → Import theme…**, then pick the file. Imported
themes stay in that install's backups and can be removed from the theme picker.

| File | Theme | Palette |
|------|-------|---------|
| `proof-light.json` | Proof Light | warm off-white with a green accent |
| `proof-dark.json` | Proof Dark | warm near-black with a soft green accent |

Both files are in the app's theme-import format, which needs `name`, four
accent colours and `light`/`dark` surface colours. Each file carries both
surface palettes, so it still derives a readable scheme whichever appearance
mode the phone uses.

## Credit

The palettes are adapted from [Proof Theme](https://github.com/eugenebokhan/proof-theme)
by Eugene Bokhan, licensed under the MIT License. The upstream licence text is
at `../LICENSES/PROOF-MIT.txt`. Only the palette colours were adapted; the app's
own derivation supplies the remaining Material colour roles and checks
contrast at import time.
