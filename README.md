<img src="docs/logo.png" width="128" align="right" alt="Logo">

# Crowns Core

Server-Mod für das Minecraft-Nationen-Rollenspiel **Crowns and Cannons**
(Forge 47.4.28, Minecraft 1.20.1). Sie bildet die Regeln des Projekts direkt im
Spiel ab: Nationen, Kriegserklärungen, Staatskasse, Beweisakte, Kolonialbehörde,
Wahlen, Visa, Post und den Aktivitätszähler. Seit 1.2.0 kommen Spielermodi (RP,
Farm, AFK), ein Blockprotokoll mit Rollback nach dem Vorbild von CoreProtect,
eine Rechteverwaltung nach dem Vorbild von LuckPerms und die Erdkarte mit allen
Ländern auf Xaero's Minimap dazu. Seit 1.3.0 trägt jeder Bürger die Flagge seiner
Nation als Umhang. 1.4.0 bringt die Flaggen auf Xaero's Karten und das Kaufen und
Besetzen von Ländern, 1.5.0 Städte mit Villager-Händlern, Eroberung Stadt für Stadt
und ein Postfach für jeden Spieler.

Die Regeln laufen auf dem Server. Im Client ist die Mod nur für die Flaggen-Umhänge
nötig; Spieler ohne sie können trotzdem mitspielen. Alle Anbindungen an andere Mods
sind optional.

- **Alle Befehle:** [docs/commandliste.html](docs/commandliste.html), mit Suche und Filter nach Rolle
  ([im Browser öffnen](https://htmlpreview.github.io/?https://github.com/NiklasM-foss/Crowns-and-Cannons-Core/blob/main/docs/commandliste.html)),
  zum Drucken als [docs/Befehle.pdf](docs/Befehle.pdf)
- **Alle Länderkürzel mit Flagge:** [docs/laender.html](docs/laender.html)
- **Änderungen pro Version:** [CHANGELOG.md](CHANGELOG.md)

**Download:** [CurseForge](https://www.curseforge.com/projects/1802743) ·
Quellcode auf [GitHub](https://github.com/NiklasM-foss/Crowns-and-Cannons-Core)

## Module und Commands

Die vollständige Liste mit Rollen und Beschreibung steht in
[docs/commandliste.html](docs/commandliste.html) (durchsuchbar) und
[docs/Befehle.pdf](docs/Befehle.pdf). Im
Spiel zeigt `/cccore list` die Befehle, die man selbst nutzen darf, und
`/cccore list <Modul>` ein einzelnes Modul. Befehle ohne Berechtigung tauchen weder
in der Liste noch in der Tab-Vervollständigung auf (siehe Rechte).

| Modul | Commands | Regelwerk |
|---|---|---|
| Hilfe | `/cccore`, `/cccore list [Seite,Modul]` | |
| Spielermodus | `/modus`, `rp`, `farm`, `afk <20:00 oder 90m>`, `liste`, `grund <Spieler> <Grund>` | Modusregel |
| Protokoll | `/cccore admin inspect`, `lookup <Parameter>`, `near [Radius]`, `seite <Nr>`, `rollback <Parameter>`, `restore <Parameter>`, `anwenden`, `abbrechen`, `undo`, `purge t:<Zeit>`, `status` | Griefing, Gericht |
| Rechte | `/cccore perms info`, `listgroups`, `creategroup`, `deletegroup`, `user <Spieler> ...`, `group <Gruppe> ...`, `track <Laufbahn> ...`, `search <Knoten>`, `reload` | Ränge |
| Nationen | `/nation liste`, `info`, `beitreten <Land>`, `bestaetigen <Spieler>`, `ablehnen`, `verlassen`, `rauswerfen`, `beamter <Spieler>`, `wahlmodus <KEINE,DIREKT,PARLAMENT> [Amtszeit]`; Admin: `anlegen <Name> <Kürzel>`, `loeschen`, `staatschef <Land> <Spieler>`, `setzen <Spieler> <Land>`, `umbenennen`, `annektieren <Land> <Nation>`, `weltkarte import,info,minimap` | Grundlage |
| Länder einnehmen | `/nation land preis <Land>`, `land kaufen <Land>` (Staatschef), `besetzen`, `besetzen abbrechen [Nr]`, `besetzungen`, `aufgeben [Nr]` | Krieg, Besitzrecht |
| Städte | `/stadt`, `liste [Nation]`, `pruefen`, `gruenden <Name>`, `wappen <Stadt> [Code,entfernen]`; Admin: `/cccore staedte [annehmen,ablehnen,uebertragen]`, `/cccore wappen annehmen,ablehnen` | Städte |
| Villager-Händler | `/haendler`, `kaufen <Angebot> [geld,rohstoffe]`; Admin: `/cccore haendler setzen,entfernen` | Villager |
| Postfach | `/postfach` | |
| Startpaket | Admin: `/startpaket` (bearbeiten), `uebernehmen`, `geld <Betrag>`, `an,aus`, `info`, `testen`, `geben <Spieler>`, `leeren` | |
| Rückruf | Admin: `/rueckruf liste`, `hinzufuegen <Item>`, `entfernen <Item>`, `vorschau <Item>`, `pruefen`, `protokoll` | |
| Warenbörse | `/boerse`, Rechtsklick auf einen Börsenanschluss: Angebote, Gesuche, Abholfach | |
| Navi | `/navi <Stadt>`, `/navi <x> <z>`, `/navi stopp`, Rechtsklick auf der World Map: Navi hierher | |
| Flaggen | `/nation flagge`, `flagge anwenden <Code>`, `flagge entfernen`, `/umhang [an,aus]`; Admin: `/cccore flaggen [annehmen,ablehnen,vorschau]` | |
| Kriege | `/krieg erklaeren <Gegner> <Kriegsart> <Grund>`, `liste`, `arten`, `frieden <Gegner>` (beide Seiten), `wechseln <Gegner> <Kriegsart>` (beide Seiten); Admin: `beenden <Nr> <Ergebnis>` | §4.1, §4.2 |
| Duell | `/duell <Spieler>`, `annehmen`, `abbrechen` | Zweikampf ohne Krieg |
| Beweisakte | `/akte spieler <Spieler> [Seite]`, `gebiet <Land>`, `typ <Typ>`, `neueste`, `export <Spieler> [Anzahl]`, `loeschen <Spieler>` | §3, §4.5, §5 |
| Aktivität | `/aktivitaet [Spieler]`, `/aktivitaet bericht`, `/pause <Spieler> <Tage>` | §7.2, §7.3 |
| Staatskasse | `/staatskasse [stand <Land>]`, `einzahlen <Betrag>`, `auszahlen <Betrag>` (Staatschef), `ueberweisen <Land> <Betrag>`, `konto`; Admin: `setzen`, `geldgeben` | Länderkonto |
| Darlehen | `/darlehen [stand]`, `bedingungen`, `aufnehmen <Betrag>`, `tilgen <Betrag>` | Zentralbank |
| Kolonien | `/kolonie kosten`, `liste`, `info <Name>`, `expedition <Name> <herrscher,frei>`, `weiter <Name>`, `aufgeben`; Behörde: `genehmigen`, `ablehnen <Name> <Grund>`, `radius`, `gebuehr` | #besetztes-gebiet, #unbesetztes-land |
| Wegsteine | `/wegstein liste`, `freigeben <Land>`, `entziehen <Land>` | #waystones |
| Wahlen | `/wahl starten <Minuten> <amt true,false> <Kandidaten>`, `stimme <Name>`, `status`; `/abstimmung starten <Minuten> <Titel>`, `ja`, `nein`, `enthaltung`, `status` | #wahlen |
| Visa | `/visum erteilen <Spieler> [Tage]`, `entziehen`, `liste`, `meine` | §5.1 |
| Post | `/post senden <Land> <Text>`, `lesen`, `abgefangen`, `gesendet` | Spionage |
| Verträge | `/vertrag hinterlegen <Titel>` (Buch in der Hand), `liste`, `lesen <Nr>`, `pruefen <Nr>`, `export <Nr>` | §2 |
| Gebiete | `/gebiet hier`, `claim [Radius]`, `freigeben [Radius]`, `anzahl`; Admin: `zuweisen <Nation> [Radius]`, `zuruecksetzen [Radius]` | Claims nur ohne OPAC nötig |

Admin ist, wer OP-Level 2 hat, in der Config unter `admins` steht oder in der
Rechteverwaltung der Mod (`/cccore perms`) das Recht `crownscore.admin` hat. Ein
ausdrückliches `crownscore.admin = false` nimmt die Adminrechte auch einem OP. Ein
in LuckPerms gesetztes `crownscore.admin` zählt nicht, die Mod hat ihr eigenes
Rechtesystem.

### Was automatisch passiert

- **PvP** ist nur zwischen Nationen im Krieg erlaubt (Kriegsarten mit Kampf,
  siehe Config), sonst nur im Duell. Am Spawn nie. Staatenlose kämpfen nicht.
- **Blitzkrieg** verfällt, wenn innerhalb der Frist kein Angriff stattfindet.
- **Akte**: Blockabbau, Blocksetzen, Feuer, Kistenöffnen in fremdem Gebiet,
  Tötungen, Camping vor fremden Basen (30 Minuten) und Einreise ohne Visum
  werden protokolliert, nicht verhindert. Plündern und Scammen bleiben erlaubt.
- **Visum**: Wer länger als 30 Sekunden am Boden in fremdem Gebiet steht, löst
  eine Meldung an die Besitzernation aus. Überflüge zählen nicht.
- **Aktivitätsbericht** jede Woche (Standard Sonntag 21 Uhr) per Discord.
- **Darlehen** buchen wöchentlich eine Rate aus der Staatskasse ab, Verzug wird
  öffentlich gemacht.
- **Wahlen** enden automatisch, bei Amtswahlen wird der Sieger Staatschef.
- **Nation im Chat**: Vor dem Spielernamen steht die Nation, z.B.
  `[Saudi-Arabien] [Gamemaster] Niklas`. Das gilt auch für das Namensschild und
  Todesmeldungen. Ganzer Name oder Kürzel und die Farbe stehen in der Config.
- **Spielermodus**: Nach jedem Einloggen ist man im RP-Modus. Im Farm- oder
  AFK-Modus darf nur angreifen, wer vorher `/modus grund <Spieler> <Grund>`
  einträgt (gilt 30 Minuten, steht in der Akte). Wer angreift, landet selbst im RP
  und kann 60 Sekunden lang nicht wechseln. AFK läuft wie eine Parkscheibe bis zu
  einer Uhrzeit und fällt dann zurück auf RP. Der Modus steht in der Tabliste.
- **Blockprotokoll**: Abbau, Bauen, Explosionen mit Verursacher, Eimer, Feuer,
  Kisteninhalt, Tötungen, Chat, Befehle, Ein- und Ausloggen, fallengelassene und
  aufgehobene Items sowie Türen, Hebel und Knöpfe.

## Weltkarte und Ländergrenzen

Die Server-Map ist eine Erdkarte (49152 × 24576 Blöcke, Plattkarte: Länge und Breite
gleichmäßig auf x und z, 0/0 am Schnittpunkt von Äquator und Nullmeridian, Norden ist
−z). Die Mod kennt die Grenzen von 238 Ländern aus Natural Earth (gemeinfrei),
mit deutschen Namen. Ein Chunk entspricht etwa 13 km; Liechtenstein, San Marino und
der Vatikan sind dafür zu klein, die Antarktis ist ausgelassen.

- `/nation weltkarte import` legt alle Länder als Nationen an (Kürzel wie `DEU`).
  Bestehende Nationen werden über Kürzel oder Namen verknüpft statt doppelt angelegt.
- **Gebiet:** Wo kein eigener Claim gilt, gehört ein Chunk dem Land auf der Karte,
  aber nur, wenn diese Nation gespielt wird (Staatschef oder Mitglieder).
  Unbespielte Länder sind freies Land: keine Visum- oder Camping-Meldungen, Kolonien
  zählen dort als unbesetztes Land.
- `/nation weltkarte minimap flaeche` zeigt die Länder auf Xaero's Minimap und
  Weltkarte über Open Parties and Claims. Jede Nation hat ein **Staatskonto**, dem
  ihre Chunks gehören (Name und Farbe des Landes, ohne Bauschutz), und eine eigene
  **Party**. Besitzer der Party ist der Staatschef, solange es keinen gibt das
  Staatskonto; die Bürger sind Mitglieder, Beamte haben den Rang Admin. Neuer
  Staatschef, neue Bürger oder eine Umbenennung werden alle 30 Sekunden nachgezogen.
  Aufbau für die ganze Erde etwa 40 Sekunden (rund 1,14 Millionen Chunks, etwa 17 MB
  OPAC-Daten, beim Serverstart in unter 2 Sekunden geladen). Weil alles Land
  vergeben ist, setzen Spieler dort keine eigenen OPAC-Claims; bestehende Claims von
  Spielern bleiben unangetastet. Andere Modi: `umriss` (nur Landgrenzen und
  Küsten), `grenze` (nur Landgrenzen), `aus` (alles entfernen).
- **Eroberung:** `/nation annektieren <Land> <Nation>` gibt ein ganzes Land an eine
  Nation. Seine Chunks gehen an deren Staatskonto, die Grenze dazwischen verschwindet
  auf der Karte, der Staatschef des Eroberers hat das Land in seiner Party. Mit dem
  Stammland als Ziel bekommt eine Nation ihr Land zurück. Für Teileroberungen gibt
  `/gebiet zuweisen <Nation> [Radius]` einzelne Chunks ab, `/gebiet zuruecksetzen`
  gibt sie dem Land auf der Karte zurück.
- **Flaggen auf der Karte:** Wer Crowns Core im Client hat, sieht auf Xaero's World
  Map und Minimap statt der einfarbigen Fläche die Flagge der Nation, die das Land
  hält (eigene Flagge, sonst Landesflagge). Die Flagge ist über das Land gespannt und
  mittig zugeschnitten, an Grenzen zu anderen Besitzern liegt eine dunkle Linie, der
  Name der Nation steht weiter im Tooltip. Technisch hängt Crowns Core einen eigenen
  Highlighter in die Listen beider Karten und blendet dort die OPAC-Fläche der
  Staatskonten aus (`client/xaero/`), Xaero selbst bleibt unverändert. Config
  `[kartenflaggen]`: `aktiv`, `deckkraft` (Prozent), `breite` (Pixel pro Flagge).
- Open Parties and Claims muss auch im Modpack der Spieler sein, sonst zeigt Xaero
  nichts an.
- **Kalibrieren:** `/gebiet hier` zeigt Land und Grad. Passt das an einer bekannten
  Stadt nicht, in der Config `[weltkarte]` `mitteX`, `mitteZ` und `bloeckeProGrad`
  nachstellen und die Minimap-Anzeige neu aufbauen.
- Die Kartendaten erzeugt `tools/weltkarte/make_weltkarte.py`, die Vorschau liegt in
  `docs/weltkarte.png`.

## Länder einnehmen (`/nation land`, `/nation besetzen`)

- **Kaufen:** Freie Länder (Nation ohne Staatschef und Bürger) kauft der Staatschef
  mit `/nation land kaufen <Land>` aus der Staatskasse, nach einer Bestätigung.
  Preis = `kaufGrundpreis` + `kaufProChunk` × Größe in Chunks. `/nation land preis
  <Land>` zeigt Besitzer, Preis und ob die eigene Nation es darf.
- **Nähe:** Gekauft oder besetzt wird nur, was höchstens `nachbarAbstandChunks` vom
  eigenen Gebiet entfernt liegt (Standard 16, damit gehen auch schmale Meerengen;
  0 = direkt angrenzend, −1 = überall).
- **Besetzen:** Ein Beamter stellt sich im Krieg in ein Land der gegnerischen Nation
  (hat das Land Städte, in ein Stadtgebiet) und gibt `/nation besetzen` ein. Die
  Gebühr geht aus der Staatskasse, an seiner Position steht der Besatzungsblock
  (Standard roter Banner). Hält er `haltezeitMinuten`, wechselt die Stadt bzw. das
  Land wie bei `/nation annektieren`. Wird er abgebaut oder gesprengt, ist die
  Besetzung gescheitert und die Gebühr weg. Die Zeit läuft nur, solange jemand aus
  der angegriffenen Nation online ist (`nurWennVerteidigerOnline`). Stand alle
  15 Minuten an beide Seiten, `/nation besetzungen` listet alle, auf der Karte zeigt
  eine rote Linie den Angriff.
- **Aufgeben:** Ist kein Angreifer mehr innerhalb von `aufgabeRadius` Blöcken um die
  Stadtmitte, gilt die Besetzung nach `angreiferKulanzSekunden` als aufgegeben.
  Bleiben die Verteidiger fern, obwohl jemand von ihnen online ist, fällt die Stadt
  nach `verteidigerKulanzMinuten`. `/nation aufgeben` geht für beide Seiten.
- **Verteidiger am Banner** (`verteidigerrecht`, Standard an): Es wird kein
  Besatzungsblock gesetzt. Gekämpft wird am Hauptbanner der Stadt (`/stadt banner`,
  sonst Stadtmitte), bei einem Land ohne Städte an der Stelle, an der die Besetzung
  beginnt. Am Banner heißt: `verteidigerRadius` Blöcke waagerecht, `verteidigerHoehe`
  nach oben und unten.
  - Beginnen geht nur am Banner, nur wenn jemand aus der angegriffenen Nation im RP
    online ist, und nicht, solange ein Verteidiger im RP am Banner steht.
  - Läuft die Besetzung, steht die Uhr, solange ein Verteidiger am Banner ist. Ist
    `angreiferAmBannerSekunden` lang kein Angreifer am Banner, ist sie gescheitert.
  - Tötet ein Verteidiger im Kampfgebiet (`aufgabeRadius`) einen Angreifer, ist sie
    gescheitert (`verteidigerKillBeendet`). Wer dort fällt, blockiert sie nicht mehr.
  - Anreise: Die Verteidiger haben `anreiseMinutenPro100Bloecke` pro 100 Blöcke Abstand
    (nächster Verteidiger im RP beim Start, höchstens `anreiseMaxMinuten`), erst danach
    läuft `verteidigerKulanzMinuten`.
  - Nach dem Start läuft die Uhr auch weiter, wenn die Verteidiger offline gehen. Wird
    einer von ihnen gekickt oder gebannt, steht sie, bis er wieder online ist.
  - Den Banner ins Hauptgebäude zu stellen und sich nicht einzumauern, regeln die
    Serverregeln.
- **Fremde Claims:** Gesetzt wird nicht im eigenen Gebiet und nicht in fremden
  Spieler-Claims. Claimt nach dem Setzen ein Dritter den Block, hält die Besetzung an,
  bis der Claim weg ist (die Angreifer müssen in der Nähe bleiben, die Kulanz der
  Verteidiger steht). Claimen ihn die Angreifer selbst, scheitert sie.
- **Schutz:** Besetzen nur im Krieg mit erlaubtem Kampf, neue Nationen sind
  `schutzNeueNationTage` geschützt, das Stammland ist erst einnehmbar, wenn die
  Nation sonst nichts mehr hat, ein eingenommenes Land ist `sperreNachEroberungTage`
  gesperrt, eine Nation hat höchstens `gleichzeitigeBesetzungen` laufende Besetzungen.

## Städte, Villager-Händler und Postfach

- **Stadt beantragen:** `/stadt gruenden <Name>` am Standort oder Rechtsklick auf der
  World Map („Stadt hier beantragen“, eingehängt per Mixin in Xaero's Rechtsklick-Menü,
  `mixin/GuiMapMixin.java`). Geprüft werden `stadt.mindestBetten` im Umkreis
  `stadt.radius`, eine Glocke, `stadt.mindestAbstand` zur nächsten Stadt und das eigene
  Gebiet. Pro Nation ist ein Antrag gleichzeitig offen.
- **Bestätigen:** Admins bekommen den Antrag im Spiel (Knöpfe Hinreisen, Annehmen,
  Ablehnen), im `/postfach` und im Discord (Webhook `webhookAntraege`, sonst News). Ist
  der Antrags-Dienst eingerichtet (`antragSchluessel`), steht im Discord ein Link zum
  Entscheiden im Browser. Die Mod holt die Entscheidungen alle 30 Sekunden selbst ab.
- **Karte:** Stadtgebiete (`stadt.gebietChunks` um die Mitte) bekommen auf beiden Karten
  einen goldenen Rahmen, wartende Anträge einen grauen gestrichelten.
- **Eroberung:** In Ländern mit Städten steht der Besatzungsblock in einem Stadtgebiet.
  Die eroberte Stadt geht samt Gebiet an den Angreifer, wer alle Städte eines Landes
  hält, bekommt das ganze Land.
- **Villager-Händler:** `/cccore haendler setzen`, Kaufmenü per Rechtsklick (Linksklick =
  Geld, Rechtsklick = Rohstoffe), oder `/haendler kaufen`. Angebote, Grenzen pro
  Stadtanzahl, `unbegrenztAb`, `aufschlagProzent` und `erholungProzentProTag` in
  `[villagerkauf]`.
- **Postfach:** `/postfach` als Truhenmenü. Klick liest, Shift-Klick löscht.

### Antrags-Dienst (`editor/antraege/`)

Läuft im Docker-Compose des Rechte-Editors (Python-Container, Seite unter
`/antraege/`). In `editor/.env` `ANTRAEGE_SCHLUESSEL=<zufälliger Wert>` setzen, denselben
Wert in `config/crownscore-geheim.toml` bei `antragSchluessel`, dann `docker compose up -d`. Jeder Antrag
hat ein eigenes Token, das nur im Discord-Link steht (im Teil nach `#`, landet also in
keinem Server-Log). Der Discord-Kanal für `antraege` sollte nur für Admins sichtbar sein.

## Flaggen als Umhang (`/nation flagge`)

Jeder Bürger trägt die Flagge seiner Nation als Umhang. Ein Umhang ist hochkant,
die Flagge wird deshalb gedreht wie ein Banner am Mast (Mastseite oben) und füllt
die Fläche, Überstand wird mittig abgeschnitten. Die Textur hat die achtfache
Auflösung eines normalen Umhangs (512 × 256), Wappen und Schrift bleiben scharf.

- **Landesflaggen:** Ohne eigene Flagge trägt eine Nation die echte Flagge ihres
  Landes auf der Weltkarte. Alle 238 Flaggen stecken in der Mod (flagcdn.com,
  gemeinfrei, erzeugt mit `tools/flaggen/make_flaggen.py`).
- **Eigene Flagge:** Der Staatschef öffnet mit `/nation flagge` die Upload-Seite im
  Browser (Ordner `editor/flagge/`, läuft im selben Container wie der Rechte-Editor),
  lädt ein Bild hoch, sieht den Umhang in einer 3D-Vorschau und bekommt einen Code.
  `/nation flagge anwenden <Code>` holt das Bild auf den Server.
- **Freigabe:** Neue Flaggen warten, bis ein Admin sie mit `/cccore flaggen`
  prüft (Bild im Browser, Vorschau auf dem eigenen Rücken, annehmen oder ablehnen).
  Abschaltbar mit `umhang.freigabe = false`.
- `/umhang aus` schaltet den Flaggen-Umhang für sich selbst ab, dann ist ein
  normaler Minecraft-Umhang wieder sichtbar. `/nation flagge entfernen` geht zurück
  zur Landesflagge.
- **Client:** Sehen kann die Umhänge, wer Crowns Core im Modpack hat. Der Server
  schickt jede Textur nur einmal pro Spieler und danach nur noch Änderungen.
  Elytren und die Skin-Einstellung „Umhang aus“ werden beachtet.

## Gericht (`/gericht`, Richterpult, Rednerpult)

Verhandlungen laufen im Spiel und gleichzeitig im **Bühnenkanal** des Gerichts im Discord.
Der Richter bestimmt im Spiel, wer spricht, der Bot holt diese Leute im Discord auf die
Bühne (Sprecher) und schickt sie danach zurück ins Publikum. IGN und Discord-Name kommen aus
der Verknüpfung (`/verknuepfen` im Discord, `/discord verknuepfen <Code>` im Spiel).

- **Richter:** Admins ernennen sie mit `/gericht richter ernennen <Spieler>`, Admins dürfen
  immer richten.
- **Richterpult** (Block): Rechtsklick öffnet für Richter die Oberfläche. Dort wird die
  Verhandlung mit Titel eröffnet und geschlossen. Die Liste zeigt alle auf der Discord-Bühne und
  alle Wortmeldungen mit IGN und Discord-Name, dazu Knöpfe **Wort geben**, **Wort nehmen** und
  **Allen das Wort nehmen**. Änderungen aus dem Discord (jemand kommt dazu, hebt die Hand)
  erscheinen sofort. Ohne Block geht dasselbe mit `/gericht pult`.
- **Rednerpult** (Block): Rechtsklick meldet sich zu Wort, Richter bekommen eine Meldung mit
  Knopf **[Wort geben]**. Schleichen + Rechtsklick zieht die Meldung zurück oder gibt das Wort
  ab. Im Discord zählt Hand heben auf der Bühne genauso als Wortmeldung.
- **Eröffnen** startet die Bühne im Discord mit dem Titel als Thema, meldet es allen im Spiel
  und im Gerichtskanal, der Richter selbst bekommt das Wort. **Schließen** beendet die Bühne.
- Wer nicht verknüpft ist oder nicht auf der Bühne ist, kann kein Wort bekommen. Das Pult
  zeigt das an.

![Gerichtssaal](docs/bilder/gericht_saal.png)
![Richterpult](docs/bilder/gericht_pult.png)

**Einrichtung im Discord:** einen Bühnenkanal (Stage) anlegen und seine ID in
`[discordbot] kanalGerichtBuehne` eintragen. Der Bot braucht in diesem Kanal die Rechte
*Kanäle verwalten*, *Mitglieder stummschalten* und *Mitglieder verschieben*. Den Intent für
Sprachstatus fordert der Bot selbst an, sobald der Kanal gesetzt ist (nach `/discord neustart`
oder Serverneustart). Rezepte: Richterpult aus Lesepult, Goldbarren, Schwarzeichenstufen und
-brettern, Rednerpult aus Lesepult und einer Schwarzeichenstufe.

### Klagen, Geschworene und Urteile

- **Klage:** `/gericht klage <Spieler> <Grund>`. Richter bekommen eine Meldung und Post, der
  Beklagte auch. Offene Fälle stehen am Richterpult im Reiter **Fälle** und unter
  `/gericht faelle`.
- **Verhandeln:** Am Pult (Reiter Fälle) oder mit `/gericht verhandeln <Nr>`. Das eröffnet die
  Verhandlung mit dem Fall als Titel. In eigener Sache darf niemand richten. Wird ohne Urteil
  geschlossen, ist der Fall wieder offen (vertagt). `/gericht abweisen <Nr> [Grund]` weist ab.
- **Geschworene:** Freiwillige melden sich mit `/gericht geschworene anmelden`. Der Richter lost
  aus dieser Liste aus (wer online ist zuerst, Kläger und Beklagter nie) oder ernennt sie selbst.
  Ausgeloste bekommen Bescheid und Post.
- **Abstimmung der Geschworenen:** „Schuldig“ oder „Nicht schuldig“, im Stimmzettel im Spiel und
  als Umfrage im Discord, nur Stimmen der Geschworenen zählen. Der Zwischenstand bleibt geheim,
  der Richter kann vorzeitig auszählen.
- **Urteil** (Reiter Urteil oder `/gericht urteil ...`), auch mehrere Strafen nacheinander:
  - **Freispruch**
  - **Geldstrafe** an den Kläger oder an den Staat (verfällt). Fehlt Geld, wird der Rest beim
    nächsten Login eingezogen, Kläger, die offline sind, bekommen ihr Geld beim Login.
  - **Haft** im Gefängnis (Admin setzt es mit `/gericht gefaengnis setzen`). Gezählt wird nur die
    Zeit, die der Häftling online ist. Wer sich mehr als 6 Blöcke entfernt, wird zurückgeholt.
    `/gericht freilassen <Spieler>` beendet die Haft vorzeitig.
  - **Bann** für einige Stunden.
- Urteile gehen an alle im Spiel, in den Gerichtskanal, auf die Bühne und an Kläger und
  Beklagten. Grenzen in `[gericht]`: `geschworene`, `strafeMax`, `haftMaxMinuten`, `bannMaxStunden`.

## Wahlen und Abstimmungen (`/stimmzettel`)

Alle Wahlen in einer Nation, Abstimmungen im Parlament und die Abstimmungen der Geschworenen
laufen über denselben **Stimmzettel**: `/stimmzettel` (oder Knopf im Chat, Crowns-Menü) zeigt
alles, wo man abstimmen darf, mit Knopf je Option, eigener Stimme und Restzeit. Zu jeder neuen
Abstimmung bekommen alle Stimmberechtigten eine Chatzeile mit Knöpfen.

Jede Abstimmung läuft gleichzeitig als **Umfrage im Discord** (Kanal `[discordbot]
kanalAbstimmungen`, leer = News). Gezählt werden nur Stimmen von verknüpften Konten, die auch
im Spiel abstimmen dürften; wer nicht zählt, bekommt einmal eine DM mit dem Grund. Die
Discord-Umfrage zeigt deshalb alle Klicks, das amtliche Ergebnis kommt vom Server. Ändert jemand
seine Stimme im Spiel, gilt die neue. Am Ende schließt der Bot die Umfrage. Abschalten mit
`[discordbot] umfragen = false`.

## Tageszeitung (`/zeitung`)

Jeden Morgen (`[zeitung] uhrzeit`, Standard 07:00) erscheint eine Ausgabe des „Crowns Kurier“
(`name`). Sie enthält alles seit der letzten Ausgabe:

- jede Meldung im Chat und im Discord (Kriege, Urteile, Wahlen, Börse, Städte usw.), Tode und
  Fortschritte der Spieler,
- was nirgends gemeldet wurde: Der Server merkt sich bei jeder Ausgabe einen Stand
  (Statistiken jedes Spielers, Mitglieder, Staatschefs, Staatskassen, Städte und Länder jeder
  Nation) und schreibt die Unterschiede hinein, also Tagesbeste beim Abbauen, Herstellen, Jagen,
  Reisen, neue Spieler, neue Bürger, gewachsene Kassen,
- Börsengeschäfte (Umsatz, größtes Geschäft, meistgehandelt) und wo am meisten los war.

Geschrieben wird von einem Sprachmodell bei **NVIDIA NIM** (Schlüssel `nimSchluessel` in
`config/crownscore-geheim.toml`, Modell `[zeitung] modell`). Es bekommt nur diese Fakten und soll
nichts erfinden. Ohne Schlüssel oder wenn das Modell nicht antwortet, entsteht eine schlichte
Ausgabe direkt aus den Fakten.

**Fotos:** Der Server kann nichts rendern, deshalb kommen die Bilder von den Clients. Bei
Ereignissen (Verhandlung, Urteil, Stadtgründung, Kriegserklärung) und etwa alle 90
Spielerminuten unterwegs fragt der Server bei einem Spieler ein Foto an; dessen Client
fotografiert das Spielbild ohne Bedienelemente (nie den Desktop) und meldet das im Chat. Jeder
kann das in `config/crownscore-client.toml` (`autoFotos`) abschalten. Mit der **Reporter-Kamera**
(Rezept: Redstone, Glasscheibe, Eisen) macht man bewusst Pressefotos mit Bildunterschrift, sie
haben Vorrang in der Zeitung. Admins sehen und löschen Fotos mit `/zeitung fotos`.

Jeder, der in den letzten `empfaengerTage` Tagen online war, bekommt die Ausgabe als Gegenstand
ins **Postfach** (Klick legt sie ins Inventar, Rechtsklick liest sie). `/zeitung` liest die
neueste, `/zeitung archiv` listet ältere, `/zeitung exemplar` legt ein Exemplar ins Inventar,
`/zeitung erstellen` (Admin) schreibt sofort eine Ausgabe. Im Discord erscheint die Ausgabe mit
Fotos im Kanal `[zeitung] kanal` (leer = News).

![Zeitung](docs/bilder/zeitung_titel.png)
![Reporter-Kamera](docs/bilder/zeitung_kamera.png)

## Startpaket (`/startpaket`)

Spieler, die zum allerersten Mal auf den Server kommen, bekommen ein Startpaket:
Gegenstände und auf Wunsch Startgeld. Als neu zählt, wer laut Spielstatistik das
Spiel noch nie verlassen hat und das Paket noch nicht bekommen hat. Wer vor dem
Update schon gespielt hat, bekommt also nichts.

- `/startpaket` öffnet eine Truhe, die aussieht wie das eigene Inventar: oben drei
  Reihen Inventar, darunter die Schnellleiste, unten links Helm, Brustpanzer, Hose,
  Schuhe und die Zweithand. Gegenstände hineinlegen, Truhe schließen, gespeichert.
- `/startpaket uebernehmen` macht das eigene Inventar samt Rüstung zum Startpaket.
- `/startpaket geld <Betrag>` legt das Startgeld fest (0 = keins). Ist das Konto beim
  ersten Login noch nicht bereit, wird das Geld beim nächsten Login nachgezahlt.
- `/startpaket an` und `aus` schalten die Ausgabe, `info` zeigt Inhalt und Zahl der
  ausgegebenen Pakete, `testen` gibt es dir selbst, `geben <Spieler>` von Hand.

Jeder Gegenstand landet auf seinem Platz. Ist der belegt, kommt er irgendwo ins
Inventar, ist alles voll, fällt er vor die Füße.

## Rückruf gesperrter Items (`/rueckruf`)

Wird ein Item nachträglich gesperrt, etwa die MekaSuit über `kubejs/server_scripts/ruestungen_bann.js`,
behalten alle ihre schon gebauten Stücke. `/rueckruf hinzufuegen mekanism:mekasuit_helmet` ändert das:

- Sobald ein gesperrtes Item ins Inventar kommt (aufheben, aus einer Truhe nehmen, `/give`), wird es
  im selben Moment eingezogen und erstattet.
- Eingezogen wird aus Inventar, Rüstungsplätzen, Zweithand, Endertruhe, aus Rucksäcken und Shulkerkisten
  darin und aus jeder Truhe oder Maschine, die jemand öffnet. Spieler online sofort und danach jede
  Minute, alle anderen beim nächsten Login. Spieler im Kreativmodus werden nicht durchsucht.
- Zurück gibt es die Zutaten des Rezepts (bei Tags das erste passende Item), bei Mekanism-Ausrüstung
  zusätzlich alle eingebauten Module. Das Rezept wird auch gefunden, wenn KubeJS es entfernt hat, dann aus
  den Rezeptdateien der Mod. `/rueckruf vorschau <Item>` zeigt vorher, was es gibt.
- Alles kommt in einen Rucksack von Sophisticated Backpacks (der kleinste, der reicht, ohne die Mod eine
  Shulkerkiste) namens „Rückruf: Erstattung“. Ist das Inventar voll, liegt er im `/postfach`.
- Der Spieler bekommt eine Chatmeldung, `/rueckruf protokoll` zeigt, wem was eingezogen wurde.

Für die MekaSuit also alle vier Teile zurückrufen: `mekasuit_helmet`, `mekasuit_bodyarmor`,
`mekasuit_pants`, `mekasuit_boots` (jeweils mit `mekanism:` davor).

## Crowns-Menü (Taste K, `/cccore menue`)

Alle Befehle gibt es auch als Oberfläche. Die Taste **K** (in den Steuerungs-Einstellungen
änderbar) oder `/cccore menue` öffnet das Crowns-Menü. Die Befehle selbst bleiben unverändert.

- Links die Module, rechts die Befehle mit Beschreibung und Rolle, oben eine Suche über alle
  Befehle. Das Menü zeigt nur, was der Spieler darf, denn es liest den Befehlsbaum, den der
  Server je nach Rolle und Rechten schickt.
- Ein Klick auf einen Befehl öffnet ein Formular: ein Feld pro Platzhalter, Pflichtfelder mit *,
  feste Auswahlen (z.B. Wahlmodus, `true|false`) als Knopf. Die Felder schlagen wie die
  Tab-Vervollständigung Spieler, Nationen, Städte usw. vor, auch nach Teilwörtern. Namen mit
  Leerzeichen setzt das Menü selbst in Anführungszeichen.
- **Ausführen** schickt den ganz normalen Befehl. Die Antwort des Servers erscheint unten im
  Menü (und wie immer im Chat), Knöpfe in der Antwort lassen sich anklicken. Befehle mit eigener
  Oberfläche (Warenbörse, Händler, Postfach) öffnen diese.
- Die Einträge kommen aus `commands.tsv`. Ein neuer Befehl, der dort steht, ist damit
  automatisch auch im Menü.

![Crowns-Menü](docs/bilder/menue_liste.png)
![Vorschläge](docs/bilder/menue_vorschlag.png)
![Antwort im Menü](docs/bilder/menue_antwort.png)

## Warenbörse (`/boerse`, Börsenanschlüsse)

Spieler und Nationen handeln über eine Oberfläche miteinander. Statt einer Truhe am
Marktplatz hängt jeder einen **Börsenanschluss** an sein eigenes Lager. Rechtsklick auf
den Anschluss öffnet die Börse, die Ware geht beim Abschluss direkt von Lager zu Lager.

![Anschlüsse](docs/bilder/warenboerse_anschluesse.png)

| Block | Schließt an | Rezept |
|---|---|---|
| Börsenanschluss | Nachbarn mit Inventar: Truhen, Fässer, Iron Chests, Storage-Drawers-Controller, Mekanism-Behälter, aufgestellte Backpacks | Truhe, Gold, Smaragd, Komparator, Bretter |
| ME-Börsenanschluss | das ganze AE2-Netz per Kabel, braucht Strom und einen Kanal | ME Interface, Engineering/Logic Processor, Fluix, Smaragdblock |
| QIO-Börsenanschluss | neben einem QIO-Block: die ganze Frequenz (eigene oder öffentliche) | QIO Dashboard, Ultimate Control Circuit, Atomic Alloy, Polonium, Smaragdblock |
| Create-Börsenanschluss | neben einem selbst gesetzten Stock Link: die Lager aller eigenen Packager im Netz | Stock Link, Precision Mechanism, Messing, Smaragdblock |

Die Anschlüsse für AE2, QIO und Create gibt es nur, wenn die Mod geladen ist. Sie nutzen
die Texturen der jeweiligen Mod (zur Laufzeit geladen) mit einem Schild darauf. Der
ME-Anschluss hat eine Seite im AE2-Handbuch (GuideME), der Create-Anschluss eine
Ponder-Szene (W über dem Block halten).

**Handeln:**
- **Angebot:** Ware aus dem Lager wählen (mit Anzeige, wie viel man hat), Menge pro Los,
  Anzahl Lose und bis zu drei Preise zur Wahl, je Geld und/oder ein Gegenstand. Der Käufer
  wählt beim Kauf einen Preis.
- **Gesuch:** gesuchte Ware und genau eine Gegenleistung. Die Auswahl enthält alle Varianten
  wie im Kreativ-Inventar, also auch jedes Verzauberungsbuch je Stufe und alle Tränke. Die Suche
  findet deutsche Namen und englische IDs („mending“, „sharpness“).
- **Passende Stücke:** Beim Liefern und Bezahlen zählt jedes Stück mit gleichem Gegenstand und
  gleichen Verzauberungen. Reparaturkosten vom Amboss und die Reihenfolge der Verzauberungen
  sind egal, der Empfänger bekommt das echte Stück.
- **Treuhand:** Was der Ersteller gibt, wird beim Erstellen aus Lager oder Konto genommen
  und beim Zurückziehen zurückgegeben. Der Abschluss kann deshalb nicht an fehlender Ware
  scheitern.
- **Lieferung:** sofort von Lager zu Lager. Was nicht passt oder kein Lager hat, landet im
  Abholfach. Die Lieferung steckt in einer eigenen Methode, damit später ein Zugsystem sie
  übernehmen kann.
- **Geld:** Spieler über Money for Everyone, Nationsanschlüsse über die Staatskasse
  (Staatschef und Beamte). Erlöse für Spieler, die offline sind, gibt es beim Login.
- **Lieferaufträge und Fristen:** Jeder Auftrag kann eine Frist in Tagen bekommen. Ein Gesuch
  mit Frist ist ein Lieferauftrag, zum Beispiel 500 Lose zu je 1 Eisen für je 4 Geld, bis Freitag:
  jeder kann beliebig viele Lose liefern, bezahlt wird sofort aus der Treuhand. Nach der Frist
  schließt der Auftrag und der Rest geht zurück.
- **Preisverlauf:** Reiter **Preise** zeigt für jeden gegen Geld gehandelten Gegenstand den
  Tagesschnitt der letzten 30 Tage als Kurve, den letzten Preis, den Schnitt der letzten 7 Tage
  und die gehandelte Menge.
- **Gebühr:** Ein Teil vom Geld jedes Verkaufs geht an die Staatskasse der Nation des
  Verkäufers. Den Satz legt jede Nation selbst fest: `/nation boersengebuehr <Prozent>`
  (Staatschef), `/nation boersengebuehr standard` nimmt wieder den Server-Standard
  `gebuehrProzent`. Mehr als `gebuehrMax` (Standard 25 %) geht nicht. Den Satz zeigen
  `/nation info` und die Börse unten an.
- **Meldungen:** neue Aufträge im Chat (mit Knopf zum Öffnen) und im Discord, der Ersteller
  bekommt Käufe und Lieferungen gemeldet, offline ins Postfach.
- **Schutz:** Anschlüsse abbauen darf nur der Besitzer oder ein Admin, fremde Anschlüsse
  zeigen die Börse ohne Lager. QIO und Create nutzen nur eigene Frequenzen und Stock Links.

![Angebote](docs/bilder/warenboerse_angebote.png)
![Neuer Auftrag](docs/bilder/warenboerse_neu.png)

## Spielzeit in Google Sheets (`[tabelle]`)

Der Server schreibt die Spielzeit live in eine Google-Tabelle: alle `intervallMinuten`
(Standard 5) und gleich nach jedem Login und Logout. Dafür hängt an der Tabelle ein
Apps Script, das Google selbst ausführt. Ein Google-Cloud-Projekt oder ein Dienstkonto
braucht es nicht.

- **Übersicht:** Rangliste nach Gesamtspielzeit (Platz, Spieler mit Kürzel,
  Gesamtspielzeit, Wochenende), dazu laufende Woche, Wochenziel, online und zuletzt
  online, Tode, Spieler und Mobs getötet, Strecke, abgebaute Blöcke und Kontostand. Der
  Name führt auf das Blatt des Spielers.
- **Ranglisten:** die besten zehn in 16 Kategorien: Spielzeit, Wochenende, Strecke, Boot,
  abgebaut, gesetzt, hergestellt, Mobs und Spieler getötet, Tode, Schaden, Fische,
  Dorfbewohner-Handel, Tiere gezüchtet, Sprünge, Kontostand.
- **Ein Blatt je Spieler:** Nation, Rolle, Modus, Pause, Woche und Ziel,
  Gesamtspielzeit, alle Wochen (Werktage, Wochenende, Ziel erfüllt) und die letzten 500
  Sitzungen mit Beginn, Ende und Dauer. Daneben **alle Statistiken**:
  - Crowns Core: Kontostand (zuletzt online), Staatskasse, Mitglieder, Länder, Städte,
    Kriege und Börsengebühr der Nation, selbst gegründete Städte, offene Börsenaufträge,
    Abholfach, Discord verknüpft, Richter.
  - Minecraft: jede Statistik, die der Spieler hat (Zeiten, Strecken je Fortbewegungsart,
    Schaden, Sprünge, Fische, Handel, Truhen, Werkbänke usw., auch die von Mods).
  - Listen mit den 15 häufigsten: abgebaute Blöcke, benutzt und gesetzt, hergestellt,
    aufgehoben, fallen gelassen, verbraucht, getötete Kreaturen, getötet von.

  Ändert ein Spieler seinen Namen, wird das Blatt umbenannt.

**Einrichten:**
1. Neue Google-Tabelle, *Erweiterungen > Apps Script*, den Inhalt von
   `tools/google-tabelle/Code.gs` einfügen und bei `SCHLUESSEL` einen langen
   Zufallswert eintragen.
2. *Bereitstellen > Neue Bereitstellung*, Typ *Web-App*, ausführen als *Ich*, Zugriff
   *Jeder*. Die URL endet auf `/exec`.
3. In `config/crownscore-geheim.toml` `tabelleUrl` und `tabelleSchluessel` eintragen,
   in der Server-Config `tabelle.aktiv = true`.
4. `/cccore tabelle senden` schickt alle Spieler, `/cccore tabelle` zeigt, ob es klappt.

Nach einem Update von `Code.gs`: Code ersetzen (Schlüssel wieder eintragen), dann
*Bereitstellen > Bereitstellungen verwalten > Bearbeiten > Version: Neue Version*. Die URL
bleibt gleich.

## Navi für Schiffe (`/navi`)

Seeroute von der eigenen Position zu einer Stadt oder zu Koordinaten, wie bei einem
Navi im Auto. Das Ziel setzt man mit `/navi <Stadt>`, `/navi <x> <z>` oder auf der
World Map per Rechtsklick und **Navi hierher**. Liegt dort eine Stadt, heißt das Ziel
wie sie.

- **Route:** Der Server sucht auf der Weltkarte (ein Feld pro Chunk) den kürzesten Weg
  über Wasser, um Küsten und Inseln herum, und meidet dabei die ersten Felder vor der
  Küste. Meerengen, die auf dem Raster zu schmal sind (Gibraltar, Öresund, Großer Belt,
  Dardanellen, Bosporus, Straße von Kertsch), sind geöffnet. Binnenseen wie das
  Kaspische Meer sind getrennt. Die Suche läuft in einem eigenen Thread, Hamburg nach
  New York dauert etwa 2 Sekunden.
- **Anzeige:** Die Route liegt als blaue Linie auf Minimap und World Map, das Ziel als
  weißer Ring und als Wegpunkt. In der Actionbar steht, wohin es geht („in 200 Blöcken
  links halten“) und wie weit es noch ist.
- **Unterwegs:** Wer mehr als 96 Blöcke von der Route abkommt, bekommt automatisch eine
  neue Route. Am Ziel (40 Blöcke) endet das Navi von selbst, `/navi stopp` beendet es
  vorher.
- **Städte:** Wählbar sind die eigenen Städte und fremde, die man schon entdeckt hat.
- **Config `[navi]`:** `aktiv`, `bloeckeProSekunde` für die geschätzte Fahrzeit.
- **Client:** Die Linie braucht Crowns Core im Modpack. Ohne bekommt man die Wegpunkte
  als Liste im Chat.

## Spielermodus

| Modus | Bedeutung | Angriff |
|---|---|---|
| RP | normales Rollenspiel, Standard nach dem Einloggen | nach den Kriegsregeln |
| Farm | Ressourcen sammeln, RP vorbereiten | nur mit eingetragenem Grund |
| AFK | an der AFK-Farm, mit Endzeit wie eine Parkscheibe | nur mit eingetragenem Grund |

Duelle gelten unabhängig vom Modus, weil beide zugestimmt haben.

## Blockprotokoll (`/cccore admin`)

Funktioniert wie CoreProtect. Gespeichert wird in einer eingebetteten H2-Datenbank
unter `world/crownscore/protokoll.mv.db`, geschrieben wird gesammelt im Hintergrund.

Parameter für `lookup`, `rollback` und `restore`:

| Parameter | Bedeutung | Beispiel |
|---|---|---|
| `u:` | Spieler, mehrere mit Komma, Verursacher wie `#tnt` oder `#creeper` | `u:Ghast0607,#creeper` |
| `t:` | Zeitraum zurück | `t:2h30m`, `t:3d`, `t:1w` |
| `r:` | Radius um dich, oder `#world`, `#global`, `#overworld`, `#nether`, `#end` | `r:20` |
| `a:` | Aktion: `block`, `+block`, `-block`, `container`, `+container`, `-container`, `item`, `kill`, `chat`, `command`, `session`, `click` | `a:-block` |
| `b:` | nur diese Blöcke, Items oder Wesen | `b:diamond_ore,chest` |
| `e:` | ausschließen, Blöcke oder Spieler | `e:dirt` |
| `#preview` | Rollback erst nur für dich anzeigen, dann `anwenden` oder `abbrechen` | |
| `#count` | nur die Anzahl der Treffer | |

Ein Rollback ohne `r:` gilt für 10 Blöcke um dich. Für eine ganze Welt braucht er
zusätzlich `u:`, `t:` oder `b:`. Zurückgesetzt werden Blöcke samt Inhalt,
Kisteninhalte und getötete Tiere. Chat, Befehle und Klicks sind nur zum Nachsehen.
`undo` macht den eigenen letzten Rollback oder Restore rückgängig. Zurückgesetzte
Einträge erscheinen in der Abfrage durchgestrichen.

### Inventare ansehen (`/cccore admin invsee`)

Für Admins (Recht `crownscore.cccore.admin.<befehl>`):

- `invsee <Spieler>`: Inventar in einer Truhenansicht, Reihe 1 bis 3 Hauptinventar,
  Reihe 4 Schnellleiste, Reihe 5 Helm, Brust, Beine, Füße und Nebenhand.
- `endersee <Spieler>`: Endertruhe.
- `curiossee <Spieler>`: Curios-Slots, nur solange der Spieler online ist.
- `backpacksee <Spieler> [Nr]`: Backpacks von Sophisticated Backpacks in Inventar,
  Endertruhe und Curios. Ohne Nummer eine Liste zum Anklicken, mit Nummer der Inhalt mit
  Seiten. Felder mit mehr als einem Stapel (Stapel-Upgrade) kann man nur herausnehmen.

Online wirkt jede Änderung sofort. Offline lädt der Server die Spielerdatei und schreibt
sie beim Schließen zurück. Kommt der Spieler in der Zeit online, schließt sich die
Ansicht ohne zu speichern. Backpack-Inhalte liegen in den Weltdaten von Sophisticated
Backpacks und gehen deshalb auch offline. Öffnen und Schließen stehen im Server-Log.

## Rechte (`/cccore perms`)

Funktioniert wie LuckPerms. Gespeichert wird in `world/crownscore/permissions.json`,
die Datei lässt sich auch von Hand bearbeiten und mit `/cccore perms reload` laden.

- **Gruppen** haben ein Gewicht, erben von anderen Gruppen und tragen Rechte, ein
  Präfix und ein Suffix. Jeder Spieler ist mindestens in `default`.
- **Reihenfolge**: Spielerrechte vor Gruppenrechten, Gruppen nach Gewicht, im
  selben Halter der genaue Knoten vor dem Platzhalter (`a.b.c`, `a.b.*`, `a.*`, `*`).
- **Befristet** mit einer Dauer wie `7d`, **pro Dimension** mit einer Dimension wie
  `minecraft:the_nether`.
- **Laufbahnen** (Tracks) für Ränge: `promote` und `demote` schieben einen Spieler
  eine Gruppe weiter.
- **Präfix** erscheint im Chat und in der Tabliste, Farben mit `&`.

Welche Knoten es gibt:

| Knoten | Wirkung |
|---|---|
| `crownscore.<Befehl>.<Unterbefehl>` | eigener Befehl, z.B. `crownscore.krieg.erklaeren`, `crownscore.cccore.admin.rollback` |
| `crownscore.admin` | Adminrechte der Mod |
| `command.<name>` | jeder Befehl, auch Vanilla und andere Mods, z.B. `command.gamemode` |
| beliebige Forge-Knoten | Mods, die die Forge-PermissionAPI nutzen |

Ohne Eintrag gilt die Rolle aus der Befehlsliste (Alle, Bürger, Beamte,
Staatschef, Admin) beziehungsweise die normale OP-Prüfung. Ein Recht kann einen
Befehl sperren oder sichtbar machen, ersetzt aber nicht die Rolle im Spiel: Wer
`crownscore.krieg.erklaeren` bekommt, sieht den Befehl, Krieg erklären darf
trotzdem nur der Staatschef. `crownscore.admin` wirkt nur, wenn es ausdrücklich
gesetzt ist, `crownscore.*` oder `*` machen niemanden zum Admin. `true` gibt frei,
`false` sperrt. Was jemand nicht nutzen darf, sieht er auch nicht in der
Tab-Vervollständigung. Der Server schickt den Befehlsbaum bei jeder Rechte- oder
Rollenänderung neu.

**Im Browser einstellen:** `/cccore perms editor` lädt die Rechte in den eigenen
Rechte-Editor (der LuckPerms-Web-Editor mit Crowns-Core-Logo, Ordner
[`editor/`](editor/README.md), läuft per Docker auf dem eigenen Server). Dort
bearbeiten, speichern und `/cccore perms applyedits <Code>` eingeben. Übernommen
wird nur, was im Editor geändert wurde; was inzwischen im Spiel geändert wurde,
bleibt erhalten. Gruppen, Laufbahnen, Präfixe, Gewicht, Ablaufzeiten und die
Dimension als Kontext `world` gehen in beide Richtungen.

Damit andere Mods die Rechte nutzen, trägt sich die Mod beim Start als
Forge-Permission-Handler ein (`permissionHandler` in `forge-server.toml`), sofern
dort noch der Standard steht. Ein anderer Handler wie LuckPerms wird nicht
überschrieben.

## Discord-Bot (`[discordbot]`)

Ein eigener Bot mit Token, kein Webhook. Er läuft im Server mit, braucht keine
zusätzliche Bibliothek und ist ausgeschaltet, bis `aktiv`, `server` und der Token
(`botToken` in `config/crownscore-geheim.toml`) gesetzt sind. Ist für eine Meldungsart ein Kanal gesetzt (`kanalKriegsnews`,
`kanalNews`, `kanalAktivitaet`, `kanalGericht`, `kanalAntraege`), schreibt der Bot
dorthin, sonst gilt wie bisher der Webhook.

**Einrichten:** Im Discord Developer Portal eine Application mit Bot anlegen, den
Token in `config/crownscore-geheim.toml` bei `botToken` eintragen (nie in Chats oder Repos). Für die Chat-Brücke den
*Message Content Intent* einschalten. Den Bot mit den Scopes `bot` und
`applications.commands` und den Rechten *Rollen verwalten*, *Spitznamen verwalten*,
*Nachrichten senden* und *Dateien anhängen* einladen und seine Rolle über die
Nationsrollen schieben. Server- und Kanal-IDs gibt es im Entwicklermodus per
Rechtsklick. Nach Änderungen an der Config `/discord neustart`.

**Verknüpfen:** Im Discord `/verknuepfen`, dann im Spiel `/discord verknuepfen <Code>`. Admins können einen Code auch
selbst zuordnen: `/discord zuordnen <Code> <Spieler>`. Zum Testen tippt
`tools/discord_test_tippen.py` alle Befehle in den Discord-Client (`pip install keyboard`).

**Befehle im Discord**

| Befehl | Wer | Was |
|---|---|---|
| `/verknuepfen` | alle | Code zum Verknüpfen |
| `/ingamezeit [spieler]` | alle (andere: Admins) | Spielzeit diese und letzte Woche, Werktage und Wochenende |
| `/online` | alle | Wer gerade auf dem Server ist |
| `/pause <tage> <grund>` | alle | Pause selbst anmelden (höchstens `pauseMaxTage`), Grund geht in den Aktivitätskanal |
| `/konto` | alle | Kontostand (offline: Stand beim letzten Ausloggen) |
| `/postfach` | Staatschef, Beamte | Ungelesene Briefe der Nation |
| `/nation <name>` | alle | Staatschef, Beamte, Bürger, Städte, Länder, Staatskasse, Kriege |
| `/kriege`, `/besetzungen` | alle | Laufende Kriege und Besetzungen |
| `/staedte [nation]` | alle | Anerkannte Städte |
| `/wahlen` | alle | Laufende Wahlen, abstimmen per Knopf |
| `/vertrag <nr>` | alle | Hinterlegten Vertrag lesen |
| `/karte` | alle | Weltkarte als Bild, nur für dich sichtbar: alle Nationen, dazu die Städte deiner Nation und die, die du entdeckt hast (Admins alle), dazu `karteLink` |
| `/wochenbericht [letzte]` | Admins | Aktivitätsbericht in den Kanal |
| `/antraege` | Admins | Offene Stadtanträge mit Knöpfen |
| `/akte <spieler>` | Admins | Beweisakte |
| `/kick`, `/ban`, `/say` | Admins | Ohne Einloggen |
| `/befehl <befehl>` | Admins | Beliebiger Serverbefehl mit Ausgabe |
| `/geld <spieler> <betrag>` | Admins | Geld geben oder abziehen, offline wird beim Einloggen gebucht |
| `/staatskasse <nation> <betrag>` | Admins | Staatskasse setzen |

Admin ist, wer die Discord-Rolle `adminRolle` hat oder dessen verknüpftes
Minecraft-Konto OP oder in `allgemein.admins` ist.

**Automatisch:** Stadtanträge kommen mit Knöpfen Annehmen/Ablehnen in den
Antragskanal. Bei einer Besetzung bekommen die verknüpften Verteidiger eine DM.
Jede Nation bekommt eine Discord-Rolle (dazu `rolleStaatschef` und `rolleBeamte`),
der Discord-Name wird zu `[Kürzel] Spielername`. Am `erinnerungTag` um
`erinnerungStunde` Uhr bekommt jeder eine DM, dem noch Spielzeit fehlt. Die
Chat-Brücke spiegelt Chat, Ein- und Ausloggen in `kanalChat` und Nachrichten von
dort ins Spiel.

## Anbindungen (alle optional)

| Mod | Wofür | Wenn sie fehlt |
|---|---|---|
| Money for Everyone | Spielerkonten für Ein- und Auszahlungen, Zoll | interne Geldbörse in den Mod-Daten |
| Waystones (Balm) | Teleport-Sperre für fremde Wegsteine | kein Wegstein-Modul |
| Open Parties and Claims | Gebietsgrenzen aus den Claims | nur interne Gebiete per `/gebiet claim` |

Gebiete: Erst werden die internen Chunks geprüft, dann die OPAC-Claims. Der
Besitzer eines OPAC-Claims wird über seine Nation zugeordnet.

## Config

Liegt pro Welt unter `world/serverconfig/crownscore-server.toml` und wird beim
ersten Start mit Kommentaren erzeugt.

**Zugangsdaten** stehen getrennt in `config/crownscore-geheim.toml` (neben den
anderen Mod-Configs, nicht in der Welt): `botToken`, die Webhook-URLs
`webhookKriegsnews`, `webhookGericht`, `webhookAktivitaet`, `webhookNews`,
`webhookAntraege`, `antragSchluessel` und für die Google-Tabelle `tabelleUrl` und `tabelleSchluessel`. Grund: Forge schickt die Server-Config
beim Einloggen an jeden Spieler, diese Datei nicht. Bis 1.9.0 standen die Werte in
der Server-Config. Ab 1.10.0 verschiebt der Server sie beim Start selbst und leert sie
dort.

Wichtig in der Server-Config:

- `weltkarte.aktiv`, `mitteX`, `mitteZ`, `bloeckeProGrad`, `chunksProTick`.
- `chat.nationVorName`, `chat.nationAnzeige` (`NAME` oder `KUERZEL`),
  `chat.nationFarbe` (z.B. `&6`).
- `krieg.spawnRadius`, `krieg.kampfErlaubt`, `krieg.blitzkriegMinuten`.
- `akte.campingMinuten`, `visum.visumSekunden`.
- `aktivitaet.wocheStunden`, `wochenendeStunden`, `berichtWochentag`.
- `darlehen.*`, `kolonie.*`, `wegstein.zoll`, `post.abfangProzent`.
- `modus.grundMinuten`, `kampfSperreSekunden`, `afkMaxStunden`,
  `afkZaehltAlsAktivitaet`, `tabliste`.
- `protokoll.aktiv`, `chat`, `befehle`, `items`, `klicks`, `rollbackProTick`,
  `maxErgebnisse`.
- `rechte.forgeHandlerSetzen`, `befehlsRechte`, `praefixAnzeigen`, `editorUrl`,
  `bytebinUrl`.
- `umhang.aktiv`, `landesflaggen`, `freigabe`, `drehung` (`RECHTS` = Mastseite
  oben, `LINKS`), `seiteUrl` (leer = `editorUrl` mit `flagge/` statt `editor/`).
- `kartenflaggen.aktiv`, `deckkraft`, `breite`.
- `stadt.radius`, `gebietChunks`, `mindestBetten`, `glockeNoetig`, `mindestAbstand`,
  `nurImEigenenGebiet`.
- `villagerkauf.aktiv`, `angebote`, `grenzen`, `unbegrenztAb`, `aufschlagProzent`,
  `erholungProzentProTag`.
- `antraege.webUrl` (Schlüssel und Webhook stehen in `crownscore-geheim.toml`).
- `eroberung.kaufen`, `kaufGrundpreis`, `kaufProChunk`, `nachbarAbstandChunks`,
  `besetzen`, `nurImKrieg`, `nurKampfkrieg`, `besatzungGrundgebuehr`,
  `besatzungProChunk`, `haltezeitMinuten`, `nurWennVerteidigerOnline`,
  `schutzNeueNationTage`, `sperreNachEroberungTage`, `stammlandGeschuetzt`,
  `gleichzeitigeBesetzungen`, `besatzungsblock`, `aufgabeRadius`,
  `angreiferKulanzSekunden`, `verteidigerKulanzMinuten`, `verteidigerrecht`,
  `verteidigerRadius`, `verteidigerHoehe`, `verteidigerKillBeendet`,
  `angreiferAmBannerSekunden`, `anreiseMinutenPro100Bloecke`, `anreiseMaxMinuten`.

Spielstand in `world/data/crownscore.dat`, Blockprotokoll in
`world/crownscore/protokoll.mv.db`, Rechte in `world/crownscore/permissions.json`,
eigene Flaggen in `world/crownscore/flaggen/`.

## Bauen

Voraussetzung: JDK 17. Dann im Projektordner:

```
./gradlew build
```

Die JAR liegt danach in `build/libs/` (die Datei ohne Zusatz, `-slim` ist ohne
eingebettete Datenbank). Die H2-Datenbank steckt per JarJar in der Mod, der Server
braucht nichts zusätzlich. Die Abhängigkeiten zum Kompilieren
(Money for Everyone, Waystones, Balm, OPAC) kommen über CurseMaven und Modrinth
und sind in `build.gradle` auf die Versionen des Modpacks gepinnt.

Befehlsliste: Alle Befehle stehen einmal in
`src/main/resources/crownscore/commands.tsv`. Daraus liest `/cccore list` im Spiel,
und daraus entstehen `docs/commandliste.html` und `docs/Befehle.pdf`. Nach einer
Änderung an Befehlen und vor jedem Release die Datei anpassen und beide neu bauen
(braucht Python 3, für die PDF zusätzlich Chrome oder Edge; `--html` baut nur die
HTML-Seite):

```
python tools/befehle_pdf.py
```

Testserver aus der IDE: `./gradlew runServer` (EULA in `run/eula.txt` bestätigen).

Selbsttest: `./gradlew selftestJar` baut `crownscore-<Version>-selftest.jar`. Zusammen
mit der Mod auf einen Testserver legen und in der Konsole `/cctest` eingeben. Zwei
Fake-Spieler spielen dann Kampf und Modi, Blockprotokoll, Rollback, Restore, Undo,
Inspektor, Befehlssichtbarkeit und Rechte durch, das Ergebnis steht als PASS/FAIL
im Log. Weitere Suiten: `/cctest eroberung`, `/cctest karte`, `/cctest flagge`,
`/cctest staedte`, `/cctest discord`, `/cctest navi` (nacheinander starten, nie
gleichzeitig). Die Testdatei gehört nicht auf den echten Server.

Client-Test der Warenbörse mit Screenshots (Testserver mit AE2, GuideME, Mekanism,
Create und dem Selbsttest): `./gradlew runClient -PboerseTest -PquickPlay=127.0.0.1:<Port>`.
Er baut mit `/cctest boersedemo` eine Ausstellung und Beispielaufträge und legt
`run/screenshots/boerse_*.png` ab (Anschlüsse, Oberfläche, Preiswahl, Handbuch, Ponder).
Flywheel und Registrate für Create holt der Client aus dem Create-Jar. Weitere Suiten:
`/cctest boerse`, `/cctest boerselager` (ME, QIO, Create mit den echten Mods).

Client-Test des Gerichts mit Screenshots: `./gradlew runClient -PboerseTest -PgerichtTest -PquickPlay=127.0.0.1:<Port>`
(baut mit `/cctest gerichtdemo` einen Gerichtssaal mit gespielter Discord-Bühne). Suite: `/cctest gericht`.

Client-Test des Crowns-Menüs: `./gradlew runClient -PboerseTest -PmenueTest -PquickPlay=127.0.0.1:<Port>`
(als Admin): prüft, dass jeder Befehl der Liste im Menü steht, Vorschläge, Ausführen mit
Antwort im Menü und Pflichtfelder, Screenshots `run/screenshots/menue_*.png`.

Client-Test des Navis auf Xaero's Karten: Testserver mit Mod, Selbsttest und OPAC
starten, den Spieler `Admin` zum OP machen, dann

```
./gradlew runClient -PkartenTest -PquickPlay=127.0.0.1:<Port>
```

Der Client lädt Xaero's World Map, Minimap, xaerolib und OPAC dazu (xaerolib vorher aus
dem Jar der World Map nach `build/kartentest-libs/` holen), setzt das Ziel über das
Rechtsklick-Menü der World Map, prüft Neuberechnung, Ankunft und `/navi stopp` und
legt Screenshots in `run/screenshots/` ab.

## Installation auf dem Server

JAR in den `mods`-Ordner des Servers legen, neu starten, Config anpassen, dann
Nationen anlegen:

```
/nation anlegen Frankreich FRA
/nation staatschef FRA <Spieler>
```

Spieler treten mit `/nation beitreten FRA` bei, der Staatschef bestätigt.

## Lizenz

Crowns Core steht ab Version 1.5.3 unter der **GNU Lesser General Public License, Version 3** (LGPL-3.0-only),
siehe `COPYING.LESSER` und `COPYING` (GPL-3.0, auf der die LGPL aufbaut). Frühere Versionen bis einschließlich 1.5.2
wurden als „All Rights Reserved“ veröffentlicht.

Enthaltene Fremdteile behalten ihre eigenen Lizenzen: H2 Database (MPL 2.0 / EPL 1.0, im Jar eingebettet),
LuckPermsWeb im Ordner `editor/` (MIT), skinview3d in `editor/flagge/vendor/` (MIT), Landesflaggen von flagcdn.com und
Ländergrenzen von Natural Earth (gemeinfrei).
