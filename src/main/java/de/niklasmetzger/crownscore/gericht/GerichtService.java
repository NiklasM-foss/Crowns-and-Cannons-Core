package de.niklasmetzger.crownscore.gericht;

import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.Names;
import de.niklasmetzger.crownscore.util.Perms;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gericht: Ein Richter eroeffnet im Spiel eine Verhandlung, im Discord laeuft dazu der Buehnenkanal des Gerichts.
 * Am Richterpult (oder per Befehl) gibt der Richter Leuten das Wort, der Bot holt sie im Discord auf die Buehne
 * (Sprecher) oder schickt sie zurueck ins Publikum. Wer reden will, meldet sich am Rednerpult, im Discord per Hand
 * heben. IGN und Discord-Name kommen aus der Verknuepfung (/discord verknuepfen).
 *
 * Alles hier laeuft auf dem Server-Thread, Ereignisse vom Bot kommen ueber server.execute herein.
 */
public final class GerichtService {
    /** Verbindung zum Buehnenkanal (im Spiel der Discord-Bot, im Selbsttest ein Mitschreiber). */
    public interface Buehne {
        /** Bot laeuft und ein Buehnenkanal ist eingestellt. */
        boolean bereit();

        void starten(String thema);

        void beenden();

        void sprecher(String discordId, boolean darf);

        /** Meldung in den Gerichtskanal (Text). */
        void melden(String text);
    }

    /** Jemand im Buehnenkanal. */
    public static final class Teilnehmer {
        public String name;
        public boolean sprecher, hand;

        Teilnehmer(String name) {
            this.name = name;
        }
    }

    public static Buehne buehne = de.niklasmetzger.crownscore.discord.DiscordBot.gerichtsBuehne();

    static final Map<String, Teilnehmer> BUEHNE = new LinkedHashMap<>();
    static final Set<UUID> MELDUNGEN = new LinkedHashSet<>();
    /** Richter, die die Oberflaeche geoeffnet haben und Aenderungen live bekommen. */
    static final Set<UUID> ZUSCHAUER = new LinkedHashSet<>();
    static boolean offen;
    static String titel = "";
    static UUID vorsitz;
    /** Fall der laufenden Verhandlung, 0 = freie Verhandlung ohne Klage. */
    static int aktFall;

    private GerichtService() {}

    /** Fuer den Selbsttest und beim Serverstart. */
    public static void zuruecksetzen() {
        BUEHNE.clear();
        MELDUNGEN.clear();
        ZUSCHAUER.clear();
        offen = false;
        titel = "";
        vorsitz = null;
        aktFall = 0;
    }

    /** Die Geschworenen eines Falls haben abgestimmt (von der Wahl gerufen). */
    public static void geschworeneFertig(MinecraftServer server, de.niklasmetzger.crownscore.data.Election e) {
        GerichtFaelle.fertig(server, e);
    }

    public static boolean offen() {
        return offen;
    }

    public static Map<String, Teilnehmer> buehnenTeilnehmer() {
        return BUEHNE;
    }

    public static Set<UUID> meldungen() {
        return MELDUNGEN;
    }

    public static boolean richter(ServerPlayer p) {
        return Perms.isAdmin(p) || GerichtData.get(p.server).richter.contains(p.getUUID());
    }

    // ---------------------------------------------------------------- Discord-Ereignisse

    /** Jemand ist im Buehnenkanal (neu oder geaendert). name null = bisherigen behalten. */
    public static void buehne(MinecraftServer server, String id, String name, boolean sprecher, boolean hand) {
        Teilnehmer t = BUEHNE.computeIfAbsent(id, k -> new Teilnehmer(name == null ? "?" : name));
        if (name != null && !name.isBlank()) t.name = name;
        t.sprecher = sprecher;
        t.hand = hand;
        aktualisieren(server);
    }

    /** Discord-Name nachgereicht (nach dem Verbinden). */
    public static void buehneName(MinecraftServer server, String id, String name) {
        Teilnehmer t = BUEHNE.get(id);
        if (t != null) {
            t.name = name;
            aktualisieren(server);
        }
    }

    public static void buehneVerlassen(MinecraftServer server, String id) {
        if (BUEHNE.remove(id) != null) aktualisieren(server);
    }

    public static void buehneLeeren(MinecraftServer server) {
        BUEHNE.clear();
        aktualisieren(server);
    }

    // ---------------------------------------------------------------- Verknuepfung

    static String discordVon(MinecraftServer server, UUID id) {
        for (Map.Entry<String, UUID> e : CrownsData.get(server).discord.entrySet()) {
            if (e.getValue().equals(id)) return e.getKey();
        }
        return null;
    }

    static UUID spielerVon(MinecraftServer server, String discordId) {
        return CrownsData.get(server).discord.get(discordId);
    }

    // ---------------------------------------------------------------- Verhandlung

    public static String eroeffnen(ServerPlayer p, String t) {
        if (!richter(p)) return "§cNur Richter können eine Verhandlung eröffnen.";
        if (offen) return "§cEs läuft schon die Verhandlung „" + titel + "“. Erst schließen.";
        String thema = t == null || t.isBlank() ? "Verhandlung" : t.trim();
        if (thema.length() > 100) thema = thema.substring(0, 100);
        offen = true;
        titel = thema;
        vorsitz = p.getUUID();
        MELDUNGEN.clear();
        buehne.starten(thema);
        String eigen = discordVon(p.server, p.getUUID());
        if (eigen != null && BUEHNE.containsKey(eigen)) {
            buehne.sprecher(eigen, true);
            BUEHNE.get(eigen).sprecher = true;
        }
        String name = p.getGameProfile().getName();
        Msg.broadcast(p.server, "§6Gericht: §fDie Verhandlung „" + thema + "“ ist eröffnet, Vorsitz " + name + "."
                + (buehne.bereit() ? " Zuhören auf der Gerichts-Bühne im Discord." : "") + " Zu Wort melden: Rednerpult oder §e/gericht melden§f.");
        buehne.melden("**Gericht:** Die Verhandlung „" + thema + "“ ist eröffnet, Vorsitz " + name + ". Zu Wort melden: Hand heben auf der Bühne oder am Rednerpult im Spiel.");
        CrownsCore.LOGGER.info("Gericht: {} eröffnet „{}“", name, thema);
        aktFall = 0;
        de.niklasmetzger.crownscore.zeitung.ZeitungFotos.anfordern(p, "Gericht: Verhandlung „" + thema + "“ eröffnet");
        aktualisieren(p.server);
        return "§aVerhandlung „" + thema + "“ eröffnet.";
    }

    public static String schliessen(ServerPlayer p) {
        if (!richter(p)) return "§cNur Richter können eine Verhandlung schließen.";
        if (!offen) return "§cGerade läuft keine Verhandlung.";
        String alt = titel;
        buehne.beenden();
        for (Teilnehmer t : BUEHNE.values()) t.sprecher = false;
        offen = false;
        titel = "";
        vorsitz = null;
        MELDUNGEN.clear();
        GerichtData.Fall f = aktFall == 0 ? null : GerichtData.get(p.server).fall(aktFall);
        if (f != null && f.status == GerichtData.Status.VERHANDLUNG) {
            f.status = GerichtData.Status.OFFEN; // ohne Urteil vertagt
            GerichtData.get(p.server).setDirty();
        }
        aktFall = 0;
        Msg.broadcast(p.server, "§6Gericht: §fDie Verhandlung „" + alt + "“ ist geschlossen.");
        buehne.melden("**Gericht:** Die Verhandlung „" + alt + "“ ist geschlossen.");
        CrownsCore.LOGGER.info("Gericht: {} schließt „{}“", p.getGameProfile().getName(), alt);
        aktualisieren(p.server);
        return "§aVerhandlung geschlossen.";
    }

    /** Wort geben oder entziehen. schluessel "d:<Discord-ID>" oder "p:<UUID>". */
    public static String wort(ServerPlayer p, String schluessel, boolean geben) {
        if (!richter(p)) return "§cNur Richter vergeben das Wort.";
        if (geben && !offen) return "§cErst eine Verhandlung eröffnen.";
        MinecraftServer server = p.server;
        String id;
        UUID spieler;
        if (schluessel.startsWith("d:")) {
            id = schluessel.substring(2);
            spieler = spielerVon(server, id);
        } else if (schluessel.startsWith("p:")) {
            try {
                spieler = UUID.fromString(schluessel.substring(2));
            } catch (IllegalArgumentException e) {
                return "§cUnbekannter Teilnehmer.";
            }
            id = discordVon(server, spieler);
            if (id == null) {
                if (!geben) MELDUNGEN.remove(spieler);
                aktualisieren(server);
                return "§c" + Names.of(server, spieler) + " ist nicht mit Discord verknüpft (/discord verknuepfen) und kann deshalb nicht auf die Bühne.";
            }
        } else {
            return "§cUnbekannter Teilnehmer.";
        }
        Teilnehmer t = BUEHNE.get(id);
        String name = spieler != null ? Names.of(server, spieler) : t != null ? t.name : "?";
        if (t == null) return "§c" + name + " ist nicht auf der Gerichts-Bühne im Discord.";
        buehne.sprecher(id, geben);
        t.sprecher = geben;
        t.hand = false;
        if (spieler != null) MELDUNGEN.remove(spieler);
        ServerPlayer ziel = spieler == null ? null : server.getPlayerList().getPlayer(spieler);
        if (ziel != null) Msg.player(ziel, geben ? "§6Gericht: §aDu hast das Wort." : "§6Gericht: §7Dir wurde das Wort entzogen.");
        aktualisieren(server);
        return geben ? "§a" + name + " hat das Wort." : "§a" + name + " ist wieder im Publikum.";
    }

    /** Allen ausser dem Vorsitz das Wort entziehen. */
    public static String alleEntziehen(ServerPlayer p) {
        if (!richter(p)) return "§cNur Richter vergeben das Wort.";
        String eigen = discordVon(p.server, p.getUUID());
        int n = 0;
        for (Map.Entry<String, Teilnehmer> e : BUEHNE.entrySet()) {
            if (e.getValue().sprecher && !e.getKey().equals(eigen)) {
                buehne.sprecher(e.getKey(), false);
                e.getValue().sprecher = false;
                n++;
            }
        }
        aktualisieren(p.server);
        return "§a" + n + (n == 1 ? " Sprecher" : " Sprechern") + " das Wort entzogen.";
    }

    /** Wortmeldung im Spiel ablehnen (verschwindet aus der Liste). */
    public static String ablehnen(ServerPlayer p, String schluessel) {
        if (!richter(p)) return "§cNur Richter vergeben das Wort.";
        UUID u = null;
        if (schluessel.startsWith("p:")) {
            try {
                u = UUID.fromString(schluessel.substring(2));
            } catch (IllegalArgumentException ignored) {
            }
        } else if (schluessel.startsWith("d:")) {
            u = spielerVon(p.server, schluessel.substring(2));
            Teilnehmer t = BUEHNE.get(schluessel.substring(2));
            if (t != null) t.hand = false;
        }
        if (u != null) MELDUNGEN.remove(u);
        aktualisieren(p.server);
        return "§aWortmeldung entfernt.";
    }

    /** Am Rednerpult oder per /gericht melden. */
    public static String melden(ServerPlayer p) {
        if (!offen) return "§cGerade tagt kein Gericht.";
        String id = discordVon(p.server, p.getUUID());
        Teilnehmer t = id == null ? null : BUEHNE.get(id);
        if (t != null && t.sprecher) return "§7Du hast schon das Wort.";
        if (!MELDUNGEN.add(p.getUUID())) return "§7Du hast dich schon gemeldet. Schleichen + Rechtsklick am Rednerpult zieht die Meldung zurück.";
        String name = p.getGameProfile().getName();
        for (ServerPlayer r : p.server.getPlayerList().getPlayers()) {
            if (!richter(r) || r == p) continue;
            MutableComponent c = Component.literal(Msg.PREFIX + "§6Gericht: §f" + name + " meldet sich zu Wort. ");
            c.append(Component.literal("[Wort geben]").setStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/gericht wort " + name))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Holt " + name + " im Discord auf die Bühne")))));
            r.sendSystemMessage(c);
        }
        aktualisieren(p.server);
        String hinweis = id == null ? " Du bist nicht mit Discord verknüpft, so kann dich der Richter nicht auf die Bühne holen (/discord verknuepfen)."
                : t == null ? " Geh im Discord auf die Gerichts-Bühne, damit du sprechen kannst." : "";
        return "§aDu hast dich zu Wort gemeldet." + hinweis;
    }

    /** Wortmeldung zurueckziehen oder das Wort abgeben. */
    public static String zurueckziehen(ServerPlayer p) {
        if (MELDUNGEN.remove(p.getUUID())) {
            aktualisieren(p.server);
            return "§aWortmeldung zurückgezogen.";
        }
        String id = discordVon(p.server, p.getUUID());
        Teilnehmer t = id == null ? null : BUEHNE.get(id);
        if (t != null && t.sprecher) {
            buehne.sprecher(id, false);
            t.sprecher = false;
            aktualisieren(p.server);
            return "§aDu hast das Wort abgegeben.";
        }
        return "§7Du hast dich nicht gemeldet.";
    }

    // ---------------------------------------------------------------- Oberflaeche

    public static List<GerichtNetz.Eintrag> eintraege(MinecraftServer server) {
        List<GerichtNetz.Eintrag> sprecher = new ArrayList<>(), meldung = new ArrayList<>(), rest = new ArrayList<>();
        Set<UUID> gezeigt = new LinkedHashSet<>();
        for (Map.Entry<String, Teilnehmer> e : BUEHNE.entrySet()) {
            UUID u = spielerVon(server, e.getKey());
            if (u != null) gezeigt.add(u);
            Teilnehmer t = e.getValue();
            boolean m = t.hand || (u != null && MELDUNGEN.contains(u));
            GerichtNetz.Eintrag x = new GerichtNetz.Eintrag("d:" + e.getKey(), u == null ? "" : Names.of(server, u), t.name, t.sprecher, m);
            (t.sprecher ? sprecher : m ? meldung : rest).add(x);
        }
        for (UUID u : MELDUNGEN) {
            if (!gezeigt.contains(u)) meldung.add(new GerichtNetz.Eintrag("p:" + u, Names.of(server, u), "", false, true));
        }
        sprecher.addAll(meldung);
        sprecher.addAll(rest);
        return sprecher;
    }

    static GerichtNetz.Stand stand(ServerPlayer p, boolean oeffnen, String meldung) {
        GerichtData d = GerichtData.get(p.server);
        List<GerichtNetz.FallInfo> faelle = new ArrayList<>();
        List<GerichtData.Fall> l = new ArrayList<>(d.faelle);
        java.util.Collections.reverse(l);
        for (GerichtData.Fall f : l) {
            boolean erledigt = f.status == GerichtData.Status.ENTSCHIEDEN || f.status == GerichtData.Status.ABGEWIESEN;
            // Erledigte nur die letzten Tage
            if (erledigt && f.entschieden < de.niklasmetzger.crownscore.util.TimeUtil.now() - 7L * 24 * 3_600_000) continue;
            if (faelle.size() >= 60) break;
            faelle.add(new GerichtNetz.FallInfo(f.id, f.klaegerName, f.beklagterName, f.grund, f.status.name(), f.urteil.replace("\n", "; ")));
        }
        GerichtData.Fall akt = aktFall == 0 ? null : d.fall(aktFall);
        boolean abstimmung = akt != null && akt.wahl != 0 && GerichtFaelle.laeuft(p.server, akt);
        return new GerichtNetz.Stand(oeffnen, offen, titel, vorsitz == null ? "" : Names.of(p.server, vorsitz), richter(p), buehne.bereit(),
                eintraege(p.server), meldung == null ? "" : meldung, faelle, akt == null ? 0 : akt.id,
                akt == null ? "" : GerichtFaelle.namen(p.server, akt), d.pool.size(), abstimmung, akt == null ? "" : akt.geschworenenErgebnis,
                !d.gefaengnis.isEmpty());
    }

    static void senden(ServerPlayer p, boolean oeffnen, String meldung) {
        if (!CcNetwork.present(p)) {
            if (meldung != null && !meldung.isEmpty()) Msg.player(p, meldung);
            return;
        }
        if (oeffnen) ZUSCHAUER.add(p.getUUID());
        CcNetwork.send(p, stand(p, oeffnen, meldung));
    }

    /** Neuer Stand an alle Richter mit offener Oberflaeche. */
    static void aktualisieren(MinecraftServer server) {
        ZUSCHAUER.removeIf(u -> {
            ServerPlayer r = server.getPlayerList().getPlayer(u);
            if (r == null || !richter(r)) return true;
            if (CcNetwork.present(r)) CcNetwork.send(r, stand(r, false, ""));
            return false;
        });
    }

    /** Richterpult oder /gericht pult: Richter bekommen die Oberflaeche, alle anderen den Stand im Chat. */
    public static void pult(ServerPlayer p) {
        if (richter(p) && CcNetwork.present(p)) {
            senden(p, true, "");
            return;
        }
        if (richter(p)) Msg.player(p, "§cFür das Richterpult brauchst du Crowns Core im Spiel (Modpack). Befehle: /gericht");
        for (String z : statusZeilen(p.server)) Msg.player(p, z);
    }

    public static List<String> statusZeilen(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        if (!offen) {
            out.add("§6Gericht: §7Gerade tagt kein Gericht.");
            return out;
        }
        out.add("§6Gericht: §fVerhandlung „" + titel + "“, Vorsitz " + (vorsitz == null ? "?" : Names.of(server, vorsitz)));
        List<String> sprecher = new ArrayList<>(), meldung = new ArrayList<>();
        for (GerichtNetz.Eintrag e : eintraege(server)) {
            String n = e.ign().isEmpty() ? e.discord() : e.ign();
            if (e.sprecher()) sprecher.add(n);
            else if (e.meldung()) meldung.add(n);
        }
        out.add(" §7Hat das Wort: §f" + (sprecher.isEmpty() ? "niemand" : String.join(", ", sprecher)));
        out.add(" §7Wortmeldungen: §f" + (meldung.isEmpty() ? "keine" : String.join(", ", meldung)));
        return out;
    }

    private static int zahl(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Handlung aus der Oberflaeche. */
    public static void aktion(ServerPlayer p, GerichtNetz.Aktion a) {
        if (!richter(p)) {
            senden(p, false, "§cNur Richter können das Gericht leiten.");
            return;
        }
        String m = switch (a.art()) {
            case GerichtNetz.Aktion.EROEFFNEN -> eroeffnen(p, a.text());
            case GerichtNetz.Aktion.SCHLIESSEN -> schliessen(p);
            case GerichtNetz.Aktion.WORT -> wort(p, a.text(), true);
            case GerichtNetz.Aktion.ENTZIEHEN -> wort(p, a.text(), false);
            case GerichtNetz.Aktion.ALLE_ENTZIEHEN -> alleEntziehen(p);
            case GerichtNetz.Aktion.ABLEHNEN -> ablehnen(p, a.text());
            case GerichtNetz.Aktion.VERHANDELN -> GerichtFaelle.verhandeln(p, zahl(a.text()));
            case GerichtNetz.Aktion.ABWEISEN -> GerichtFaelle.abweisen(p, zahl(a.text()), "");
            case GerichtNetz.Aktion.AUSLOSEN -> GerichtFaelle.auslosen(p, zahl(a.text()));
            case GerichtNetz.Aktion.ERNENNEN, GerichtNetz.Aktion.ENTLASSEN -> {
                var u = de.niklasmetzger.crownscore.util.Names.lookup(p.server, a.text().trim());
                yield u.isEmpty() ? "§cKeinen Spieler „" + a.text().trim() + "“ gefunden."
                        : GerichtFaelle.ernennen(p, u.get(), a.art() == GerichtNetz.Aktion.ERNENNEN);
            }
            case GerichtNetz.Aktion.ABSTIMMEN -> GerichtFaelle.abstimmen(p, zahl(a.text()));
            case GerichtNetz.Aktion.AUSZAEHLEN -> GerichtFaelle.auszaehlen(p);
            case GerichtNetz.Aktion.URTEIL -> {
                String[] t = a.text().split("\\|", 4);
                GerichtFaelle.Strafe s;
                try {
                    s = GerichtFaelle.Strafe.valueOf(t[0]);
                } catch (IllegalArgumentException e) {
                    yield "§cUnbekannte Strafe.";
                }
                double wert;
                try {
                    wert = t.length > 1 && !t[1].isBlank() ? Double.parseDouble(t[1].replace(',', '.')) : 0;
                } catch (NumberFormatException e) {
                    yield "§cDer Wert ist keine Zahl.";
                }
                yield GerichtFaelle.urteil(p, s, wert, t.length > 2 && "1".equals(t[2]), t.length > 3 ? t[3] : "");
            }
            default -> "";
        };
        senden(p, false, m);
    }
}
