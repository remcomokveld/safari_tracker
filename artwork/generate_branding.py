"""Regenerate the vector launcher/splash resources and SVG review assets."""
from pathlib import Path
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / 'app/src/main/res'
GREEN, IVORY, GOLD = '#285B40', '#F9FAF5', '#E6B665'
EARS = [
    'M47,37 C38,30 27,35 27,46 C27,57 34,64 43,61 L49,52 Z',
    'M61,37 C70,30 81,35 81,46 C81,57 74,64 65,61 L59,52 Z',
]
HEAD = ('M54,31 C45,31 42,39 43,48 C44,55 49,59 50,63 L50,69 '
        'C50,78 55,82 63,82 C71,82 76,77 76,70 L69,70 '
        'C69,73 67,75 64,75 C60,75 58,73 58,69 L58,62 '
        'C60,57 65,52 65,45 C65,37 61,31 54,31 Z '
        'M47.65,44 A1.35,1.35 0,1 0,50.35,44 A1.35,1.35 0,1 0,47.65,44 Z '
        'M57.65,44 A1.35,1.35 0,1 0,60.35,44 A1.35,1.35 0,1 0,57.65,44 Z')
TUSKS = [
    'M47,54 C46,60 44,63 41,65 C46,65 49,62 51,58 Z',
    'M61,54 C63,57 65,58 68,58 C66,62 63,63 60,60 Z',
]

def vector(name, main, accent):
    paths = [(p, main) for p in EARS] + [(HEAD, main)] + [(p, accent) for p in TUSKS]
    body = '\n'.join(f'    <path android:fillColor="{color}" android:fillType="evenOdd" android:pathData="{escape(path)}" />' for path, color in paths)
    (RES / 'drawable' / name).write_text('<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp"\n'
        '    android:viewportWidth="108" android:viewportHeight="108">\n' + body + '\n</vector>\n')

vector('ic_launcher_foreground.xml', IVORY, GOLD)
vector('ic_launcher_monochrome.xml', '#000000', '#000000')
vector('ic_safari_splash.xml', '@color/safari_splash_mark', GOLD)

def svg_mark(main, accent):
    return ''.join(f'<path fill="{color}" fill-rule="evenodd" d="{path}"/>'
        for path, color in [(p, main) for p in EARS] + [(HEAD, main)] + [(p, accent) for p in TUSKS])

(ROOT / 'artwork/safari-icon.svg').write_text(
    '<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">'
    f'<rect x="18" y="18" width="72" height="72" fill="{GREEN}"/>{svg_mark(IVORY, GOLD)}</svg>\n')
(ROOT / 'artwork/safari-splash.svg').write_text(
    '<svg xmlns="http://www.w3.org/2000/svg" width="360" height="800" viewBox="0 0 360 800">'
    f'<rect width="360" height="800" fill="{IVORY}"/>'
    f'<g transform="translate(36 256) scale(2.6666667)">{svg_mark(GREEN, GOLD)}</g></svg>\n')

(ROOT / 'artwork/safari-splash-night.svg').write_text(
    '<svg xmlns="http://www.w3.org/2000/svg" width="360" height="800" viewBox="0 0 360 800">'
    '<rect width="360" height="800" fill="#141218"/>'
    f'<g transform="translate(36 256) scale(2.6666667)">{svg_mark(IVORY, GOLD)}</g></svg>\n')

(ROOT / 'artwork/safari-icon-round-preview.svg').write_text(
    '<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">'
    '<defs><clipPath id="mask"><circle cx="54" cy="54" r="36"/></clipPath></defs>'
    f'<g clip-path="url(#mask)"><rect x="18" y="18" width="72" height="72" fill="{GREEN}"/>{svg_mark(IVORY, GOLD)}</g></svg>\n')
