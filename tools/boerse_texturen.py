"""Zeichnet die Schilder der Boersen-Anschluesse und schreibt die Blockmodelle.

Die Anschluesse nutzen die Texturen der jeweiligen Mod als Grundblock (Fass, AE2-Interface, QIO Drive Array,
Create-Messinggehaeuse). Sie werden zur Laufzeit aus der Mod geladen, hier wird nichts kopiert. Darueber liegt ein
kleines Schild mit Waage und Smaragd (16x16, durchsichtig), in der Farbe der Mod.
Aufruf: python tools/boerse_texturen.py"""
import json
import os
import time
from PIL import Image

R = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'crownscore')
TEX = os.path.join(R, 'textures', 'block')
MOD = os.path.join(R, 'models', 'block')

# Name: (Grund Seite, Grund oben, Grund unten, Schild-Rahmen, Schild-Flaeche, Waage)
VARIANTEN = {
    'boersenanschluss': ('minecraft:block/barrel_side', 'minecraft:block/barrel_top', 'minecraft:block/barrel_bottom',
                         (0x5E, 0x42, 0x22), (0x2A, 0x1E, 0x10), (0xE8, 0xC2, 0x67)),
    'boersenanschluss_me': ('ae2:block/interface', 'ae2:block/interface', 'ae2:block/interface',
                            (0x4A, 0x4A, 0x54), (0x16, 0x14, 0x1E), (0xB0, 0x7C, 0xFF)),
    'boersenanschluss_qio': ('mekanism:block/qio_drive_array/side', 'mekanism:block/qio_drive_array/top', 'mekanism:block/qio_drive_array/bottom',
                             (0x3C, 0x44, 0x48), (0x10, 0x18, 0x1C), (0x4C, 0xE0, 0xD2)),
    'boersenanschluss_create': ('create:block/brass_casing', 'create:block/brass_casing', 'create:block/brass_casing',
                                (0x5A, 0x3E, 0x1C), (0x2C, 0x22, 0x18), (0xF0, 0xC8, 0x6E)),
}
SMARAGD, SMARAGD_HELL = (0x17, 0xB8, 0x5C), (0x7C, 0xF2, 0xA8)


def schild(rahmen, flaeche, waage):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for x in range(3, 13):
        for y in range(3, 13):
            px[x, y] = rahmen + (255,) if x in (3, 12) or y in (3, 12) else flaeche + (255,)
    w = waage + (255,)
    for x in range(5, 11):
        px[x, 6] = w
    for y in range(6, 11):
        px[7, y] = w
        px[8, y] = w
    for x in range(6, 10):
        px[x, 11] = w
    for x in (4, 5, 6):
        px[x, 9] = w
    for x in (9, 10, 11):
        px[x, 9] = w
    px[5, 7] = px[5, 8] = w
    px[10, 7] = px[10, 8] = w
    px[7, 4] = SMARAGD_HELL + (255,)
    px[8, 4] = SMARAGD + (255,)
    px[7, 5] = SMARAGD + (255,)
    px[8, 5] = SMARAGD + (255,)
    return img


def speichern(img, pfad):
    """Unter Windows sperrt der Virenscanner frisch geschriebene Dateien manchmal kurz: ueber eine Zwischendatei, mit Wiederholung."""
    for _ in range(10):
        try:
            tmp = pfad + '.tmp'
            img.save(tmp, format='PNG')
            os.replace(tmp, pfad)
            return
        except OSError:
            time.sleep(0.5)
    raise OSError('nicht gespeichert: ' + pfad)


def modell(name, seite, oben, unten):
    s = 'crownscore:block/' + name + '_schild'
    seiten = {d: {'texture': '#symbol', 'cullface': d} for d in ('north', 'east', 'south', 'west')}
    return {
        'parent': 'minecraft:block/block',
        'render_type': 'minecraft:cutout',
        'textures': {'particle': seite, 'side': seite, 'top': oben, 'bottom': unten, 'symbol': s},
        'elements': [
            {'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': {
                'down': {'texture': '#bottom', 'cullface': 'down'}, 'up': {'texture': '#top', 'cullface': 'up'},
                'north': {'texture': '#side', 'cullface': 'north'}, 'south': {'texture': '#side', 'cullface': 'south'},
                'west': {'texture': '#side', 'cullface': 'west'}, 'east': {'texture': '#side', 'cullface': 'east'}}},
            {'from': [-0.01, -0.01, -0.01], 'to': [16.01, 16.01, 16.01], 'faces': seiten},
        ],
    }


os.makedirs(TEX, exist_ok=True)
os.makedirs(MOD, exist_ok=True)
for alt in os.listdir(TEX):
    if alt.startswith('boersenanschluss') and not alt.endswith('_schild.png'):
        os.remove(os.path.join(TEX, alt))
for name, (seite, oben, unten, rahmen, flaeche, waage) in VARIANTEN.items():
    speichern(schild(rahmen, flaeche, waage), os.path.join(TEX, name + '_schild.png'))
    with open(os.path.join(MOD, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(modell(name, seite, oben, unten), f, indent=2)
    print('geschrieben:', name)
