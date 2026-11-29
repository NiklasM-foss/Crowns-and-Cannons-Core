package de.niklasmetzger.crownscore.world;

import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Stadt;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Navi fuer Schiffe: berechnet die Seeroute (SeeRoute) in einem eigenen Thread und schickt sie an den Client,
 * der sie als Linie auf Minimap und World Map zeigt und unterwegs Hinweise gibt. Ziel per /navi oder per
 * Rechtsklick auf der World Map. Weicht man ab, fragt der Client eine neue Route an.
 */
public final class NaviService {
    public record Ziel(String name, int x, int z) {}

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CrownsCore-Navi");
        t.setDaemon(true);
        return t;
    });
    private static final Map<UUID, Ziel> ZIELE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RECHNET = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LETZTE_NEU = new ConcurrentHashMap<>();

    private NaviService() {}

    public static Ziel ziel(ServerPlayer p) {
        return ZIELE.get(p.getUUID());
    }

    /** Staedte, die der Spieler als Ziel waehlen darf: eigene Nation, Admins alle, sonst anerkannt und entdeckt. */
    public static List<Stadt> staedte(ServerPlayer p) {
        CrownsData d = CrownsData.get(p.server);
        String ow = Level.OVERWORLD.location().toString();
        String eigene = d.nationKeyOf(p.getUUID());
        boolean admin = de.niklasmetzger.crownscore.util.Perms.isAdmin(p);
        List<Stadt> l = new ArrayList<>();
        for (Stadt s : d.staedte) {
            if (!s.dim.equals(ow)) continue;
            if (s.nation.equals(eigene) || admin || (s.bestaetigt && s.entdeckt.contains(p.getUUID()))) l.add(s);
        }
        return l;
    }

    /** Ziel an einem Punkt der World Map: liegt dort eine sichtbare Stadt, heisst das Ziel wie sie. */
    public static void ausKarte(ServerPlayer p, int x, int z) {
        String name = x + ", " + z;
        for (Stadt s : staedte(p)) {
            if (de.niklasmetzger.crownscore.handel.StadtService.imGebiet(s, s.dim, x >> 4, z >> 4)) {
                name = s.name;
                x = s.pos.getX();
                z = s.pos.getZ();
                break;
            }
        }
        starten(p, name, x, z, false);
    }

    /** Route berechnen und schicken. neu = Neuberechnung unterwegs (kuerzere Meldung). */
    public static void starten(ServerPlayer p, String name, int x, int z, boolean neu) {
        if (!CrownsConfig.NAVI_AKTIV.get()) {
            Msg.player(p, "§cDas Navi ist auf diesem Server ausgeschaltet.");
            return;
        }
        if (p.level().dimension() != Level.OVERWORLD) {
            Msg.player(p, "§cDas Navi geht nur in der Oberwelt.");
            return;
        }
        if (!WorldMap.loaded()) {
            Msg.player(p, "§cDie Weltkarte ist nicht geladen, ohne sie kennt das Navi kein Meer.");
            return;
        }
        long jetzt = System.currentTimeMillis();
        Long seit = RECHNET.get(p.getUUID());
        if (seit != null && jetzt - seit < 30_000) {
            Msg.player(p, "§7Die Route wird noch berechnet, einen Moment.");
            return;
        }
        RECHNET.put(p.getUUID(), jetzt);
        if (!neu) Msg.player(p, "§7Route nach §f" + name + "§7 wird berechnet ...");
        UUID id = p.getUUID();
        MinecraftServer server = p.server;
        double sx = p.getX(), sz = p.getZ();
        CompletableFuture.supplyAsync(() -> SeeRoute.suchen(sx, sz, x, z), POOL).whenComplete((r, ex) -> server.execute(() -> {
            RECHNET.remove(id);
            ServerPlayer q = server.getPlayerList().getPlayer(id);
            if (q == null) return;
            if (ex != null) {
                CrownsCore.LOGGER.error("Navi: Route fuer {} fehlgeschlagen", q.getGameProfile().getName(), ex);
                Msg.player(q, "§cDie Route konnte nicht berechnet werden.");
                return;
            }
            if (r.fehler() != null) {
                Msg.player(q, "§c" + r.fehler());
                return;
            }
            ZIELE.put(id, new Ziel(name, x, z));
            if (CcNetwork.present(q)) {
                CcNetwork.send(q, new CcNetwork.NaviRoute(name, r.punkte()));
            }
            String zeit = fahrzeit(r.laenge());
            if (neu) {
                Msg.player(q, "§7Neue Route nach §f" + name + "§7: noch §f" + zahl(r.laenge()) + "§7 Bloecke, " + zeit + ".");
            } else {
                Msg.player(q, "§aRoute nach §f" + name + "§a: §f" + zahl(r.laenge()) + "§a Bloecke (etwa " + zahl(km(r.laenge()))
                        + " km), " + zeit + " mit dem Schiff.");
                if (CcNetwork.present(q)) {
                    Msg.player(q, "§7Die Linie steht auf Minimap und World Map. §e/navi stopp§7 beendet das Navi.");
                } else {
                    Msg.player(q, "§7Ohne Crowns Core im Spiel gibt es keine Linie, hier die Wegpunkte:");
                    StringBuilder sb = new StringBuilder("§7");
                    for (int[] pt : r.punkte()) sb.append(sb.length() > 2 ? " §8> §7" : "").append(pt[0]).append(' ').append(pt[1]);
                    Msg.player(q, sb.toString());
                }
            }
        }));
    }

    /** Client meldet: vom Kurs abgekommen, Route neu berechnen (hoechstens alle 10 Sekunden). */
    public static void neu(ServerPlayer p) {
        Ziel z = ZIELE.get(p.getUUID());
        if (z == null) return;
        long jetzt = System.currentTimeMillis();
        Long l = LETZTE_NEU.get(p.getUUID());
        if (l != null && jetzt - l < 10_000) return;
        LETZTE_NEU.put(p.getUUID(), jetzt);
        starten(p, z.name(), z.x(), z.z(), true);
    }

    /** Navi beenden. still = vom Client gemeldet (Ziel erreicht), keine Meldung. */
    public static void stopp(ServerPlayer p, boolean still) {
        Ziel z = ZIELE.remove(p.getUUID());
        if (CcNetwork.present(p)) CcNetwork.send(p, new CcNetwork.NaviRoute("", List.of()));
        if (!still) Msg.player(p, z == null ? "§7Das Navi war nicht an." : "§7Navi nach §f" + z.name() + "§7 beendet.");
    }

    /** Nachricht vom Client (World Map oder Kursueberwachung). */
    public static void aktion(ServerPlayer p, int art, int x, int z) {
        switch (art) {
            case CcNetwork.NaviAktion.ZIEL -> ausKarte(p, x, z);
            case CcNetwork.NaviAktion.NEU -> neu(p);
            case CcNetwork.NaviAktion.ANGEKOMMEN -> {
                Ziel ziel = ZIELE.remove(p.getUUID());
                if (ziel != null) Msg.player(p, "§aZiel erreicht: §f" + ziel.name() + "§a.");
            }
            case CcNetwork.NaviAktion.STOPP -> stopp(p, false);
            default -> {
            }
        }
    }

    static double km(double bloecke) {
        // Plattkarte: ein Grad sind etwa 111,32 km
        return bloecke / WorldMap.blocksPerDegree() * 111.32;
    }

    static String fahrzeit(double bloecke) {
        double sek = bloecke / CrownsConfig.NAVI_GESCHWINDIGKEIT.get();
        long min = Math.max(1, Math.round(sek / 60));
        return min < 60 ? "etwa " + min + " Minuten" : String.format(Locale.GERMAN, "etwa %d:%02d Stunden", min / 60, min % 60);
    }

    static String zahl(double v) {
        return String.format(Locale.GERMAN, "%,d", Math.round(v));
    }

    public static final class NaviEvents {
        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
            UUID id = e.getEntity().getUUID();
            ZIELE.remove(id);
            RECHNET.remove(id);
            LETZTE_NEU.remove(id);
        }
    }
}
