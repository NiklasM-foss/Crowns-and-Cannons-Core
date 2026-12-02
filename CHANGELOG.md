# Changelog

## 1.14.0

- **Rückruf gesperrter Items** (`/rueckruf`): Ist ein Item gesperrt, zum Beispiel die MekaSuit per KubeJS, zieht der Rückruf alle vorhandenen Stücke ein (Inventar, Rüstung, Endertruhe, Rucksäcke, Shulkerkisten, geöffnete Truhen) sofort, sobald es ins Inventar kommt, und erstattet die Zutaten des Rezepts plus eingebaute Mekanism-Module in einem Rucksack. Das Rezept wird auch gefunden, wenn KubeJS es entfernt hat.

## 1.13.0

- **Tageszeitung:** Jeden Morgen eine Ausgabe aus allem, was auf dem Server passiert ist, auch was nirgends gemeldet wurde (Statistiken, Nationen, Staatskassen, Börse, Aufenthaltsorte). Geschrieben von einem Sprachmodell bei NVIDIA NIM, ohne Schlüssel schlicht aus den Fakten. Jeder bekommt sie als Gegenstand ins Postfach, sie erscheint auch im Discord. Fotos kommen automatisch von den Clients (abschaltbar) und von der neuen **Reporter-Kamera**.
- **Postfach:** Nachrichten können einen Gegenstand enthalten, Klick legt ihn ins Inventar.
- **Klagen und Urteile:** `/gericht klage`, Fälle am Richterpult verhandeln oder abweisen, Urteile mit Folgen: Geldstrafe an den Kläger oder den Staat, Haft im Gefängnis, befristeter Bann, Freispruch.
- **Geschworene:** freiwillig melden oder vom Richter ernannt, ausgelost aus der Liste, Abstimmung Schuldig oder Nicht schuldig.
- **Stimmzettel:** alle Wahlen, Parlaments- und Geschworenenabstimmungen in einer Oberfläche (`/stimmzettel`), jede Abstimmung läuft zusätzlich als Discord-Umfrage. Es zählen nur verknüpfte, stimmberechtigte Konten.
- **Discord /karte:** zeigt wie die Karte im Spiel nur die Städte der eigenen Nation und die, die man entdeckt hat (Admins alle). Das Bild sieht nur, wer es aufruft.
- **Startpaket:** Admins legen mit `/startpaket` in einer Truhe wie dem eigenen Inventar fest, was neue Spieler beim allerersten Login bekommen, auch Rüstung, Zweithand und Startgeld.
- **Börse:** Fristen für Aufträge (Gesuch mit Frist = Lieferauftrag), Reiter **Preise** mit Preisverlauf der letzten 30 Tage.
- Neue Config-Abschnitte `[zeitung]` und `[gericht]`, `[discordbot] kanalAbstimmungen` und `umfragen`, Schlüssel `nimSchluessel` in `crownscore-geheim.toml`, Client-Config `crownscore-client.toml`.
- **Wichtig für das Update:** neue Items und ein neues Netzwerkprotokoll, Clients brauchen 1.13.0.

## 1.12.0

- **Gericht:** Verhandlungen im Spiel mit dem Bühnenkanal des Gerichts im Discord. Der Richter bestimmt im Spiel, wer spricht, der Bot holt diese Leute im Discord auf die Bühne und wieder zurück ins Publikum. IGN und Discord-Name kommen aus `/discord verknuepfen`.
  - **Richterpult:** Oberfläche für Richter: Verhandlung eröffnen und schließen, alle auf der Bühne und alle Wortmeldungen mit IGN und Discord-Name, Wort geben und nehmen. Änderungen aus dem Discord erscheinen sofort.
  - **Rednerpult:** Rechtsklick meldet sich zu Wort, Schleichen + Rechtsklick zieht zurück oder gibt das Wort ab. Hand heben im Discord zählt auch.
  - Richter ernennen Admins mit `/gericht richter ernennen`. Alles geht auch per `/gericht` und im Crowns-Menü.
  - Config `[discordbot] kanalGerichtBuehne` (ID des Bühnenkanals). Der Bot braucht dort *Kanäle verwalten*, *Mitglieder stummschalten* und *Mitglieder verschieben*.
- **Google-Tabelle mit allen Statistiken:** Jedes Spielerblatt zeigt jetzt alle Minecraft-Statistiken (Zeiten, Strecken je Fortbewegungsart, Schaden, Aktionen, auch von Mods), Listen der häufigsten abgebauten, gesetzten, hergestellten Blöcke und Items und der getöteten Kreaturen, dazu Werte aus Crowns Core (Kontostand, Staatskasse, Städte, Kriege, Börse, Discord, Richter). Die Übersicht hat mehr Spalten, neu ist das Blatt **Ranglisten** mit den besten zehn in 16 Kategorien. `Code.gs` muss dafür neu bereitgestellt werden.
- **Börse: bestimmte Verzauberungsbücher suchen und anbieten:** Die Auswahl „alle“ enthält jetzt jede Variante wie im Kreativ-Inventar (jedes Verzauberungsbuch je Stufe, Tränke, Pfeile usw.). Namen zeigen die Verzauberung („Verzaubertes Buch (Reparatur)“), die Suche findet deutsche Namen und englische IDs („mending“). Beim Liefern und Bezahlen zählt jedes passende Stück mit gleichen Verzauberungen, auch Bücher aus dem Amboss mit Reparaturkosten.
- Der Kreativ-Reiter heißt jetzt „Crowns Core“.
- **Wichtig für das Update:** neue Blöcke und ein neues Netzwerkprotokoll, Clients brauchen 1.12.0.

## 1.11.0

- **Crowns-Menü:** Alle Befehle gibt es jetzt auch als Oberfläche, Taste **K** oder `/cccore menue`. Module, Suche, Formulare mit Vorschlägen (Spieler, Nationen, Städte usw.) und Auswahlknöpfen, die Antwort des Servers erscheint im Menü. Es zeigt nur die Befehle, die man nutzen darf. Die Befehle bleiben unverändert.
- **Warenbörse:** Spieler und Nationen handeln über eine Oberfläche miteinander. Gehandelt wird über **Börsenanschlüsse**, die man an sein Lager setzt; Rechtsklick öffnet die Börse.
  - **Angebote:** Ware aus dem eigenen Lager wählen (die Oberfläche zeigt, wie viel man hat), Menge und Lose festlegen und bis zu drei Preise zur Wahl, je Geld, ein Gegenstand oder beides, zum Beispiel „64 Holz für 10 Diamanten oder 200 Geld“. Der Käufer sucht sich einen Preis aus.
  - **Gesuche:** angeben, was man sucht und was man dafür gibt.
  - Was man gibt, liegt bis zum Abschluss in Treuhand, damit nichts fehlen kann. Beim Abschluss gehen Ware und Gegenleistung direkt von Lager zu Lager, was nicht passt, landet im Abholfach.
  - Jeder neue Auftrag wird allen im Chat und im Discord gemeldet, der Ersteller bekommt Bescheid, wenn jemand kauft oder liefert (offline im Postfach).
  - Staatschef und Beamte handeln mit einem Nationsanschluss aus der Staatskasse. Ein Teil vom Geld geht als Gebühr an die Staatskasse des Verkäufers. Den Satz legt jede Nation selbst fest (`/nation boersengebuehr <Prozent>`, Staatschef), sonst gilt der Server-Standard von 2 %.
- **Börsenanschlüsse** (Kreativ-Reiter „Warenbörse“):
  - **Börsenanschluss:** Truhen, Fässer, Iron Chests, Storage Drawers, Mekanism-Behälter, aufgestellte Backpacks.
  - **ME-Börsenanschluss:** das ganze AE2-Netz (braucht Strom und einen Kanal), mit Seite im AE2-Handbuch.
  - **QIO-Börsenanschluss:** die ganze QIO-Frequenz von Mekanism (eigene oder öffentliche).
  - **Create-Börsenanschluss:** das Create-Lagernetz über einen eigenen Stock Link, ohne Create Stock Bridge, mit Ponder-Szene.
  - Die Anschlüsse nutzen die Texturen der jeweiligen Mod. Rezepte passend zur Stufe der Mod.
- `/boerse` öffnet die Börse ohne Lager. Config `[boerse]`: `aktiv`, `gebuehrProzent` (Standard für Nationen ohne eigenen Satz), `gebuehrMax` (Obergrenze für Nationen), `maxAuftraege`, `meldungAnAlle`, `discord`.
- **Wichtig für das Update:** Neue Blöcke und ein neues Netzwerkprotokoll, Clients brauchen 1.11.0.

## 1.10.0

- **Navi für Schiffe:** `/navi <Stadt>` oder `/navi <x> <z>` berechnet die Seeroute um Küsten und Inseln herum. Auf der World Map geht das Ziel per Rechtsklick: **Navi hierher**.
  - Die Route liegt als blaue Linie auf Minimap und World Map, das Ziel als weißer Ring und als Wegpunkt.
  - Die Actionbar zeigt, wohin es geht („in 200 Blöcken links halten“) und wie weit es noch ist.
  - Wer vom Kurs abkommt, bekommt automatisch eine neue Route. Am Ziel endet das Navi von selbst, `/navi stopp` beendet es vorher.
  - Gibraltar, Öresund, Großer Belt, Dardanellen, Bosporus und die Straße von Kertsch sind befahrbar, obwohl sie auf der Karte zu schmal sind.
  - Config `[navi]`: `aktiv`, `bloeckeProSekunde` für die geschätzte Fahrzeit.
- **Inventare ansehen** (`/cccore admin ...`, nur Admins): `invsee <Spieler>` zeigt Inventar, Rüstung und Nebenhand, `endersee` die Endertruhe, `curiossee` die Curios-Slots, `backpacksee` die Backpacks (Sophisticated Backpacks) mit ihrem Inhalt. Alles lässt sich bearbeiten, Inventar, Endertruhe und Backpacks auch bei Spielern, die offline sind. Kommt der Spieler währenddessen online, schließt sich die Ansicht ohne zu speichern.
- **Spielzeit live in einer Google-Tabelle:** Der Server schickt den Stand alle 5 Minuten und bei jedem Login und Logout an ein Apps Script (`tools/google-tabelle/Code.gs`). Die Tabelle hat eine Rangliste (Platz, Spieler, Gesamtspielzeit, Wochenende, dazu die laufende Woche) und für jeden Spieler ein eigenes Blatt mit Wochen, Sitzungen, Nation, Modus und Minecraft-Statistik. Config `[tabelle]`, Adresse und Schlüssel in `crownscore-geheim.toml`, `/cccore tabelle` zeigt den Stand.
- **Sicherheit: Zugangsdaten in eigener Datei.** Forge schickt die Server-Config (`serverconfig/crownscore-server.toml`) beim Einloggen an jeden Spieler. Damit gingen der Bot-Token, die Webhook-URLs und der Antragsschlüssel an alle Clients. Diese Werte stehen jetzt in `config/crownscore-geheim.toml`, die nicht verschickt wird. Der Server verschiebt sie beim ersten Start selbst und leert sie in der alten Datei. Wer den Bot oder Webhooks schon mit Spielern online genutzt hat, sollte Token und Webhooks im Discord neu erzeugen.
- **Wichtig für das Update:** Das Kartenprotokoll hat sich wieder geändert. Clients mit Crowns Core 1.9.0 oder älter können sich nicht mit einem 1.10.0-Server verbinden.

## 1.9.0

- **Stadtgröße je Stadt:** `/cccore staedte groesse <Stadt> <Chunks>` setzt das Stadtgebiet einer einzelnen Stadt (0 bis 32 Chunks um die Mitte), `standard` nimmt wieder `stadt.gebietChunks` aus der Config, ohne Zahl zeigt der Befehl die Größe. Überschneidungen mit anderen Städten sind nicht erlaubt. Bei einer eroberten Stadt gehen die neuen Chunks an die Nation, der sie gehört.
- **Wichtig für das Update:** Das Kartenprotokoll hat sich geändert. Clients mit Crowns Core 1.8.0 oder älter können sich nicht mehr mit einem 1.9.0-Server verbinden, das Modpack muss mit aktualisiert werden.

## 1.8.0

- **Discord-Bot** (Wunschliste von Ghast0607, Config `[discordbot]`, standardmäßig aus): ein eigener Bot mit Token statt Webhooks.
  - Für alle: `/verknuepfen`, `/ingamezeit` (Werktage und Wochenende), `/online`, `/pause` mit Grund, `/konto`, `/postfach`, `/nation`, `/kriege`, `/besetzungen`, `/staedte`, `/wahlen` mit Abstimmen per Knopf, `/vertrag`, `/karte` als Bild.
  - Für Admins: `/ingamezeit <spieler>`, `/wochenbericht`, `/antraege` und Stadtanträge mit Knöpfen, `/akte`, `/kick`, `/ban`, `/say`, `/befehl`, `/geld`, `/staatskasse`.
  - Automatisch: Besetzungsalarm per DM, Discord-Rolle je Nation plus Staatschef und Beamte, Name `[Kürzel] Spielername`, Erinnerung freitags, wenn Spielzeit fehlt, Chat-Brücke in beide Richtungen.
  - Meldungen (Kriegsnews, Aktivität, Anträge usw.) gehen über den Bot, sobald ein Kanal gesetzt ist, sonst wie bisher über den Webhook.
  - Im Spiel: `/discord`, `/discord verknuepfen <Code>`, `/discord trennen`, `/discord neustart`, für Admins `/discord zuordnen <Code> <Spieler>`.
- `/aktivitaet` und der Wochenbericht zeigen den Grund einer Pause.

## 1.7.0

- **Kampf am Hauptbanner** (Antworten von JaydenQ08, gilt mit `eroberung.verteidigerrecht`):
  - Es wird kein Besatzungsblock mehr gesetzt. Gekämpft wird am Hauptbanner der Stadt, bei einem Land ohne Städte an der Stelle, an der die Besetzung beginnt.
  - Neuer Befehl `/stadt banner`: Staatschef oder Beamte machen einen Banner im Hauptgebäude zum Hauptbanner. Ohne Hauptbanner gilt die Stadtmitte.
  - Die Angreifer müssen zum Start am Banner stehen und dort bleiben. Ist 5 Sekunden keiner mehr dort, ist die Besetzung gescheitert (`angreiferAmBannerSekunden`).
  - Tötet ein Verteidiger einen Angreifer, ist die Besetzung gescheitert, auch wenn er selbst noch nicht gefallen war (`verteidigerKillBeendet` ersetzt `gefallenerBeendetMitKill`).
  - Anreisezeit: Die Verteidiger haben 1,5 Minuten pro 100 Blöcke Abstand (höchstens 30 Minuten), erst danach läuft die 10-Minuten-Frist, nach der die Stadt ohne Verteidiger fällt. `/nation besetzungen` zeigt die restliche Anreise.
- Mit `verteidigerrecht = false` bleibt alles wie in 1.5 (Besatzungsblock).

## 1.6.0

- **Verteidiger am Banner** (Vorschlag von JaydenQ08, Config `eroberung.verteidigerrecht`, standardmäßig an):
  - Eine Besetzung beginnt nur, wenn jemand aus der angegriffenen Nation im RP online ist. Farm und AFK zählen wie offline.
  - Steht ein Verteidiger im RP in 15 Blöcken um die Stelle (5 Blöcke nach oben und unten), kann sie nicht beginnen.
  - Läuft sie, steht die Uhr, solange ein Verteidiger am Banner ist. Die Angreifer müssen ihn töten oder vertreiben.
  - Ein Verteidiger, der im Kampfgebiet stirbt, blockiert diese Besetzung nicht mehr. Tötet er danach einen Angreifer, ist sie gescheitert.
  - Gehen die Verteidiger nach dem Start offline, läuft die Uhr weiter (`nurWennVerteidigerOnline` gilt mit dem Verteidigerrecht nicht).
  - Wird ein Verteidiger während der Besetzung mit `/kick` oder `/ban` vom Server genommen, steht die Uhr, bis er wieder online ist.
  - `/nation besetzungen` zeigt, ob die Uhr gerade steht. Beide Seiten bekommen eine Meldung, wenn sie anhält oder weiterläuft.
  - Neue Config-Werte: `verteidigerRadius` (15), `verteidigerHoehe` (5), `gefallenerBeendetMitKill` (an).
- Neue Befehlsliste `docs/commandliste.html` mit Suche und Rollenfilter, README aktualisiert.

## 1.5.13

- Inhaltlich gleich wie 1.5.12, neue Nummer für die Veröffentlichung als Release auf CurseForge.

## 1.5.12

- **Eroberung:** Hält der Claim eines Staatskontos eine Besetzung an, nennt die Meldung jetzt die Nation statt einer
  Kennung.
- **Aktivität:** `/pause` und `/aktivitaet` mit einem unbekannten Namen zeigen den Namen so, wie er eingegeben wurde.

## 1.5.11

- **Eroberung:** Während einer angehaltenen Besetzung bleibt auch die Kulanz der Verteidiger stehen. Bisher setzte
  ein kurzer fremder Claim sie zurück.

## 1.5.10

- **Eroberung:** Die Pause durch den Claim eines Dritten gilt auch, wenn der Chunk gerade nicht geladen ist. Während
  der Pause müssen die Angreifer vor Ort bleiben, sonst gilt die Besetzung wie sonst als aufgegeben.
- **Rechte:** Ein Admin kommt trotz `*=false` weiter an `/cccore` und alle Mod-Befehle. Ein genaues Verbot gilt
  für Admins auch dann, wenn darüber ein Platzhalter-Verbot steht.

## 1.5.9

- **Eroberung:** Claimt ein Dritter den Besatzungsblock, hält die Besetzung an, bis der Claim weg ist (keine
  Erstattung mehr, die sich ausnutzen ließ). Claimen die Angreifer selbst, scheitert sie.
- **Rechte:** Ein Platzhalter-Verbot wie `*=false` entscheidet nie, ob jemand Admin ist, und sperrt Admins nicht
  aus Befehlen aus. Für alle anderen sperrt es Vanilla- und Mod-Befehle wie gewohnt.

## 1.5.8

- **Eroberung:** Ein nachträglicher Claim, den die Verteidiger nicht abbauen können, beendet die Besetzung wieder:
  Claimt die Angreiferseite, verfällt die Gebühr. Claimt ein Dritter, wird die Gebühr erstattet.
- **Pack-Verwaltung:** keine Sperre für alle Adressen mehr (sie hätte auch den Admin ausgesperrt), dafür bei IPv6
  höchstens 20 Fehlversuche pro /48. Gleichzeitige Anfragen können die Grenze nicht mehr überholen.

## 1.5.7

- **Eroberung:** Ein nachträglicher Claim bricht eine Besetzung nur noch ab, wenn ihn die Angreifer gesetzt haben.
  Verteidiger können die Besetzung so nicht mehr selbst scheitern lassen.
- **Rechte:** Admin-Befehle beachten die Gruppengewichte, ein höher gewichtetes Platzhalter-Verbot gewinnt. `*=false`
  sperrt wieder auch Vanilla- und Mod-Befehle. Vorschläge mit `*` erscheinen schon beim Tippen ohne Anführungszeichen.
- **Darlehen:** Teilzahlungen im Verzug runden ab, die Kasse wird nie negativ, ein abbezahltes Darlehen verschwindet sofort.
- **Pack-Verwaltung:** Fehlversuche zählen bei IPv6 pro /64-Netz, dazu eine Obergrenze für alle Adressen zusammen.

## 1.5.6

- **Rechte:** `*` gibt keine Vanilla- oder Mod-Befehle mehr frei (`command.<name>` nur ausdrücklich),
  genau gesetzte Admin-Knoten wirken auch, wenn der Spieler zusätzlich einen Platzhalter hat.
- **Nation löschen** funktioniert auch ohne Open Parties and Claims und verträgt einen laufenden Kartenabgleich.
- **Eroberung:** Kommt später ein fremder Claim auf den Besatzungsblock, endet die Besetzung.
- **Darlehen:** Tilgen beendet zuerst jeden Verzug und nennt den Restbetrag; die automatische Rate
  bucht im Verzug ab, was da ist.
- **Kleinere Fehler:** Duelle nur einzeln, Forderungen werden beim Annehmen bereinigt, `/aktivitaet`
  und `/pause` erkennen erfundene Namen, Platzhalter-Vorschläge mit Anführungszeichen, die
  Pack-Verwaltung erkennt die echte Besucher-IP hinter dem Cloudflare-Tunnel.

## 1.5.5

- **Rechte:** Admin-Befehle gibt nur der genaue Rechteknoten frei, nie `crownscore.*` oder `*`.
  Platzhalter lassen sich per Befehl in Anführungszeichen setzen.
- **Nation löschen** gibt jeden Claim des Staatskontos in OPAC sofort frei und löst die Party auf,
  frühere Bürger sind frei für neue Nationen.
- **Eroberung:** Der Besatzungsblock darf nicht in fremden Spieler-Claims stehen.
- **Darlehen:** Tilgen bedient zuerst Darlehen im Verzug, die automatische Rate zieht offene Raten mit ein.
- **Wahlen:** Staatschef und Beamte können Abstimmungen ihrer Nation abbrechen.
- **Kleinere Fehler:** Duell-Forderungen lassen sich zurückziehen, alle Wechselwünsche erscheinen in
  `/krieg liste`, `/akte` meldet unbekannte Typen und zu hohe Seiten, `/aktivitaet` und `/pause`
  nur für bekannte Spieler, klarere Meldung bei zu großen Bildern, der Briefzähler beim Login zählt
  nur für Staatschef und Beamte, die Pack-Verwaltung zählt Fehlversuche je echter IP.

## 1.5.4

- **Absturz beim Ausloggen behoben:** Seit 1.5.0 konnte jeder Logout den Server abstürzen lassen,
  weil zwei interne Ereignisklassen gleich hießen.
- **Geld:** Überweisungen an andere Nationen unterliegen derselben Grenze wie Auszahlungen
  (geliehenes Geld bleibt in der Kasse). Ein Cent Tilgung hebt den Zahlungsverzug nicht mehr auf.
  Gutschriften an tote Spieler gehen nicht mehr verloren.
- **Nationen löschen** gibt Land und Claims in OPAC frei und räumt Kolonien, Visa, Verträge,
  Briefe und Wahlen mit ab. Umbenennen zieht die Akte mit, nur die Schreibweise zu ändern geht.
- **Eroberung:** Der Besatzungsblock muss im Gebiet der Verteidiger stehen.
- **Karte:** Änderungen während eines laufenden Abgleichs werden nachgeholt.
- **Kleinere Fehler:** `/post lesen` nur für Staatschef und Beamte, `/wahl abbrechen [Land]` für
  Admins und Konsole, `/kolonie ablehnen` nur bei offenem Antrag, Abstimmungen von Bürgern
  höchstens einen Tag, keine doppelten Discord-Meldungen bei Zeitüberschreitung, Vorschläge mit
  Anführungszeichen funktionieren überall, Fehlversuche an der Pack-Verwaltung werden begrenzt.

## 1.5.3

- **Lizenz:** Crowns Core steht ab dieser Version unter der LGPL-3.0 (vorher „All Rights Reserved“).
- **Wahlen:** Eine Wahl des Staatschefs setzen nur Staatschef oder Beamte an, sie dauert mindestens
  24 Stunden (Config `wahlen.amtMindestMinuten`). Gezählt werden nur Stimmen aktueller Bürger.
- **Staatskasse:** Geliehenes Geld lässt sich nicht privat auszahlen, im Zahlungsverzug ist die
  Auszahlung gesperrt. `/staatskasse` zeigt Spielern nur noch die eigene Kasse.
- **Eroberung:** Stammland-Schutz und Nachbar-Abstand gelten auch, wenn ein Land über seine Städte
  fällt. Der Besatzungsblock darf nicht im eigenen Gebiet stehen. Sind die Verteidiger offline und
  die Uhr steht, müssen auch die Angreifer nicht vor Ort warten. Die Kulanzzähler überstehen einen
  Neustart. Abstände über die Datumsgrenze (Alaska, Russland, Fidschi) stimmen jetzt.
- **Nationen umbenennen und löschen:** Städte, Besetzungen, Wahlen, Verträge, Akte und
  Villager-Zähler ziehen mit bzw. werden mit aufgeräumt. Neue Namen brauchen 2 bis 40 Zeichen.
- **Sicherheit:** Riesige Bilder werden vor dem Dekodieren abgelehnt. Der Entscheidungslink für
  Stadtanträge geht nur in den Admin-Webhook. `crownscore.admin` wirkt nur ausdrücklich, nicht über
  `crownscore.*`. Stadtanträge über die Karte erzeugen keine neue Welt mehr. Briefe haben eine
  Wartezeit und eine Aufbewahrungsgrenze. Ablehnungsgründe aus dem Browser werden gesäubert.
- **Kleinere Fehler:** Camping zählt nur vor echten Bases statt im ganzen fremden Land, Briefe im
  Postfach nur für Staatschef und Beamte, `/modus afk 20:00` geht, `/stadt liste "Name"` geht,
  Vorschläge für Nationen mit Umlaut, Kriegserklärungen stehen in der Akte, Kolonien prüfen Typ,
  Name und Meer, `/kolonie genehmigen` nur bei offenem Antrag, keine Wegstein-Freigabe an sich
  selbst, zwei schnelle Landwechsel landen beide auf der Karte, Discord-Meldungen werden bei
  Verbindungsabbruch wiederholt, abgebrochene Abbau-Versuche landen nicht im Protokoll, jede
  Minutenaufgabe läuft für sich.

## 1.5.2

- **Transparente Flaggen**: Durchsichtige Stellen kommen jetzt auf weißen Stoff, wie in der
  Vorschau der Upload-Seite. Vorher waren sie auf dem Umhang schwarz und auf der Karte
  schien das Gelände durch. Stadtwappen bleiben auf der Karte freigestellt.
- Fehler behoben, die eine Code-Prüfung gefunden hat:
  - Ein verlorenes Stammland kam nach einem Neustart zurück zur alten Nation.
  - Wer alle Städte eines Landes hielt, bekam das Land auch von einer Nation, mit der er
    nicht im Krieg war.
  - Händler- und Postfach-Menü haben ein Item am Mauszeiger gelöscht; Klicks auf leere
    Händler-Felder konnten unsichtbare Angebote kaufen.
  - Stadtnamen konnten im Discord @everyone auslösen und die Admin-Knöpfe kaputt machen;
    erlaubt sind jetzt nur Buchstaben, Ziffern, Leerzeichen, Bindestrich und Apostroph.
  - Stadtwappen ähnlich geschriebener Städte überschrieben sich; beim Auflösen einer Stadt
    wird ihr Wappen gelöscht.
  - Stadtantrag auf der Karte nur noch innerhalb von Weltgrenze und Karte.
  - `/nation aufgeben` verlangt eine Nummer, wenn die Nation an mehreren Besetzungen
    beteiligt ist.
  - Städte werden auch von Spielern ohne Crowns Core im Client entdeckt.
  - Ein Fehler in einer Sekundenaufgabe legt die anderen nicht mehr still.
  - Besatzungsblock wird auch in entladenen Chunks entfernt.
  - Antrags-Dienst: ungültige Anfragen (negative Länge, keine JSON-Objekte) werden abgewiesen.

## 1.5.1

- **Kartenfarben korrigiert**: Rot und Blau waren auf World Map und Minimap vertauscht
  (Flaggen, Stadtwappen, Stadtrahmen, Angriffslinie). Xaero erwartet die Farbkanäle in
  der Reihenfolge Blau, Grün, Rot, Alpha.
- Nur der Client ist betroffen, Server und Spieler sollten trotzdem dieselbe Version haben.

## 1.5.0

- **Städte**: `/stadt gruenden <Name>` oder Rechtsklick auf der World Map („Stadt hier
  beantragen“). Geprüft werden Betten, Glocke, Abstand zur nächsten Stadt und eigenes
  Gebiet, dann muss ein Admin bestätigen: im Spiel, im Postfach oder im Browser über
  den Link, den der Antrag in den Discord schickt (`editor/antraege/`).
- **Städte auf der Karte**: Stadtgebiete haben auf World Map und Minimap einen goldenen
  Rahmen und einen Punkt in der Mitte, wartende Anträge sind grau gestrichelt. Der
  Tooltip der World Map zeigt Stadt und Nation.
- **Städte erobern**: Länder mit Städten werden Stadt für Stadt besetzt. Wer alle Städte
  eines Landes hält, bekommt das ganze Land. Länder ohne Städte wie bisher als Ganzes.
- **Wappen, Sichtbarkeit, Wegpunkte**: Jede Stadt zeigt auf der Karte ihr Wappen (Upload
  mit `/stadt wappen <Stadt>`, Admin-Freigabe), ohne Wappen die Flagge der Nation. Städte
  sieht nur die eigene Nation und wer schon einmal dort war. In jeder sichtbaren Stadt
  steht ein Xaero-Wegpunkt in der Mitte.
- **Belagerung**: rote Linie vom Gebiet des Angreifers zur belagerten Stadt, roter
  Stadtrahmen. Sind alle Angreifer weiter als 100 Blöcke weg, gilt die Belagerung als
  aufgegeben; bleiben die Verteidiger fern, obwohl sie online sind, fällt die Stadt.
  `/nation aufgeben` für beide Seiten.
- `/cccore staedte uebertragen <Stadt> <Nation>` für Admins.
- **Villager-Händler**: `/cccore haendler setzen` stellt einen Händler auf, der nie
  ausverkauft ist. Villager und Rekruten (Villager Recruits, gehören gleich dem Käufer)
  gegen Geld oder Rohstoffe. Wie viele eine Nation kaufen darf, hängt an ihren Städten,
  ab 8 Städten unbegrenzt. Jeder Kauf macht den nächsten teurer, die Nachfrage sinkt mit
  der Zeit. Gekaufte Villager sind arbeitslos und können direkt bei VillagerShop arbeiten.
- **Postfach** `/postfach` für jeden Spieler als Menü: Entscheidungen, Besatzungs-Alarm,
  Eroberungen, Flaggen-Freigaben, Briefe an die eigene Nation, für Admins die offenen
  Anträge. Hinweis beim Einloggen.
- Neue Config-Abschnitte `[stadt]`, `[villagerkauf]`, `[antraege]`, Webhook
  `discord.antraege`. Netzwerkversion 3, Clients brauchen 1.5.0.

## 1.4.0

- **Flaggen auf der Karte**: Auf Xaero's World Map und Minimap liegt über jedem Land
  die Flagge der Nation, die es hält, statt einer einfarbigen Fläche. Die Flagge wird
  über das Land gespannt, erobert eine Nation ein Land, weht dort ihre Flagge. Eigene
  Flaggen aus dem Browser erscheinen auch auf der Karte. Deckkraft und Bildgröße in
  der Config `[kartenflaggen]`. Xaero wird dafür nicht verändert, Crowns Core hängt
  sich in die Liste der Kartenmarkierungen ein; passt eine Xaero-Version nicht,
  bleibt die normale Claim-Farbe.
- **Länder kaufen**: `/nation land kaufen <Land>` kauft ein freies Land (Nation ohne
  Spieler) aus der Staatskasse. Preis = Grundpreis + Betrag pro Chunk, das Land muss
  nahe am eigenen Gebiet liegen. `/nation land preis <Land>` zeigt Preis und ob es geht.
- **Länder besetzen**: `/nation besetzen` setzt im Krieg einen Besatzungsblock in ein
  Land der gegnerischen Nation. Steht er die Haltezeit lang (Standard 2 Stunden,
  gezählt nur, solange ein Verteidiger online ist), gehört das Land dem Angreifer.
  Wird er abgebaut oder gesprengt, ist die Besetzung gescheitert und die Gebühr weg.
  Meldung im Chat, an die Verteidiger und im Kriegsnews-Kanal.
- Schutzregeln: neue Nationen eine Zeit lang geschützt, Stammland erst als letztes
  Land einnehmbar, Sperre nach einer Einnahme, Anzahl gleichzeitiger Besetzungen.
  Alle Werte stehen in der Config `[eroberung]`.
- Netzwerkversion 2: Clients brauchen Crowns Core 1.4.0, Spieler ganz ohne die Mod
  können sich weiter verbinden.

## 1.3.0

- **Flaggen als Umhang**: Jeder Bürger trägt die Flagge seiner Nation, gedreht wie
  ein Banner am Mast, in achtfacher Auflösung. Ohne eigene Flagge die echte
  Landesflagge (alle 238 Länder der Weltkarte).
- **Eigene Flaggen aus dem Browser**: `/nation flagge` öffnet die Upload-Seite mit
  3D-Vorschau (`editor/flagge/`), `/nation flagge anwenden <Code>` übernimmt das Bild.
  Admins geben neue Flaggen mit `/cccore flaggen` frei, mit Vorschau auf dem eigenen
  Rücken.
- `/umhang an|aus` für jeden Spieler selbst.
- Crowns Core hat jetzt einen Client-Teil (nur für die Umhänge). Spieler ohne die
  Mod können sich weiter verbinden.
- Länderkürzel mit Flaggen als Seite: `docs/laender.html`.

## 1.2.0

- **Spielermodus** `/modus`: RP, Farm und AFK. Im Farm- und AFK-Modus darf nur
  angreifen, wer mit `/modus grund` einen Grund einträgt. AFK mit Endzeit wie eine
  Parkscheibe, Modus in der Tabliste, Kampfsperre gegen Flucht in den Farm-Modus.
- **Blockprotokoll** `/cccore admin` nach dem Vorbild von CoreProtect: Inspektor,
  Abfragen mit Parametern, Rollback und Restore für Blöcke, Kisteninhalte und
  getötete Tiere, Vorschau, Undo, Purge. Eingebettete H2-Datenbank.
- **Rechteverwaltung** `/cccore perms` nach dem Vorbild von LuckPerms: Gruppen mit
  Gewicht und Vererbung, Spielerrechte, Platzhalter, befristete und
  dimensionsgebundene Rechte, Präfix und Suffix, Laufbahnen, Forge-Permission-Handler,
  `command.<name>` für jeden Befehl.
- **Befehle ohne Berechtigung sind unsichtbar**, auch in der Tab-Vervollständigung.
  `/cccore list` zeigt nur noch nutzbare Befehle.
- **Rechte im Browser**: `/cccore perms editor` und `applyedits` mit dem eigenen
  Rechte-Editor (LuckPerms-Web-Editor mit Crowns-Core-Logo, Ordner `editor/`,
  Docker), Demo mit den Befehlen von Crowns Core und dem Modpack.
- **Nation im Chat** vor dem Spielernamen, als Name oder Kürzel, Farbe einstellbar.
- **Weltkarte**: 238 Länder der Erdkarte mit Grenzen aus Natural Earth,
  `/nation weltkarte import` legt sie als Nationen an, Gebiet aus der Karte für
  gespielte Nationen. Auf Xaero's Minimap ist jedes Land eine eigene Fläche mit
  eigener Party in Open Parties and Claims, Besitzer ist der Staatschef.
  `/nation annektieren` und `/gebiet zuweisen` für Eroberungen, die Grenze
  verschwindet dann.
- Selbsttest-Mod für den Testserver (`./gradlew selftestJar`, `/cctest`).

## 1.0.0

- Erste Version: Nationen, Kriege mit Kriegsart und PvP-Sperre, Duelle,
  Beweisakte, Aktivität, Staatskasse, Darlehen, Kolonien, Wegsteine, Wahlen, Visa,
  Post, Verträge, interne Gebiete, `/cccore list`.
