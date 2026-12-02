"""Modpack-Verwaltung fuer den Modpack-Helfer (mehrere Packs, ein Katalog) (Teil des Antrags-Dienstes, nur Python-Stdlib).

Die Admin-Seite (/pack/admin/) schickt eine Liste der Dateien einer Instanz mit Pruefsummen. Der Dienst sucht zu jeder
Datei eine Quelle: erst Modrinth (exakt dieselbe Datei per SHA-1), dann CurseForge (wenn der Autor Downloads durch
Programme erlaubt), dann eine auf den Pi hochgeladene Kopie. Nur wer die Weitergabe erlauben darf (offene Lizenz oder
Erlaubnis des Autors), laedt eine Datei auf den Pi; die Angabe dazu wird gespeichert. "Veroeffentlichen" schreibt die
Liste, die der Helfer bei den Spielern abholt. Mehrere Packs: Der Katalog (/pack/katalog.json) nennt alle sichtbaren
Packs, jedes hat eine eigene Liste (/pack/liste/<id>.json); die Spieler waehlen im Helfer, welche sie aktuell halten.

Umgebung: PACK_PASSWORT (Admin-Seite), CF_API_KEY (CurseForge-Schnittstelle, optional), PACK_ORDNER (Standard /data/pack).
"""
import hashlib
import hmac
import ipaddress
import json
import os
import re
import threading
import time
import urllib.request

PASSWORT = os.environ.get("PACK_PASSWORT", "")
CF_KEY = os.environ.get("CF_API_KEY", "")
ORDNER = os.environ.get("PACK_ORDNER", "/data/pack")
DATEIEN = os.path.join(ORDNER, "dateien")
LISTE = os.path.join(ORDNER, "crowns.json")  # alte Einzelliste, wird zum Pack "crowns"
KATALOG = os.path.join(ORDNER, "katalog.json")
PACKS = os.path.join(ORDNER, "packs")
ID = re.compile(r"^[a-z0-9][a-z0-9-]{0,39}$")
UPLOADS = os.path.join(ORDNER, "uploads.json")
VERLAUF = os.path.join(ORDNER, "verlauf")
MAX_JSON = 4 * 1024 * 1024
MAX_UPLOAD = 200 * 1024 * 1024
UA = {"User-Agent": "crowns-pack/1.0", "Content-Type": "application/json", "Accept": "application/json"}
KATEGORIEN = {"mod": "mods", "rp": "resourcepacks", "dp": "datapacks", "shader": "shaderpacks", "kubejs": "kubejs"}
HEX = re.compile(r"^[0-9a-f]{40}$|^[0-9a-f]{128}$")
SHA512 = re.compile(r"^[0-9a-f]{128}$")
ERLAUBNIS = {"lizenz", "autor", "eigen"}
lock = threading.Lock()


def _laden(p, leer):
    try:
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    except (FileNotFoundError, ValueError):
        return leer


def _speichern(p, obj):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    tmp = p + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(tmp, p)


def _katalog():
    k = _laden(KATALOG, None)
    if not isinstance(k, dict) or not isinstance(k.get("packs"), dict):
        k = {"packs": {"crowns": {"name": "Crowns & Cannons", "beschreibung": "", "sichtbar": True}}}
    return k


def _listenpfad(pid):
    p = os.path.join(PACKS, pid + ".json")
    if not os.path.exists(p) and pid == "crowns" and os.path.exists(LISTE):
        return LISTE  # vor der Mehrfach-Verwaltung veroeffentlicht
    return p


def _liste(pid):
    return _laden(_listenpfad(pid), {"version": 0, "dateien": [], "jvm": [], "instanzen": []})


def katalog_oeffentlich():
    out = []
    for pid, e in sorted(_katalog()["packs"].items(), key=lambda x: x[1].get("name", "").lower()):
        l = _liste(pid)
        if e.get("sichtbar", True) and int(l.get("version", 0)) > 0:
            out.append({"id": pid, "name": e.get("name", pid), "beschreibung": e.get("beschreibung", ""), "version": l.get("version"),
                        "stand": l.get("stand", ""), "dateien": len(l.get("dateien", [])), "url": "/pack/liste/%s.json" % pid})
    return {"name": "Modpacks", "packs": out}


def katalog_admin():
    out = []
    for pid, e in sorted(_katalog()["packs"].items(), key=lambda x: x[1].get("name", "").lower()):
        l = _liste(pid)
        out.append({"id": pid, "name": e.get("name", pid), "beschreibung": e.get("beschreibung", ""), "sichtbar": e.get("sichtbar", True),
                    "version": l.get("version", 0), "stand": l.get("stand", ""), "dateien": len(l.get("dateien", [])),
                    "instanzen": l.get("instanzen", []), "jvm": l.get("jvm", [])})
    return {"packs": out}


def pack_verwalten(aktion, b):
    pid = str(b.get("id", ""))
    if not ID.match(pid):
        return 400, {"fehler": "Kennung: Kleinbuchstaben, Ziffern und Bindestrich (z.B. mein-pack)"}
    with lock:
        k = _katalog()
        if aktion == "anlegen":
            if pid in k["packs"]:
                return 400, {"fehler": "Die Kennung gibt es schon"}
            k["packs"][pid] = {"name": str(b.get("name") or pid)[:80], "beschreibung": str(b.get("beschreibung", ""))[:300], "sichtbar": True}
        elif pid not in k["packs"]:
            return 404, {"fehler": "Pack nicht gefunden"}
        elif aktion == "aendern":
            e = k["packs"][pid]
            if "name" in b and str(b["name"]).strip():
                e["name"] = str(b["name"])[:80]
            if "beschreibung" in b:
                e["beschreibung"] = str(b["beschreibung"])[:300]
            if "sichtbar" in b:
                e["sichtbar"] = bool(b["sichtbar"])
        elif aktion == "loeschen":
            del k["packs"][pid]  # Dateien und Verlauf bleiben liegen
        _speichern(KATALOG, k)
    return 200, {"ok": True}


def _post(url, daten, headers):
    req = urllib.request.Request(url, data=json.dumps(daten).encode("utf-8"), headers=headers)
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def _pfad_ok(pfad, kategorie):
    """Nur relative Pfade im Ordner der Kategorie, keine Ausbrueche."""
    if kategorie not in KATEGORIEN or not isinstance(pfad, str) or len(pfad) > 300:
        return False
    teile = pfad.replace("\\", "/").split("/")
    if teile[0] != KATEGORIEN[kategorie] or any(t in ("", ".", "..") for t in teile) or ":" in pfad:
        return False
    return len(teile) >= 2


_FEHL = {}  # Schluessel (IPv4, IPv6-/64 oder IPv6-/48) -> [Zeitpunkte der Fehlversuche]
_FEHL_FENSTER = 600
_FEHL_LOCK = threading.Lock()


def _schluessel(handler):
    """Zaehler fuer diesen Besucher mit Grenze: IPv4 5 Versuche; IPv6 5 pro /64 (ein Anschluss) und 20 pro /48,
    damit auch ein ganzer Adressblock nicht beliebig viele Versuche bekommt."""
    roh = (handler.headers.get("X-Real-IP") or handler.client_address[0] or "?").strip()
    try:
        a = ipaddress.ip_address(roh)
        if a.version == 6 and a.ipv4_mapped is None:
            return [(str(ipaddress.ip_network(roh + "/64", strict=False)), 5), (str(ipaddress.ip_network(roh + "/48", strict=False)), 20)]
        return [(str(getattr(a, "ipv4_mapped", None) or a), 5)]
    except ValueError:
        return [(roh, 5)]


def _passwort_ok(handler):
    """Passwort pruefen, nach 5 Fehlversuchen in 10 Minuten ist die IP fuer den Rest des Fensters gesperrt."""
    schluessel = _schluessel(handler)
    jetzt = time.time()
    with _FEHL_LOCK:
        for k in [k for k, v in _FEHL.items() if not v or jetzt - v[-1] >= _FEHL_FENSTER]:
            del _FEHL[k]
        for k, grenze in schluessel:
            liste = [t for t in _FEHL.get(k, []) if jetzt - t < _FEHL_FENSTER]
            _FEHL[k] = liste
            if len(liste) >= grenze:
                return False
        # Versuch vormerken, bevor geprueft wird: parallele Anfragen koennen die Grenze so nicht ueberholen
        for k, _ in schluessel:
            _FEHL[k].append(jetzt)
    k = handler.headers.get("X-Pack-Passwort", "")
    ok = bool(PASSWORT) and hmac.compare_digest(k.encode(), PASSWORT.encode())
    if ok:
        with _FEHL_LOCK:
            for s, _ in schluessel:
                if jetzt in _FEHL.get(s, []):
                    _FEHL[s].remove(jetzt)
    return ok


def _json(handler):
    n = int(handler.headers.get("Content-Length") or 0)
    if n < 0 or n > MAX_JSON:
        raise ValueError("Laenge ungueltig")
    b = json.loads(handler.rfile.read(n).decode("utf-8") or "{}")
    if not isinstance(b, dict):
        raise ValueError("kein Objekt")
    return b


def pruefen(eintraege):
    """Quelle je Datei: modrinth, curseforge, pi oder fehlt."""
    uploads = _laden(UPLOADS, {})
    sha1s = [e["sha1"] for e in eintraege if HEX.match(e.get("sha1", ""))]
    mr = {}
    for i in range(0, len(sha1s), 500):
        try:
            mr.update(_post("https://api.modrinth.com/v2/version_files", {"hashes": sha1s[i:i + 500], "algorithm": "sha1"}, UA))
        except Exception as ex:
            print("Modrinth nicht erreichbar:", ex, flush=True)
    cf = {}
    ids = [int(e["cfDatei"]) for e in eintraege if str(e.get("cfDatei", "")).isdigit()]
    if CF_KEY and ids:
        try:
            for f in _post("https://api.curseforge.com/v1/mods/files", {"fileIds": ids}, dict(UA, **{"x-api-key": CF_KEY})).get("data", []):
                cf[f["id"]] = f
        except Exception as ex:
            print("CurseForge nicht erreichbar:", ex, flush=True)
    out = []
    for e in eintraege:
        r = {k: e.get(k) for k in ("pfad", "kategorie", "sha1", "sha512", "groesse", "cfProjekt", "cfDatei", "name")}
        quellen, seite = [], ""
        v = mr.get(e.get("sha1", ""))
        if v:
            for f in v.get("files", []):
                if f.get("hashes", {}).get("sha1") == e.get("sha1"):
                    quellen.append(f["url"])
            r["modrinth"] = v.get("project_id")
        f = cf.get(int(e["cfDatei"])) if str(e.get("cfDatei", "")).isdigit() else None
        if f:
            seite = "https://www.curseforge.com/projects/%s" % f.get("modId")
            cf_sha1 = next((h["value"] for h in f.get("hashes", []) if h.get("algo") == 1), "")
            if f.get("downloadUrl") and (not cf_sha1 or cf_sha1 == e.get("sha1")):
                quellen.append(f["downloadUrl"])
        if e.get("sha512") in uploads:
            quellen.append("pi:" + e["sha512"])
        r["quellen"] = quellen
        r["seite"] = seite
        r["quelle"] = ("modrinth" if quellen and "modrinth" in quellen[0] else "pi" if quellen and quellen[0].startswith("pi:")
                       else "curseforge" if quellen else "fehlt")
        r["erlaubnis"] = uploads.get(e.get("sha512"), {}).get("notiz", "")
        out.append(r)
    return out


def hochladen(handler, sha512, name, erlaubnis, notiz):
    n = int(handler.headers.get("Content-Length") or 0)
    if not SHA512.match(sha512) or n <= 0 or n > MAX_UPLOAD:
        return 400, {"fehler": "Pruefsumme oder Groesse ungueltig"}
    if erlaubnis not in ERLAUBNIS or (erlaubnis == "autor" and len(notiz.strip()) < 5):
        return 400, {"fehler": "Bitte angeben, warum die Weitergabe erlaubt ist (bei Erlaubnis des Autors mit Notiz)"}
    os.makedirs(DATEIEN, exist_ok=True)
    tmp = os.path.join(DATEIEN, sha512 + ".tmp")
    h = hashlib.sha512()
    rest = n
    with open(tmp, "wb") as f:
        while rest > 0:
            b = handler.rfile.read(min(rest, 1 << 20))
            if not b:
                break
            h.update(b)
            f.write(b)
            rest -= len(b)
    if rest != 0 or h.hexdigest() != sha512:
        os.remove(tmp)
        return 400, {"fehler": "Datei unvollstaendig oder Pruefsumme stimmt nicht"}
    os.replace(tmp, os.path.join(DATEIEN, sha512))
    with lock:
        u = _laden(UPLOADS, {})
        u[sha512] = {"name": name[:200], "erlaubnis": erlaubnis, "notiz": notiz[:500], "zeit": time.time()}
        _speichern(UPLOADS, u)
    return 200, {"ok": True}


def veroeffentlichen(b):
    pid = str(b.get("pack") or "crowns")
    k = _katalog()["packs"]
    if not ID.match(pid) or pid not in k:
        return 400, {"fehler": "Pack unbekannt"}
    eintraege = b.get("eintraege") or []
    if not isinstance(eintraege, list) or len(eintraege) > 5000:
        return 400, {"fehler": "Liste ungueltig"}
    alt = _liste(pid)
    frueher = {}  # Schluessel (Projekt oder Pfad) -> fruehere Pfade, damit der Helfer alte Versionen entfernt
    for d in alt.get("dateien", []):
        frueher.setdefault(d.get("schluessel"), set()).update([d.get("pfad")] + d.get("alt", []))
    dateien, fehler = [], []
    for e in eintraege:
        kat, pfad, sha512 = e.get("kategorie"), str(e.get("pfad", "")).replace("\\", "/"), e.get("sha512", "")
        if not _pfad_ok(pfad, kat) or not SHA512.match(sha512):
            fehler.append(pfad)
            continue
        quellen = [q for q in (e.get("quellen") or []) if isinstance(q, str) and (q.startswith("https://") or re.match(r"^pi:[0-9a-f]{128}$", q))]
        schluessel = ("mr:" + e["modrinth"]) if e.get("modrinth") else ("cf:%s" % e["cfProjekt"]) if e.get("cfProjekt") else ("pfad:" + pfad)
        vorher = sorted(p for p in frueher.get(schluessel, set()) if p and p != pfad and _pfad_ok(p, kat))
        dateien.append({"kategorie": kat, "pfad": pfad, "sha512": sha512, "groesse": e.get("groesse"), "schluessel": schluessel,
                        "quellen": [("/pack/datei/" + q[3:]) if q.startswith("pi:") else q for q in quellen],
                        "seite": e.get("seite", ""), "name": str(e.get("name", ""))[:200], "alt": vorher})
    if fehler:
        return 400, {"fehler": "Ungueltige Pfade: " + ", ".join(fehler[:10])}
    jvm = [a for a in (b.get("jvm") or []) if isinstance(a, str) and re.match(r"^-[A-Za-z0-9_.:=/+\-]+$", a)]
    version = int(alt.get("version", 0)) + 1
    instanzen = [str(x)[:100] for x in (b.get("instanzen") or alt.get("instanzen") or [k[pid].get("name", pid)]) if str(x).strip()]
    liste = {"id": pid, "name": k[pid].get("name", pid), "version": version, "stand": time.strftime("%Y-%m-%d %H:%M"),
             "instanzen": instanzen, "jvm": jvm, "dateien": dateien}
    with lock:
        _speichern(os.path.join(PACKS, pid + ".json"), liste)
        _speichern(os.path.join(VERLAUF, "%s-%d.json" % (pid, version)), liste)
    return 200, {"ok": True, "version": version, "dateien": len(dateien)}


def handle(handler, methode):
    """True, wenn die Anfrage zum Pack gehoerte (dann ist die Antwort schon geschickt)."""
    pfad = handler.path.split("?")[0]
    # Oeffentliche Pfade wie hinter nginx auch direkt beantworten
    if pfad == "/pack/crowns.json":
        pfad = "/api/pack/liste"
    elif pfad == "/pack/katalog.json":
        pfad = "/api/pack/katalog"
    elif pfad.startswith("/pack/liste/"):
        pfad = "/api/pack/liste/" + pfad[len("/pack/liste/"):]
    elif pfad.startswith("/pack/datei/"):
        pfad = "/api/pack/datei/" + pfad[len("/pack/datei/"):]
    if not pfad.startswith("/api/pack/"):
        return False
    query = dict(p.split("=", 1) for p in handler.path.split("?", 1)[1].split("&") if "=" in p) if "?" in handler.path else {}
    from urllib.parse import unquote_plus
    query = {k: unquote_plus(v) for k, v in query.items()}
    try:
        if methode == "GET" and pfad == "/api/pack/liste":
            return handler.antwort(200, _liste("crowns")) or True
        if methode == "GET" and pfad == "/api/pack/katalog":
            return handler.antwort(200, katalog_oeffentlich()) or True
        m = re.match(r"^/api/pack/liste/([a-z0-9-]{1,40})\.json$", pfad)
        if methode == "GET" and m:
            e = _katalog()["packs"].get(m.group(1))
            if not e or not e.get("sichtbar", True):
                return handler.antwort(404, {"fehler": "nicht da"}) or True
            return handler.antwort(200, _liste(m.group(1))) or True
        m = re.match(r"^/api/pack/datei/([0-9a-f]{128})$", pfad)
        if methode == "GET" and m:
            p = os.path.join(DATEIEN, m.group(1))
            if not os.path.exists(p):
                return handler.antwort(404, {"fehler": "nicht da"}) or True
            groesse = os.path.getsize(p)
            handler.send_response(200)
            handler.send_header("Content-Type", "application/octet-stream")
            handler.send_header("Content-Length", str(groesse))
            handler.end_headers()
            with open(p, "rb") as f:
                while True:
                    b = f.read(1 << 20)
                    if not b:
                        break
                    handler.wfile.write(b)
            return True
        if not _passwort_ok(handler):
            return handler.antwort(403, {"fehler": "Passwort falsch"}) or True
        if methode == "POST" and pfad == "/api/pack/anmelden":
            return handler.antwort(200, {"ok": True, "curseforge": bool(CF_KEY)}) or True
        if methode == "POST" and pfad == "/api/pack/pakete":
            return handler.antwort(200, katalog_admin()) or True
        m = re.match(r"^/api/pack/(anlegen|aendern|loeschen)$", pfad)
        if methode == "POST" and m:
            code, obj = pack_verwalten(m.group(1), _json(handler))
            return handler.antwort(code, obj) or True
        if methode == "POST" and pfad == "/api/pack/pruefen":
            b = _json(handler)
            e = b.get("eintraege")
            if not isinstance(e, list) or len(e) > 5000:
                return handler.antwort(400, {"fehler": "Liste ungueltig"}) or True
            return handler.antwort(200, {"eintraege": pruefen([x for x in e if isinstance(x, dict)])}) or True
        if methode == "POST" and pfad == "/api/pack/hochladen":
            code, obj = hochladen(handler, query.get("sha512", ""), query.get("name", ""), query.get("erlaubnis", ""), query.get("notiz", ""))
            return handler.antwort(code, obj) or True
        if methode == "POST" and pfad == "/api/pack/veroeffentlichen":
            code, obj = veroeffentlichen(_json(handler))
            return handler.antwort(code, obj) or True
        return handler.antwort(404, {"fehler": "unbekannt"}) or True
    except Exception as ex:
        print("Pack-Fehler:", repr(ex), flush=True)
        return handler.antwort(400, {"fehler": "Anfrage nicht verarbeitbar"}) or True
