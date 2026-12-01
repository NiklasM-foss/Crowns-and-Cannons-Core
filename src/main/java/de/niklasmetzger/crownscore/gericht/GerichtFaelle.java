package de.niklasmetzger.crownscore.gericht;

import com.mojang.authlib.GameProfile;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Election;
import de.niklasmetzger.crownscore.discord.DiscordWebhook;
import de.niklasmetzger.crownscore.economy.Economy;
import de.niklasmetzger.crownscore.election.AbstimmungService;
import de.niklasmetzger.crownscore.handel.Postfach;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.Names;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Klagen, Geschworene und Urteile. Wer klagt, legt einen Fall an; ein Richter verhandelt ihn (das eroeffnet die
 * Verhandlung mit Discord-Buehne), lost Geschworene aus dem Pool der Freiwilligen aus oder ernennt sie, laesst sie
 * abstimmen (Stimmzettel und Discord-Umfrage) und spricht das Urteil: Freispruch, Geldstrafe (an den Klaeger oder den
 * Staat), Haft im Gefaengnis oder befristeter Bann.
 */
public final class GerichtFaelle {
    private GerichtFaelle() {}

    static GerichtData d(MinecraftServer s) {
        return GerichtData.get(s);
    }

    // ---------------------------------------------------------------- Klage

    public static String klage(ServerPlayer p, GameProfile gegen, String grund) {
        if (gegen.getId().equals(p.getUUID())) return "§cDu kannst nicht gegen dich selbst klagen.";
        String g = grund == null ? "" : grund.trim();
        if (g.length() < 5) return "§cBitte einen Grund angeben (mindestens ein paar Worte).";
        if (g.length() > 300) g = g.substring(0, 300);
        GerichtData d = d(p.server);
        long offene = d.faelle.stream().filter(f -> p.getUUID().equals(f.klaeger) && f.status == GerichtData.Status.OFFEN).count();
        if (offene >= 5) return "§cDu hast schon " + offene + " offene Klagen.";
        GerichtData.Fall f = new GerichtData.Fall();
        f.id = d.naechsterFall++;
        f.klaeger = p.getUUID();
        f.klaegerName = p.getGameProfile().getName();
        f.beklagter = gegen.getId();
        f.beklagterName = gegen.getName();
        f.grund = g;
        f.erstellt = TimeUtil.now();
        d.faelle.add(f);
        d.setDirty();
        for (ServerPlayer r : p.server.getPlayerList().getPlayers()) {
            if (GerichtService.richter(r) && r != p) Msg.player(r, "§6Gericht: §fNeue Klage, " + f.kurz() + ": " + g + " §7(/gericht faelle)");
        }
        for (UUID r : d.richter) Postfach.an(p.server, r, "Neue Klage: Fall " + f.id, f.klaegerName + " gegen " + f.beklagterName + ": " + g, "/gericht pult");
        Postfach.an(p.server, f.beklagter, "Klage gegen dich: Fall " + f.id, f.klaegerName + " klagt: " + g + ". Ein Richter setzt die Verhandlung an.", "/gericht faelle");
        DiscordWebhook.gericht(":scales: **Klage, Fall " + f.id + "**: " + f.klaegerName + " gegen " + f.beklagterName + "\nGrund: " + g);
        CrownsCore.LOGGER.info("Gericht: Klage {} von {} gegen {}", f.id, f.klaegerName, f.beklagterName);
        GerichtService.aktualisieren(p.server);
        return "§aKlage eingereicht (Fall " + f.id + "). Ein Richter setzt die Verhandlung an.";
    }

    public static List<String> liste(MinecraftServer server, boolean alle) {
        List<String> out = new ArrayList<>();
        List<GerichtData.Fall> l = new ArrayList<>(d(server).faelle);
        Collections.reverse(l);
        int n = 0;
        for (GerichtData.Fall f : l) {
            boolean erledigt = f.status == GerichtData.Status.ENTSCHIEDEN || f.status == GerichtData.Status.ABGEWIESEN;
            if (erledigt && !alle) continue;
            if (++n > 15) break;
            out.add("§f" + f.kurz() + " §7(" + statusText(f.status) + ")§f: " + f.grund + (f.urteil.isEmpty() ? "" : " §7Urteil: " + f.urteil.replace("\n", "; ")));
        }
        if (out.isEmpty()) out.add("§7Keine " + (alle ? "" : "offenen ") + "Fälle.");
        return out;
    }

    static String statusText(GerichtData.Status s) {
        return switch (s) {
            case OFFEN -> "offen";
            case VERHANDLUNG -> "in Verhandlung";
            case ENTSCHIEDEN -> "entschieden";
            case ABGEWIESEN -> "abgewiesen";
        };
    }

    /** Fall verhandeln: eroeffnet die Verhandlung mit dem Fall als Titel. */
    public static String verhandeln(ServerPlayer p, int id) {
        if (!GerichtService.richter(p)) return "§cNur Richter verhandeln Fälle.";
        GerichtData.Fall f = d(p.server).fall(id);
        if (f == null) return "§cEs gibt keinen Fall " + id + ".";
        if (f.status == GerichtData.Status.ENTSCHIEDEN || f.status == GerichtData.Status.ABGEWIESEN) return "§cFall " + id + " ist schon erledigt.";
        if (p.getUUID().equals(f.klaeger) || p.getUUID().equals(f.beklagter)) return "§cIn eigener Sache darf niemand richten.";
        String m = GerichtService.eroeffnen(p, f.kurz() + " (" + kuerzen(f.grund, 40) + ")");
        if (m.startsWith("§c")) return m;
        GerichtService.aktFall = f.id;
        f.status = GerichtData.Status.VERHANDLUNG;
        d(p.server).setDirty();
        for (UUID u : List.of(f.klaeger, f.beklagter)) {
            ServerPlayer x = p.server.getPlayerList().getPlayer(u);
            if (x != null) Msg.player(x, "§6Gericht: §fDein Fall " + f.id + " wird jetzt verhandelt. Melde dich am Rednerpult oder mit §e/gericht melden§f.");
            else Postfach.an(p.server, u, "Verhandlung Fall " + f.id, "Dein Fall wird gerade verhandelt.", "/gericht");
        }
        GerichtService.aktualisieren(p.server);
        return "§aFall " + f.id + " wird verhandelt.";
    }

    public static String abweisen(ServerPlayer p, int id, String grund) {
        if (!GerichtService.richter(p)) return "§cNur Richter weisen Klagen ab.";
        GerichtData d = d(p.server);
        GerichtData.Fall f = d.fall(id);
        if (f == null) return "§cEs gibt keinen Fall " + id + ".";
        if (f.status == GerichtData.Status.ENTSCHIEDEN || f.status == GerichtData.Status.ABGEWIESEN) return "§cFall " + id + " ist schon erledigt.";
        f.status = GerichtData.Status.ABGEWIESEN;
        f.urteil = "Klage abgewiesen" + (grund == null || grund.isBlank() ? "" : ": " + grund.trim());
        f.entschieden = TimeUtil.now();
        d.setDirty();
        if (GerichtService.aktFall == id) GerichtService.aktFall = 0;
        Postfach.an(p.server, f.klaeger, "Fall " + f.id + " abgewiesen", f.urteil, "/gericht faelle");
        Postfach.an(p.server, f.beklagter, "Fall " + f.id + " abgewiesen", f.urteil, "/gericht faelle");
        DiscordWebhook.gericht(":scales: **" + f.kurz() + "**: " + f.urteil + " (Richter " + p.getGameProfile().getName() + ")");
        GerichtService.aktualisieren(p.server);
        return "§aFall " + id + " abgewiesen.";
    }

    static GerichtData.Fall aktuell(MinecraftServer server) {
        return GerichtService.aktFall == 0 ? null : d(server).fall(GerichtService.aktFall);
    }

    // ---------------------------------------------------------------- Geschworene

    public static String anmelden(ServerPlayer p, boolean an) {
        GerichtData d = d(p.server);
        boolean geaendert = an ? d.pool.add(p.getUUID()) : d.pool.remove(p.getUUID());
        d.setDirty();
        GerichtService.aktualisieren(p.server);
        if (an) return geaendert ? "§aDu stehst jetzt auf der Liste der Geschworenen. Wirst du ausgelost, bekommst du Bescheid." : "§7Du stehst schon auf der Liste.";
        return geaendert ? "§aDu stehst nicht mehr auf der Liste der Geschworenen." : "§7Du standest nicht auf der Liste.";
    }

    /** Aus dem Pool auslosen, wer online ist zuerst. Klaeger, Beklagter und Vorsitz sind ausgeschlossen. */
    public static String auslosen(ServerPlayer p, int anzahl) {
        if (!GerichtService.richter(p)) return "§cNur Richter losen Geschworene aus.";
        GerichtData.Fall f = aktuell(p.server);
        if (f == null) return "§cErst einen Fall verhandeln (Reiter Fälle oder /gericht verhandeln <Nr>).";
        if (f.wahl != 0 && laeuft(p.server, f)) return "§cDie Geschworenen stimmen gerade ab.";
        int n = anzahl <= 0 ? CrownsConfig.GERICHT_GESCHWORENE.get() : Math.min(25, anzahl);
        List<UUID> online = new ArrayList<>(), offline = new ArrayList<>();
        for (UUID u : d(p.server).pool) {
            if (u.equals(f.klaeger) || u.equals(f.beklagter) || u.equals(p.getUUID()) || f.geschworene.contains(u)) continue;
            (p.server.getPlayerList().getPlayer(u) != null ? online : offline).add(u);
        }
        Collections.shuffle(online);
        Collections.shuffle(offline);
        online.addAll(offline);
        int neu = 0;
        for (UUID u : online) {
            if (f.geschworene.size() >= n) break;
            f.geschworene.add(u);
            benachrichtigen(p.server, f, u);
            neu++;
        }
        d(p.server).setDirty();
        GerichtService.aktualisieren(p.server);
        if (neu == 0) return "§cNiemand aus der Liste der Geschworenen ist verfügbar (" + d(p.server).pool.size() + " gemeldet). Ernenne sie selbst.";
        return "§a" + neu + " Geschworene ausgelost, jetzt " + f.geschworene.size() + ": " + namen(p.server, f);
    }

    public static String ernennen(ServerPlayer p, UUID u, boolean ernennen) {
        if (!GerichtService.richter(p)) return "§cNur Richter bestimmen Geschworene.";
        GerichtData.Fall f = aktuell(p.server);
        if (f == null) return "§cErst einen Fall verhandeln.";
        if (ernennen && (u.equals(f.klaeger) || u.equals(f.beklagter))) return "§cKläger und Beklagter können keine Geschworenen sein.";
        if (f.wahl != 0 && laeuft(p.server, f)) return "§cDie Geschworenen stimmen gerade ab.";
        String name = Names.of(p.server, u);
        if (ernennen) {
            if (!f.geschworene.add(u)) return "§7" + name + " ist schon Geschworener.";
            benachrichtigen(p.server, f, u);
        } else if (!f.geschworene.remove(u)) {
            return "§7" + name + " ist kein Geschworener.";
        }
        d(p.server).setDirty();
        GerichtService.aktualisieren(p.server);
        return "§a" + name + (ernennen ? " ist Geschworener." : " ist kein Geschworener mehr.");
    }

    private static void benachrichtigen(MinecraftServer server, GerichtData.Fall f, UUID u) {
        ServerPlayer x = server.getPlayerList().getPlayer(u);
        String text = "Du bist Geschworener im " + f.kurz() + ". Hör dir die Verhandlung an, abgestimmt wird im /stimmzettel oder im Discord.";
        if (x != null) Msg.player(x, "§6Gericht: §f" + text);
        Postfach.an(server, u, "Geschworener: Fall " + f.id, text, "/stimmzettel");
    }

    static String namen(MinecraftServer server, GerichtData.Fall f) {
        List<String> l = new ArrayList<>();
        for (UUID u : f.geschworene) l.add(Names.of(server, u));
        return l.isEmpty() ? "keine" : String.join(", ", l);
    }

    static boolean laeuft(MinecraftServer server, GerichtData.Fall f) {
        Election e = AbstimmungService.finden(CrownsData.get(server), f.wahl);
        return e != null && !e.beendet;
    }

    /** Abstimmung der Geschworenen starten: Schuldig oder Nicht schuldig. */
    public static String abstimmen(ServerPlayer p, int minuten) {
        if (!GerichtService.richter(p)) return "§cNur Richter lassen abstimmen.";
        GerichtData.Fall f = aktuell(p.server);
        if (f == null) return "§cErst einen Fall verhandeln.";
        if (f.geschworene.isEmpty()) return "§cEs gibt noch keine Geschworenen (auslosen oder ernennen).";
        if (f.wahl != 0 && laeuft(p.server, f)) return "§cDie Geschworenen stimmen schon ab.";
        int dauer = Math.max(1, Math.min(10_080, minuten));
        CrownsData cd = CrownsData.get(p.server);
        Election e = new Election();
        e.id = cd.nextElectionId++;
        e.fall = f.id;
        e.titel = "Ist " + f.beklagterName + " schuldig? (" + kuerzen(f.grund, 60) + ")";
        e.optionen.addAll(List.of("Schuldig", "Nicht schuldig"));
        for (UUID u : f.geschworene) e.waehler.add(u.toString());
        e.start = TimeUtil.now();
        e.ende = e.start + dauer * 60_000L;
        cd.elections.add(e);
        cd.setDirty();
        f.wahl = e.id;
        f.geschworenenErgebnis = "";
        d(p.server).setDirty();
        AbstimmungService.gestartet(p.server, e);
        GerichtService.aktualisieren(p.server);
        return "§aDie Geschworenen stimmen ab, bis " + TimeUtil.fmt(e.ende) + ".";
    }

    /** Abstimmung vorzeitig auszaehlen (alle haben gestimmt oder der Richter will nicht warten). */
    public static String auszaehlen(ServerPlayer p) {
        if (!GerichtService.richter(p)) return "§cNur Richter.";
        GerichtData.Fall f = aktuell(p.server);
        if (f == null || f.wahl == 0) return "§cKeine Abstimmung der Geschworenen.";
        CrownsData cd = CrownsData.get(p.server);
        Election e = AbstimmungService.finden(cd, f.wahl);
        if (e == null || e.beendet) return "§7Die Abstimmung ist schon ausgezählt.";
        e.ende = TimeUtil.now();
        de.niklasmetzger.crownscore.election.ElectionService.finish(p.server, cd, e);
        return "§aAusgezählt: " + e.ergebnis;
    }

    /** Von der Wahl gerufen, wenn die Geschworenen fertig sind. */
    static void fertig(MinecraftServer server, Election e) {
        GerichtData d = d(server);
        GerichtData.Fall f = d.fall(e.fall);
        if (f == null) return;
        f.geschworenenErgebnis = e.ergebnis;
        d.setDirty();
        for (ServerPlayer r : server.getPlayerList().getPlayers()) {
            if (GerichtService.richter(r)) Msg.player(r, "§6Gericht: §fGeschworene im " + f.kurz() + ": " + e.ergebnis);
        }
        GerichtService.aktualisieren(server);
    }

    // ---------------------------------------------------------------- Urteil

    public enum Strafe { FREISPRUCH, GELDSTRAFE, HAFT, BANN }

    /**
     * Urteil im laufenden Fall. wert = Betrag, Minuten oder Stunden. anKlaeger = Geldstrafe geht an den Klaeger, sonst
     * an den Staat (verfaellt). Mehrere Strafen nacheinander sind moeglich (z.B. Geldstrafe und Haft).
     */
    public static String urteil(ServerPlayer p, Strafe art, double wert, boolean anKlaeger, String begruendung) {
        if (!GerichtService.richter(p)) return "§cNur Richter sprechen Urteile.";
        GerichtData d = d(p.server);
        GerichtData.Fall f = aktuell(p.server);
        if (f == null) return "§cErst einen Fall verhandeln.";
        if (p.getUUID().equals(f.beklagter)) return "§cIn eigener Sache darf niemand richten.";
        MinecraftServer server = p.server;
        String text;
        switch (art) {
            case FREISPRUCH -> text = "Freispruch";
            case GELDSTRAFE -> {
                if (wert <= 0 || wert > CrownsConfig.GERICHT_STRAFE_MAX.get()) return "§cGeldstrafe zwischen 0 und " + Msg.money(CrownsConfig.GERICHT_STRAFE_MAX.get()) + ".";
                double betrag = Math.round(wert * 100) / 100.0;
                text = "Geldstrafe " + Msg.money(betrag) + (anKlaeger ? " an " + f.klaegerName : " an den Staat");
                GerichtData.Forderung fo = new GerichtData.Forderung();
                fo.schuldner = f.beklagter;
                fo.an = anKlaeger ? f.klaeger : null;
                fo.betrag = betrag;
                fo.fall = f.id;
                d.forderungen.add(fo);
                einziehen(server, f.beklagter);
            }
            case HAFT -> {
                if (d.gefaengnis.isEmpty()) return "§cEs ist kein Gefängnis gesetzt (Admin: /gericht gefaengnis setzen).";
                int min = (int) Math.round(wert);
                if (min < 1 || min > CrownsConfig.GERICHT_HAFT_MAX.get()) return "§cHaft zwischen 1 und " + CrownsConfig.GERICHT_HAFT_MAX.get() + " Minuten.";
                text = "Haft " + min + " Minuten";
                d.haft.merge(f.beklagter, min * 60_000L, Long::sum);
                ServerPlayer b = server.getPlayerList().getPlayer(f.beklagter);
                if (b != null) einsperren(server, b);
            }
            case BANN -> {
                int std = (int) Math.round(wert);
                if (std < 1 || std > CrownsConfig.GERICHT_BANN_MAX.get()) return "§cBann zwischen 1 und " + CrownsConfig.GERICHT_BANN_MAX.get() + " Stunden.";
                text = "Bann " + std + " Stunden";
                GameProfile gp = new GameProfile(f.beklagter, f.beklagterName);
                Date jetzt = new Date();
                String grund = "Gericht, Fall " + f.id + (begruendung == null || begruendung.isBlank() ? "" : ": " + begruendung.trim());
                server.getPlayerList().getBans().add(new UserBanListEntry(gp, jetzt, "Gericht", new Date(jetzt.getTime() + std * 3_600_000L), grund));
                ServerPlayer b = server.getPlayerList().getPlayer(f.beklagter);
                if (b != null) b.connection.disconnect(Component.literal("Gebannt für " + std + " Stunden. " + grund));
            }
            default -> text = "";
        }
        String grund = begruendung == null || begruendung.isBlank() ? "" : " (" + begruendung.trim() + ")";
        f.urteil = (f.urteil.isEmpty() ? "" : f.urteil + "\n") + text + grund;
        f.status = GerichtData.Status.ENTSCHIEDEN;
        f.entschieden = TimeUtil.now();
        d.setDirty();
        String meldung = "Urteil im " + f.kurz() + ": " + text + grund;
        Msg.broadcast(server, "Gericht: " + meldung);
        DiscordWebhook.gericht(":scales: **Urteil, " + f.kurz() + "**: " + text + grund + "\nRichter: " + p.getGameProfile().getName()
                + (f.geschworenenErgebnis.isEmpty() ? "" : "\nGeschworene: " + f.geschworenenErgebnis));
        GerichtService.buehne.melden("**Urteil, " + f.kurz() + "**: " + text + grund);
        Postfach.an(server, f.beklagter, "Urteil Fall " + f.id, text + grund, "/gericht faelle");
        Postfach.an(server, f.klaeger, "Urteil Fall " + f.id, text + grund, "/gericht faelle");
        de.niklasmetzger.crownscore.zeitung.ZeitungFotos.anfordern(p, "Urteil: " + meldung);
        CrownsCore.LOGGER.info("Gericht: {} urteilt in Fall {}: {}", p.getGameProfile().getName(), f.id, text);
        GerichtService.aktualisieren(server);
        return "§a" + text + " verhängt.";
    }

    // ---------------------------------------------------------------- Vollzug

    /** Offene Geldstrafen eines Spielers einziehen, soweit er online ist und Geld hat. */
    static void einziehen(MinecraftServer server, UUID u) {
        ServerPlayer p = server.getPlayerList().getPlayer(u);
        if (p == null) return;
        GerichtData d = d(server);
        for (var it = d.forderungen.iterator(); it.hasNext(); ) {
            GerichtData.Forderung f = it.next();
            if (!u.equals(f.schuldner)) continue;
            double stand = Economy.get().balance(p);
            double nehmen = Math.min(stand, f.betrag);
            if (nehmen <= 0 || !Economy.get().withdraw(p, nehmen)) continue;
            f.betrag -= nehmen;
            if (f.an != null) auszahlen(server, f.an, nehmen, f.fall);
            Msg.player(p, "§6Gericht: §fGeldstrafe aus Fall " + f.fall + ": " + Msg.money(nehmen) + " abgebucht"
                    + (f.betrag > 0.005 ? ", es fehlen noch " + Msg.money(f.betrag) + "." : "."));
            if (f.betrag <= 0.005) it.remove();
            d.setDirty();
        }
    }

    static void auszahlen(MinecraftServer server, UUID an, double betrag, int fall) {
        ServerPlayer k = server.getPlayerList().getPlayer(an);
        if (k != null && Economy.get().deposit(k, betrag)) {
            Msg.player(k, "§6Gericht: §aDu bekommst " + Msg.money(betrag) + " aus Fall " + fall + ".");
            return;
        }
        GerichtData d = d(server);
        d.guthaben.merge(an, betrag, Double::sum);
        d.setDirty();
    }

    static BlockPos gefaengnisPos(GerichtData d, MinecraftServer server, ServerLevel[] lvl) {
        String[] t = d.gefaengnis.split("\\|");
        if (t.length != 4) return null;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(t[0]);
            lvl[0] = rl == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
            return lvl[0] == null ? null : new BlockPos(Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void einsperren(MinecraftServer server, ServerPlayer p) {
        ServerLevel[] lvl = new ServerLevel[1];
        BlockPos pos = gefaengnisPos(d(server), server, lvl);
        if (pos == null) return;
        p.teleportTo(lvl[0], pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
        Long rest = d(server).haft.get(p.getUUID());
        Msg.player(p, "§6Gericht: §cDu bist in Haft" + (rest == null ? "." : ", noch " + TimeUtil.duration(rest) + " (zählt nur, solange du online bist)."));
    }

    public static String gefaengnisSetzen(ServerPlayer p) {
        GerichtData d = d(p.server);
        BlockPos b = p.blockPosition();
        d.gefaengnis = p.level().dimension().location() + "|" + b.getX() + "|" + b.getY() + "|" + b.getZ();
        d.setDirty();
        return "§aGefängnis gesetzt: " + b.getX() + " " + b.getY() + " " + b.getZ() + ". Häftlinge werden hierher gebracht und dürfen sich höchstens 6 Blöcke entfernen.";
    }

    public static String freilassen(ServerPlayer richter, UUID u) {
        if (!GerichtService.richter(richter)) return "§cNur Richter.";
        if (d(richter.server).haft.remove(u) == null) return "§7" + Names.of(richter.server, u) + " ist nicht in Haft.";
        d(richter.server).setDirty();
        ServerPlayer p = richter.server.getPlayerList().getPlayer(u);
        if (p != null) entlassen(richter.server, p);
        return "§a" + Names.of(richter.server, u) + " ist frei.";
    }

    static void entlassen(MinecraftServer server, ServerPlayer p) {
        ServerLevel welt = server.overworld();
        BlockPos s = welt.getSharedSpawnPos();
        p.teleportTo(welt, s.getX() + 0.5, s.getY(), s.getZ() + 0.5, p.getYRot(), p.getXRot());
        Msg.player(p, "§6Gericht: §aDeine Haft ist vorbei, du bist frei.");
    }

    /** Jede Sekunde: Haftzeit herunterzaehlen und Ausbrecher zurueckholen. */
    public static void everySecond(MinecraftServer server) {
        GerichtData d = d(server);
        if (d.haft.isEmpty()) return;
        ServerLevel[] lvl = new ServerLevel[1];
        BlockPos pos = gefaengnisPos(d, server, lvl);
        List<UUID> frei = new ArrayList<>();
        for (var e : d.haft.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            long rest = e.getValue() - 1000;
            e.setValue(rest);
            if (rest <= 0) {
                frei.add(e.getKey());
                continue;
            }
            if (pos != null && (p.level() != lvl[0] || p.blockPosition().distSqr(pos) > 36)) {
                p.teleportTo(lvl[0], pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
            }
        }
        if (!frei.isEmpty() || server.getTickCount() % 600 == 0) d.setDirty();
        for (UUID u : frei) {
            d.haft.remove(u);
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null) entlassen(server, p);
        }
    }

    static String kuerzen(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n - 1) + "…";
    }

    public static final class Events {
        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            GerichtData d = d(p.server);
            Double g = d.guthaben.remove(p.getUUID());
            if (g != null && g > 0) {
                if (Economy.get().deposit(p, g)) Msg.player(p, "§6Gericht: §aAus Urteilen bekommst du " + Msg.money(g) + ".");
                else d.guthaben.put(p.getUUID(), g);
                d.setDirty();
            }
            einziehen(p.server, p.getUUID());
            if (d.haft.containsKey(p.getUUID())) einsperren(p.server, p);
        }
    }
}
