"""Zeichnet die 16x16-Texturen der Boersen-Anschluesse (Seite und Oberseite je Variante).
Aufruf: python tools/boerse_texturen.py  ->  src/main/resources/assets/crownscore/textures/block/"""
import os
from PIL import Image

ZIEL = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'crownscore', 'textures', 'block')

# Variante: (Rahmen hell, Rahmen dunkel, Flaeche, Akzent)
VARIANTEN = {
    'boersenanschluss': ((0x9C, 0x74, 0x44), (0x5E, 0x42, 0x22), (0x3A, 0x2A, 0x18), (0xE8, 0xC2, 0x67)),       # Holz, Gold
    'boersenanschluss_me': ((0x8C, 0x8C, 0x96), (0x4A, 0x4A, 0x54), (0x22, 0x20, 0x2C), (0xB0, 0x7C, 0xFF)),    # AE2: Grau, Fluix-Lila
    'boersenanschluss_qio': ((0x7E, 0x88, 0x8C), (0x3C, 0x44, 0x48), (0x1C, 0x24, 0x28), (0x4C, 0xE0, 0xD2)),   # Mekanism: Stahl, Tuerkis
    'boersenanschluss_create': ((0xA8, 0xAA, 0x9E), (0x5C, 0x5E, 0x56), (0x3A, 0x3C, 0x36), (0xE0, 0x9C, 0x3C)), # Create: Andesit, Messing
}
SMARAGD, SMARAGD_HELL = (0x17, 0xB8, 0x5C), (0x7C, 0xF2, 0xA8)


def seite(rh, rd, fl, ak):
    img = Image.new('RGB', (16, 16), fl)
    px = img.load()
    for i in range(16):
        for j in range(16):
            rand = i in (0, 15) or j in (0, 15)
            innen = i in (1, 14) or j in (1, 14)
            if rand:
                px[i, j] = rd
            elif innen:
                px[i, j] = rh if (i + j) % 5 else rd
    # Waage: Balken, Saeule, zwei Schalen
    for x in range(4, 12):
        px[x, 5] = ak
    for y in range(4, 12):
        px[7, y] = ak
        px[8, y] = ak
    for x in range(6, 10):
        px[x, 12] = ak
    for x in (3, 4, 5):
        px[x, 9] = ak
    for x in (10, 11, 12):
        px[x, 9] = ak
    px[4, 6] = px[4, 7] = px[4, 8] = ak
    px[11, 6] = px[11, 7] = px[11, 8] = ak
    # Smaragd oben auf der Saeule
    px[7, 3] = SMARAGD_HELL
    px[8, 3] = SMARAGD
    px[7, 4] = SMARAGD
    px[8, 4] = SMARAGD
    return img


def oben(rh, rd, fl, ak):
    img = Image.new('RGB', (16, 16), fl)
    px = img.load()
    for i in range(16):
        for j in range(16):
            if i in (0, 15) or j in (0, 15):
                px[i, j] = rd
            elif i in (1, 14) or j in (1, 14):
                px[i, j] = rh
    # Raute aus Smaragd in Akzent-Fassung
    for i in range(16):
        for j in range(16):
            d = abs(i - 7.5) + abs(j - 7.5)
            if d <= 2.5:
                px[i, j] = SMARAGD_HELL if d <= 1 else SMARAGD
            elif d <= 3.6:
                px[i, j] = ak
    return img


def zahnrad(img, ak):
    """Create: Zahnrad in den Ecken statt der Holzmaserung, damit es nicht wie der allgemeine Anschluss aussieht."""
    px = img.load()
    for cx, cy in ((3, 3), (12, 3), (3, 12), (12, 12)):
        for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0), (0, 0)):
            px[cx + dx, cy + dy] = ak
    return img


def speichern(img, pfad):
    """Unter Windows sperrt der Virenscanner frisch geschriebene Dateien manchmal kurz: ueber eine Zwischendatei, mit Wiederholung."""
    import time
    for versuch in range(10):
        try:
            tmp = pfad + '.tmp'
            img.save(tmp, format='PNG')
            os.replace(tmp, pfad)
            return
        except OSError:
            time.sleep(0.5)
    raise OSError('nicht gespeichert: ' + pfad)


os.makedirs(ZIEL, exist_ok=True)
for name, farben in VARIANTEN.items():
    s = seite(*farben)
    if name.endswith('create'):
        # Andesit-Gehaeuse: Schrauben in den Ecken des Rahmens
        px = s.load()
        for c in ((1, 1), (14, 1), (1, 14), (14, 14)):
            px[c] = farben[3]
        s = zahnrad(s, (0x8A, 0x60, 0x2A))
    speichern(s, os.path.join(ZIEL, name + '.png'))
    speichern(oben(*farben), os.path.join(ZIEL, name + '_oben.png'))
    print('geschrieben:', name)
