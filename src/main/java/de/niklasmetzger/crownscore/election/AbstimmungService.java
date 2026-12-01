package de.niklasmetzger.crownscore.election;

import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Election;
import de.niklasmetzger.crownscore.data.Nation;
import de.niklasmetzger.crownscore.discord.DiscordBot;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gemeinsame Stimmabgabe fuer alle Wahlen und Abstimmungen: Wahlen in einer Nation, Abstimmungen im Parlament und die
 * Geschworenen eines Gerichtsfalls. Abgestimmt wird im Stimmzettel (Oberflaeche), per Befehl, per Knopf im Discord
 * oder in der Discord-Umfrage. Gezaehlt wird nur, wer stimmberechtigt ist; die Umfrage im Discord zeigt zwar alle
 * Stimmen, das Ergebnis kommt aber vom Server.
 */
public final class AbstimmungService {
    /** Stimmrecht: schluessel = unter dem die Stimme zaehlt (Spieler-UUID oder Nation im Parlament), sonst fehler. */
    record Recht(String schluessel, String fehler) {}

    private static final Set<UUID> ZUSCHAUER = new LinkedHashSet<>();
    /** Discord-Nutzer, die schon einmal Bescheid bekommen haben, dass ihre Stimme nicht zaehlt (je Wahl). */
    private static final Set<String> GEWARNT = new HashSet<>();

    private AbstimmungService() {}

    public static String wo(CrownsData d, Election e) {
        if (e.fall > 0) return "Gericht, Fall " + e.fall;
        return e.parlament ? "Parlament" : d.anzeige(e.nation);
    }

    public static Election finden(CrownsData d, int id) {
        for (Election e : d.elections) if (e.id == id) return e;
        return null;
    }

    static Recht recht(CrownsData d, Election e, UUID u) {
        if (e.beendet) return new Recht(null, "Diese Abstimmung ist vorbei.");
        if (e.fall > 0 || !e.waehler.isEmpty()) {
            return e.waehler.contains(u.toString()) ? new Recht(u.toString(), null) : new Recht(null, "Hier stimmen nur die Geschworenen ab.");
        }
        Nation n = d.nationOf(u);
        if (n == null) return new Recht(null, "Du gehörst zu keiner Nation.");
        if (e.parlament) {
            return n.isBeamter(u) ? new Recht(n.key(), null) : new Recht(null, "Im Parlament stimmen Staatschef und Beamte für ihre Nation.");
        }
        if (!e.nation.equals(n.key())) return new Recht(null, "Das ist nicht die Wahl deiner Nation.");
        if ("PARLAMENT".equals(n.wahlmodus) && !n.isBeamter(u)) {
            return new Recht(null, n.name + " wählt über das Parlament. Nur Beamte und der Staatschef stimmen ab.");
        }
        return new Recht(u.toString(), null);
    }

    /** Darf der Spieler hier abstimmen? */
    public static boolean darf(CrownsData d, Election e, UUID u) {
        return recht(d, e, u).fehler() == null;
    }

    /**
     * Stimme abgeben oder aendern. discordId = kam aus der Discord-Umfrage, sonst null. Gibt die Meldung zurueck
     * (Fehler beginnen mit §c).
     */
    public static String stimmen(MinecraftServer server, UUID u, Election e, String option, String discordId) {
        CrownsData d = CrownsData.get(server);
        Recht r = recht(d, e, u);
        if (r.fehler() != null) return "§c" + r.fehler();
        String opt = null;
        for (String o : e.optionen) if (o.equalsIgnoreCase(option.trim())) opt = o;
        if (opt == null) return "§cKeine Option \"" + option + "\". Zur Wahl stehen: " + String.join(", ", e.optionen);
        boolean geaendert = e.stimmen.containsKey(r.schluessel());
        boolean gleich = opt.equals(e.stimmen.get(r.schluessel()));
        e.stimmen.put(r.schluessel(), opt);
        if (discordId != null) e.dcStimmen.put(discordId, opt);
        else {
            // Im Spiel neu gestimmt: eine fruehere Discord-Stimme desselben Kontos gilt nicht mehr als eigene Quelle
            for (Map.Entry<String, UUID> x : d.discord.entrySet()) if (x.getValue().equals(u)) e.dcStimmen.remove(x.getKey());
        }
        d.setDirty();
        Nation n = d.nationOf(u);
        if (e.parlament && n != null && !gleich) Msg.broadcast(server, n.name + " stimmt im Parlament mit " + opt + ".");
        aktualisieren(server);
        return "§a" + (geaendert ? "Stimme geändert: " : "Stimme abgegeben: ") + opt + (e.parlament && n != null ? " (für " + n.name + ")" : "");
    }

    /** Stimme aus der Discord-Umfrage (dazu = gewaehlt, sonst zurueckgenommen). Auf dem Server-Thread. */
    public static void discordStimme(MinecraftServer server, String nutzer, String nachricht, int antwort, boolean dazu) {
        CrownsData d = CrownsData.get(server);
        Election e = null;
        for (Election x : d.elections) if (!x.dcNachricht.isEmpty() && x.dcNachricht.equals(nachricht)) e = x;
        if (e == null || e.beendet || antwort < 1 || antwort > e.optionen.size()) return;
        String option = e.optionen.get(antwort - 1);
        UUID u = d.discord.get(nutzer);
        if (!dazu) {
            if (!option.equals(e.dcStimmen.get(nutzer))) return;
            e.dcStimmen.remove(nutzer);
            if (u != null) {
                Recht r = recht(d, e, u);
                if (r.fehler() == null && option.equals(e.stimmen.get(r.schluessel()))) e.stimmen.remove(r.schluessel());
            }
            d.setDirty();
            aktualisieren(server);
            return;
        }
        if (u == null) {
            warnen(e, nutzer, "Deine Stimme in „" + e.titel + "“ zählt nicht, weil dein Discord-Konto nicht mit Minecraft verknüpft ist (/verknuepfen).");
            return;
        }
        String m = stimmen(server, u, e, option, nutzer);
        if (m.startsWith("§c")) warnen(e, nutzer, "Deine Stimme in „" + e.titel + "“ zählt nicht: " + m.substring(2));
    }

    private static void warnen(Election e, String nutzer, String text) {
        if (GEWARNT.add(e.id + ":" + nutzer)) DiscordBot.dm(nutzer, text);
    }

    // ---------------------------------------------------------------- Beginn und Ende

    /** Neue Wahl oder Abstimmung: Stimmberechtigte im Spiel benachrichtigen, Umfrage im Discord. */
    public static void gestartet(MinecraftServer server, Election e) {
        CrownsData d = CrownsData.get(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (darf(d, e, p.getUUID())) p.sendSystemMessage(aufruf(d, e));
        }
        if (e.fall > 0) {
            for (String w : e.waehler) {
                try {
                    de.niklasmetzger.crownscore.handel.Postfach.an(server, UUID.fromString(w), "Geschworene: Fall " + e.fall,
                            "Stimme bis " + TimeUtil.fmt(e.ende) + " ab: " + e.titel, "/stimmzettel");
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        String hinweis = e.fall > 0 ? "Es zählen nur die Stimmen der Geschworenen."
                : e.parlament ? "Es zählt eine Stimme je Nation (Staatschef oder Beamte, verknüpftes Konto)."
                : "Es zählen nur Stimmen von verknüpften Bürgern der Nation.";
        DiscordBot.umfrage(server, e.id, wo(d, e) + ": " + e.titel, e.optionen, (int) Math.max(1, Math.min(768, (e.ende - e.start + 3_599_999) / 3_600_000)),
                ":ballot_box: **" + wo(d, e) + ": " + e.titel + "**\nEnde " + TimeUtil.fmt(e.ende) + ". " + hinweis
                        + " Im Spiel geht es mit /stimmzettel.");
        aktualisieren(server);
    }

    /** Chatzeile mit Knopf je Option. */
    static MutableComponent aufruf(CrownsData d, Election e) {
        MutableComponent c = Component.literal(Msg.PREFIX + "§6" + wo(d, e) + ": §f" + e.titel + " §7(bis " + TimeUtil.fmt(e.ende) + ") ");
        for (String o : e.optionen) {
            c.append(Component.literal("[" + o + "]").setStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/stimmzettel " + e.id + " " + o))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Für " + o + " stimmen")))));
            c.append(" ");
        }
        c.append(Component.literal("[Stimmzettel]").setStyle(Style.EMPTY.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/stimmzettel"))));
        return c;
    }

    /** Wahl vorbei (ausgezaehlt oder abgebrochen): Umfrage im Discord schliessen, Oberflaechen aktualisieren. */
    public static void beendet(MinecraftServer server, Election e) {
        if (!e.dcNachricht.isEmpty()) DiscordBot.umfrageBeenden(e.dcKanal, e.dcNachricht);
        GEWARNT.removeIf(k -> k.startsWith(e.id + ":"));
        aktualisieren(server);
    }

    // ---------------------------------------------------------------- Stimmzettel

    /** Sieht der Spieler diese Wahl im Stimmzettel? */
    static boolean sichtbar(CrownsData d, Election e, ServerPlayer p) {
        UUID u = p.getUUID();
        if (e.fall > 0) return e.waehler.contains(u.toString()) || de.niklasmetzger.crownscore.gericht.GerichtService.richter(p);
        if (e.parlament) return true;
        Nation n = d.nationOf(u);
        return n != null && n.key().equals(e.nation);
    }

    static List<AbstimmungNetz.Eintrag> eintraege(ServerPlayer p) {
        CrownsData d = CrownsData.get(p.server);
        long jetzt = TimeUtil.now();
        List<AbstimmungNetz.Eintrag> offen = new ArrayList<>(), vorbei = new ArrayList<>();
        for (Election e : d.elections) {
            if (!sichtbar(d, e, p)) continue;
            if (e.beendet && e.ende < jetzt - 3 * 24 * 3_600_000L) continue;
            Recht r = recht(d, e, p.getUUID());
            List<Integer> zahlen = new ArrayList<>();
            if (!(e.fall > 0 && !e.beendet)) for (int z : e.auszaehlung().values()) zahlen.add(z);
            String eigen = "";
            if (r.schluessel() != null) eigen = e.stimmen.getOrDefault(r.schluessel(), "");
            else if (e.stimmen.containsKey(p.getUUID().toString())) eigen = e.stimmen.get(p.getUUID().toString());
            AbstimmungNetz.Eintrag x = new AbstimmungNetz.Eintrag(e.id, e.titel, wo(d, e), e.ende - jetzt, List.copyOf(e.optionen), zahlen, eigen,
                    r.fehler() == null, r.fehler() == null ? "" : r.fehler(), e.beendet, e.ergebnis, !e.dcNachricht.isEmpty());
            (e.beendet ? vorbei : offen).add(x);
        }
        vorbei.sort((a, b) -> Integer.compare(b.id(), a.id()));
        offen.addAll(vorbei.size() > 10 ? vorbei.subList(0, 10) : vorbei);
        return offen;
    }

    /** /stimmzettel: Oberflaeche oder ohne Mod die Liste im Chat. */
    public static void oeffnen(ServerPlayer p) {
        if (CcNetwork.present(p)) {
            ZUSCHAUER.add(p.getUUID());
            CcNetwork.send(p, new AbstimmungNetz.Stand(true, eintraege(p), ""));
            return;
        }
        CrownsData d = CrownsData.get(p.server);
        int n = 0;
        for (Election e : d.elections) {
            if (e.beendet || !darf(d, e, p.getUUID())) continue;
            p.sendSystemMessage(aufruf(d, e));
            n++;
        }
        if (n == 0) Msg.player(p, "§7Gerade gibt es nichts, wo du abstimmen kannst.");
    }

    public static void aktion(ServerPlayer p, AbstimmungNetz.Aktion a) {
        if (a.id() == 0 && a.option().isEmpty()) {
            ZUSCHAUER.add(p.getUUID());
            CcNetwork.send(p, new AbstimmungNetz.Stand(false, eintraege(p), ""));
            return;
        }
        if (a.id() < 0) {
            ZUSCHAUER.remove(p.getUUID());
            return;
        }
        Election e = finden(CrownsData.get(p.server), a.id());
        String m = e == null ? "§cDiese Abstimmung gibt es nicht." : stimmen(p.server, p.getUUID(), e, a.option(), null);
        CcNetwork.send(p, new AbstimmungNetz.Stand(false, eintraege(p), m));
    }

    /** Neuer Stand an alle mit offenem Stimmzettel. */
    public static void aktualisieren(MinecraftServer server) {
        ZUSCHAUER.removeIf(u -> {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p == null || !CcNetwork.present(p)) return true;
            CcNetwork.send(p, new AbstimmungNetz.Stand(false, eintraege(p), ""));
            return false;
        });
    }
}
