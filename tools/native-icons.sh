#!/usr/bin/env sh
# The same Material Symbols subset as the web side, as a TTF for the native popup and notification
# icons (Android can't read WOFF2), and the icon names (the kit's and Beacon's, name -> ligature) as
# res/raw/icon_names.txt, so a step's or chore's icon key draws the same glyph natively.
# Run after `npm run icons` in web/ (needs Python's fonttools).
set -eu
here=$(cd "$(dirname "$0")/.." && pwd)
python3 - "$here" <<'PY'
import re, sys
from fontTools.ttLib import TTFont
here = sys.argv[1]
f = TTFont(f'{here}/web/src/assets/fonts/material-symbols-rounded.woff2')
f.flavor = None
f.save(f'{here}/android/app/src/main/res/font/material_symbols.ttf')
names = {}
for src in (f'{here}/web/node_modules/@beedywool/kit/web/lib/icons.ts', f'{here}/web/src/icons.ts'):
    for k, v in re.findall(r"^\s*'?([A-Za-z0-9_]+)'?:\s*'([a-z0-9_]+)'", open(src).read(), re.M):
        names[k] = v
with open(f'{here}/android/app/src/main/res/raw/icon_names.txt', 'w') as out:
    out.write(''.join(f'{k} {v}\n' for k, v in sorted(names.items())))
print(len(names), 'icon names')
PY
echo "-> android/app/src/main/res/font/material_symbols.ttf, res/raw/icon_names.txt"
