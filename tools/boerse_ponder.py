"""Erzeugt den Bauplan fuer die Ponder-Szene des Create-Boersenanschlusses (Struktur-NBT, gzip).
Aufruf: python tools/boerse_ponder.py  ->  src/main/resources/assets/crownscore/ponder/boersenanschluss.nbt

Aufbau (5 x 3 x 5, Boden auf y=0):
  Truhe (1,1,2) <- Packager (2,1,2, schaut nach Osten) mit Stock Link oben drauf (2,2,2),
  Boersenanschluss (3,2,2) direkt neben dem Stock Link, darunter ein Andesitgehaeuse (3,1,2).
  Zweite Station hinten: Fass (1,1,4) <- Packager (2,1,4) mit Stock Link (2,2,4)."""
import gzip
import os
import struct

ZIEL = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'crownscore', 'ponder', 'boersenanschluss.nbt')


class Liste(list):
    def __init__(self, typ, werte):
        super().__init__(werte)
        self.typ = typ


def s(x):
    b = x.encode('utf-8')
    return struct.pack('>H', len(b)) + b


def nutzlast(typ, v):
    if typ == 3:
        return struct.pack('>i', v)
    if typ == 8:
        return s(v)
    if typ == 10:
        out = b''
        for k, w in v.items():
            t = art(w)
            out += bytes([t]) + s(k) + nutzlast(t, w)
        return out + b'\x00'
    if typ == 9:
        out = bytes([v.typ]) + struct.pack('>i', len(v))
        for w in v:
            out += nutzlast(v.typ, w)
        return out
    raise ValueError(typ)


def art(w):
    if isinstance(w, bool) or isinstance(w, int):
        return 3
    if isinstance(w, str):
        return 8
    if isinstance(w, dict):
        return 10
    if isinstance(w, Liste):
        return 9
    raise ValueError(w)


palette, bloecke = [], []


def setze(x, y, z, name, **props):
    eintrag = {'Name': name}
    if props:
        eintrag['Properties'] = {k: str(v).lower() for k, v in props.items()}
    if eintrag not in palette:
        palette.append(eintrag)
    bloecke.append({'pos': Liste(3, [x, y, z]), 'state': palette.index(eintrag)})


for x in range(5):
    for z in range(5):
        setze(x, 0, z, 'minecraft:snow_block' if (x + z) % 2 == 0 else 'minecraft:white_concrete')
for z in (2, 4):
    if z == 2:
        setze(1, 1, z, 'minecraft:chest', facing='east', type='single', waterlogged=False)
    else:
        setze(1, 1, z, 'minecraft:barrel', facing='up', open=False)
    setze(2, 1, z, 'create:packager', facing='east', linked=True, powered=False)
    setze(2, 2, z, 'create:stock_link', face='floor', facing='east', powered=False, waterlogged=False)
setze(3, 1, 2, 'create:andesite_casing')
setze(3, 2, 2, 'crownscore:boersenanschluss_create')

wurzel = {
    'DataVersion': 3465,
    'size': Liste(3, [5, 3, 5]),
    'palette': Liste(10, palette),
    'blocks': Liste(10, bloecke),
    'entities': Liste(10, []),
}
daten = b'\x0a' + s('') + nutzlast(10, wurzel)
os.makedirs(os.path.dirname(ZIEL), exist_ok=True)
with gzip.open(ZIEL, 'wb') as f:
    f.write(daten)
print('geschrieben:', ZIEL, len(bloecke), 'Bloecke')
