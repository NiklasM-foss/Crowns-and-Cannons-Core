/**
 * Crowns Core: Spielzeit live in diese Google-Tabelle.
 *
 * Einrichtung (einmal):
 *  1. Neue Google-Tabelle anlegen, Erweiterungen > Apps Script, diesen Code einfuegen.
 *  2. Unten bei SCHLUESSEL einen langen Zufallswert eintragen und speichern.
 *  3. Bereitstellen > Neue Bereitstellung > Typ "Web-App":
 *       Ausfuehren als: Ich, Zugriff: Jeder. Berechtigungen bestaetigen.
 *  4. Die Web-App-URL (endet auf /exec) und den Schluessel in config/crownscore-geheim.toml
 *     bei tabelleUrl und tabelleSchluessel eintragen, in der Server-Config tabelle.aktiv = true.
 *  5. Im Spiel /cccore tabelle senden.
 *
 * Nach einer Aenderung am Code: Bereitstellen > Bereitstellungen verwalten > Bearbeiten > Version "Neue Version".
 */
const SCHLUESSEL = 'HIER-EINEN-LANGEN-ZUFALLSWERT-EINTRAGEN';

const UEBERSICHT = 'Übersicht';
const RANGLISTEN = 'Ranglisten';
const MAX_SITZUNGEN = 500;
const ZEILE_WOCHEN = 21; // Kopfzeile der Wochentabelle, Sitzungen stehen daneben ab Spalte G

function doGet() {
  return antwort({ ok: true, info: 'Crowns Core Tabelle bereit' });
}

function doPost(e) {
  let d;
  try {
    d = JSON.parse(e.postData.contents);
  } catch (err) {
    return antwort({ ok: false, fehler: 'kein JSON' });
  }
  if (!SCHLUESSEL || SCHLUESSEL.indexOf('HIER-') === 0 || d.schluessel !== SCHLUESSEL) {
    return antwort({ ok: false, fehler: 'Schluessel passt nicht' });
  }
  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    (d.spieler || []).forEach(function (s) { spielerBlatt(ss, s, d); });
    (d.sitzungen || []).forEach(function (z) { sitzung(ss, z); });
    uebersicht(ss, d);
    ranglisten(ss, d);
  } finally {
    lock.releaseLock();
  }
  return antwort({ ok: true });
}

function antwort(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}

/** Blatt eines Spielers ueber seine UUID finden (Name kann sich aendern), sonst anlegen. */
function blatt(ss, uuid, name) {
  const props = PropertiesService.getDocumentProperties();
  const id = props.getProperty('blatt_' + uuid);
  let sh = null;
  if (id) sh = ss.getSheets().filter(function (x) { return String(x.getSheetId()) === id; })[0] || null;
  const titel = blattName(ss, name, sh);
  if (!sh) {
    sh = ss.insertSheet(titel);
    props.setProperty('blatt_' + uuid, String(sh.getSheetId()));
    aufbauen(sh);
  } else if (sh.getName() !== titel) {
    sh.setName(titel);
  }
  return sh;
}

function blattName(ss, name, eigenes) {
  let t = String(name || 'Unbekannt').replace(/[\[\]\*\?\/\\:]/g, '_').substring(0, 90);
  if (t === UEBERSICHT || t === RANGLISTEN) t = t + '_';
  const fremd = ss.getSheetByName(t);
  if (fremd && (!eigenes || fremd.getSheetId() !== eigenes.getSheetId())) t = t + ' (2)';
  return t;
}

function aufbauen(sh) {
  sh.getRange('A:B').setNumberFormat('@');
  sh.setColumnWidth(1, 190);
  sh.setColumnWidth(2, 220);
  const kopf = sh.getRange(ZEILE_WOCHEN, 1, 1, 5);
  kopf.setValues([['Woche', 'Gesamt (h)', 'Werktage (h)', 'Wochenende (h)', 'Ziel']]).setFontWeight('bold').setBackground('#e8e1d0');
  sh.getRange(ZEILE_WOCHEN, 7, 1, 3).setValues([['Sitzung Beginn', 'Ende', 'Minuten']]).setFontWeight('bold').setBackground('#e8e1d0');
  sh.getRange('A:A').setNumberFormat('@');
  sh.getRange('G:H').setNumberFormat('@');
  sh.getRange('K:L').setNumberFormat('@');
  sh.getRange('N:N').setNumberFormat('@');
  sh.setColumnWidth(11, 250);
  sh.setColumnWidth(12, 150);
  sh.setColumnWidth(14, 220);
  sh.setFrozenRows(1);
}

function spielerBlatt(ss, s, d) {
  const sh = blatt(ss, s.uuid, s.name);
  sh.getRange('A1').setValue(s.name).setFontSize(16).setFontWeight('bold');
  const werte = [
    ['Nation', s.nation + (s.kuerzel ? ' [' + s.kuerzel + ']' : '')],
    ['Rolle', s.rolle],
    ['Modus', s.modus],
    ['Online', s.online ? 'ja, seit ' + s.sitzungSeit : 'nein'],
    ['Zuletzt online', s.zuletztOnline],
    ['Pause', s.pause || '-'],
    ['Diese Woche (' + d.woche + ')', hm(Math.round(s.woche * 3600))],
    ['davon Wochenende', hm(Math.round(s.wochenende * 3600))],
    ['Ziel (' + d.zielWoche + ' h / ' + d.zielWochenende + ' h Wochenende)', s.ziel],
    ['Gesamtspielzeit', hm(s.gesamtSek)],
    ['davon Wochenende', hm(s.wochenendeSek)],
    ['Spielzeit laut Minecraft', hm(Math.round(s.spielzeitMinecraft * 3600))],
    ['Tode', String(s.tode)],
    ['Spieler getötet', String(s.spielerKills)],
    ['Mobs getötet', String(s.mobKills)],
    ['UUID', s.uuid],
    ['Aktualisiert', d.zeit],
  ];
  sh.getRange(3, 1, werte.length, 2).setValues(werte);
  sh.getRange(3, 1, werte.length, 1).setFontWeight('bold');
  const zielZelle = sh.getRange(3 + 8, 2); // Zeile "Ziel"
  zielZelle.setBackground(s.ziel === 'erfuellt' ? '#c8e6c9' : s.ziel === 'Pause' ? '#e0e0e0' : '#ffcdd2');

  statistik(sh, s.statistik);

  // Wochen neu schreiben
  const letzte = sh.getLastRow();
  if (letzte > ZEILE_WOCHEN) sh.getRange(ZEILE_WOCHEN + 1, 1, letzte - ZEILE_WOCHEN, 5).clearContent().setBackground(null);
  const wochen = (s.wochen || []).map(function (w) { return [w.woche, w.gesamt, w.werktage, w.wochenende, w.ziel]; });
  if (wochen.length) {
    const r = sh.getRange(ZEILE_WOCHEN + 1, 1, wochen.length, 5);
    r.setValues(wochen);
    r.offset(0, 1, wochen.length, 3).setNumberFormat('0.00');
    r.offset(0, 4, wochen.length, 1).setBackgrounds(wochen.map(function (w) {
      return [w[4] === 'erfuellt' ? '#c8e6c9' : w[4] === 'laeuft' ? '#fff9c4' : '#ffcdd2'];
    }));
  }
}

/** Alle Statistiken: Crowns Core und Minecraft in K:L, Listen (abgebaut, hergestellt, getoetet ...) in N:O. */
function statistik(sh, st) {
  if (!st) return;
  sh.getRange('K:L').setNumberFormat('@');
  sh.getRange('N:N').setNumberFormat('@');
  const alt = Math.max(sh.getLastRow(), 3);
  sh.getRange(3, 11, alt, 5).clearContent().setFontWeight(null).setBackground(null);
  let z = 3;
  function abschnitt(spalte, titel) {
    sh.getRange(z, spalte, 1, 2).setValues([[titel, '']]).setFontWeight('bold').setBackground('#e8e1d0');
    z++;
  }
  abschnitt(11, 'Crowns Core');
  if (st.crowns.length) { sh.getRange(z, 11, st.crowns.length, 2).setValues(st.crowns); z += st.crowns.length; }
  z++;
  abschnitt(11, 'Minecraft');
  if (st.minecraft.length) { sh.getRange(z, 11, st.minecraft.length, 2).setValues(st.minecraft); z += st.minecraft.length; }

  z = 3;
  (st.listen || []).forEach(function (l) {
    sh.getRange(z, 14, 1, 2).setValues([[l.titel, l.summe + ' gesamt, ' + l.arten + ' Arten']]).setFontWeight('bold').setBackground('#e8e1d0');
    z++;
    if (l.top.length) {
      sh.getRange(z, 14, l.top.length, 2).setValues(l.top);
      z += l.top.length;
    } else {
      sh.getRange(z, 14).setValue('-');
      z++;
    }
    z++;
  });
}

/** Abgeschlossene Sitzung oben in die Sitzungsliste des Spielers (doppelte werden uebersprungen). */
function sitzung(ss, z) {
  const sh = blatt(ss, z.uuid, z.name);
  const n = Math.min(MAX_SITZUNGEN, Math.max(0, sh.getLastRow() - ZEILE_WOCHEN));
  if (n > 0) {
    const vorhanden = sh.getRange(ZEILE_WOCHEN + 1, 7, Math.min(n, 50), 1).getValues();
    for (let i = 0; i < vorhanden.length; i++) if (String(vorhanden[i][0]) === z.beginn) return;
  }
  sh.getRange(ZEILE_WOCHEN + 1, 7, 1, 3).insertCells(SpreadsheetApp.Dimension.ROWS);
  sh.getRange(ZEILE_WOCHEN + 1, 7, 1, 3).setNumberFormats([['@', '@', '0']]).setValues([[z.beginn, z.ende, z.minuten]]);
  const zuViel = sh.getLastRow() - ZEILE_WOCHEN - MAX_SITZUNGEN;
  if (zuViel > 0) sh.getRange(ZEILE_WOCHEN + 1 + MAX_SITZUNGEN, 7, zuViel, 3).clearContent();
}

/** Sekunden als "65h 21m". */
function hm(sek) {
  const m = Math.floor((sek || 0) / 60);
  return Math.floor(m / 60) + 'h ' + ('0' + (m % 60)).slice(-2) + 'm';
}

function uebersicht(ss, d) {
  let sh = ss.getSheetByName(UEBERSICHT);
  if (!sh) {
    sh = ss.insertSheet(UEBERSICHT, 0);
    sh.setFrozenRows(2);
  }
  const props = PropertiesService.getDocumentProperties();
  // Rangliste nach Gesamtspielzeit, gleiche Zeit = gleicher Platz
  const liste = (d.uebersicht || []).slice().sort(function (a, b) {
    return (b.gesamtSek - a.gesamtSek) || String(a.name).localeCompare(String(b.name));
  });
  sh.clear();
  sh.getRange('A1').setValue('Spielzeit, Stand ' + d.zeit + ' (Ziel pro Woche ' + d.zielWoche + ' h, davon ' + d.zielWochenende + ' h am Wochenende)')
    .setFontWeight('bold');
  const kopf = [['Platz', 'Spieler', 'Gesamtspielzeit', 'Wochenende', 'Diese Woche (' + d.woche + ')', 'davon Wochenende', 'Ziel', 'Online', 'Zuletzt online',
    'Tode', 'Spieler getötet', 'Mobs getötet', 'Strecke (km)', 'Abgebaut', 'Kontostand']];
  sh.getRange(2, 1, 1, kopf[0].length).setValues(kopf).setFontWeight('bold').setBackground('#e8e1d0');
  if (!liste.length) return;
  let platz = 0, vorher = -1;
  const zeilen = liste.map(function (u, i) {
    if (u.gesamtSek !== vorher) { platz = i + 1; vorher = u.gesamtSek; }
    const id = props.getProperty('blatt_' + u.uuid);
    const anzeige = u.name + (u.kuerzel ? ' (' + u.kuerzel + ')' : '');
    const name = anzeige.replace(/"/g, '""');
    return [platz, id ? '=HYPERLINK("#gid=' + id + '";"' + name + '")' : anzeige, hm(u.gesamtSek), hm(u.wochenendeSek),
      hm(Math.round(u.woche * 3600)), hm(Math.round(u.wochenende * 3600)), u.ziel, u.online ? 'online' : '', u.zuletztOnline,
      u.tode || 0, u.spielerKills || 0, u.mobKills || 0, u.strecke || 0, u.abgebaut || 0, u.konto >= 0 ? u.konto : ''];
  });
  const r = sh.getRange(3, 1, zeilen.length, kopf[0].length);
  sh.getRange(3, 3, zeilen.length, 7).setNumberFormat('@');
  r.setValues(zeilen);
  r.setBackgrounds(liste.map(function (u) {
    const c = u.ziel === 'erfuellt' ? '#e8f5e9' : u.ziel === 'Pause' ? '#f0f0f0' : '#ffebee';
    return kopf[0].map(function () { return c; });
  }));
  sh.getRange(3, 8, zeilen.length, 1).setFontWeight('bold').setFontColor('#2e7d32');
  sh.autoResizeColumns(1, kopf[0].length);
}

/** Ranglisten aller Spieler: je Kategorie die besten zehn. */
function ranglisten(ss, d) {
  let sh = ss.getSheetByName(RANGLISTEN);
  if (!sh) sh = ss.insertSheet(RANGLISTEN, 1);
  sh.clear();
  sh.getRange('A1').setValue('Ranglisten, Stand ' + d.zeit).setFontWeight('bold').setFontSize(14);
  const kategorien = [
    ['Gesamtspielzeit', 'gesamtSek', function (v) { return hm(v); }],
    ['Spielzeit am Wochenende', 'wochenendeSek', function (v) { return hm(v); }],
    ['Strecke (km)', 'strecke', null],
    ['Mit dem Boot (km)', 'boot', null],
    ['Abgebaute Blöcke', 'abgebaut', null],
    ['Benutzt und gesetzt', 'gesetzt', null],
    ['Hergestellt', 'hergestellt', null],
    ['Mobs getötet', 'mobKills', null],
    ['Spieler getötet', 'spielerKills', null],
    ['Tode', 'tode', null],
    ['Schaden ausgeteilt (Herzen)', 'schaden', null],
    ['Fische gefangen', 'fische', null],
    ['Mit Dorfbewohnern gehandelt', 'handel', null],
    ['Tiere gezüchtet', 'gezuechtet', null],
    ['Sprünge', 'spruenge', null],
    ['Kontostand', 'konto', null],
  ];
  const proZeile = 4, hoehe = 13;
  kategorien.forEach(function (k, i) {
    const zeile = 3 + Math.floor(i / proZeile) * hoehe, spalte = 1 + (i % proZeile) * 4;
    const liste = (d.uebersicht || []).filter(function (u) { return (u[k[1]] || 0) > 0; })
      .sort(function (a, b) { return b[k[1]] - a[k[1]]; }).slice(0, 10);
    sh.getRange(zeile, spalte, 1, 3).setValues([[k[0], '', '']]).setFontWeight('bold').setBackground('#e8e1d0');
    if (!liste.length) {
      sh.getRange(zeile + 1, spalte).setValue('-');
      return;
    }
    const werte = liste.map(function (u, j) {
      return [j + 1, u.name + (u.kuerzel ? ' (' + u.kuerzel + ')' : ''), k[2] ? k[2](u[k[1]]) : u[k[1]]];
    });
    sh.getRange(zeile + 1, spalte, werte.length, 3).setValues(werte);
    sh.getRange(zeile + 1, spalte, Math.min(3, werte.length), 3).setFontWeight('bold');
  });
  for (let c = 1; c <= proZeile * 4; c++) sh.setColumnWidth(c, c % 4 === 1 ? 40 : c % 4 === 2 ? 170 : c % 4 === 3 ? 110 : 20);
}
