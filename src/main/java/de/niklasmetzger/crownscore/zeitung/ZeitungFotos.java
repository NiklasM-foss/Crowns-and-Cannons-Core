package de.niklasmetzger.crownscore.zeitung;

import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Stadt;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.TimeUtil;
import de.niklasmetzger.crownscore.world.WorldMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fotos fuer die Zeitung. Der Server kann nichts rendern, deshalb macht ein Client das Bild: automatisch bei
 * Ereignissen und ab und zu unterwegs (der Server fragt an, der Client fotografiert ohne Bedienelemente, wenn der
 * Spieler das nicht abgeschaltet hat), oder bewusst mit der Reporter-Kamera samt Bildunterschrift.
 */
public final class ZeitungFotos {
    private record Anfrage(UUID spieler, String anlass, String ort, long zeit) {}

    private static final class Puffer {
        final long token;
        final int gesamt;
        final byte[][] teile;
        int da;
        String unterschrift = "";

        Puffer(long token, int gesamt) {
            this.token = token;
            this.gesamt = gesamt;
            this.teile = new byte[gesamt][];
        }
    }

    private static final SecureRandom ZUFALL = new SecureRandom();
    private static final Map<Long, Anfrage> ANFRAGEN = new HashMap<>();
    private static final Map<UUID, Long> LETZTE = new HashMap<>();
    private static final Map<UUID, Puffer> PUFFER = new HashMap<>();
    /** Reporter-Kamera: Fotos je Spieler und Tag. */
    private static final Map<UUID, int[]> KAMERA = new HashMap<>();
    private static int takt;

    private ZeitungFotos() {}

    static Path ordner(MinecraftServer server) {
        return ZeitungService.ordner(server).resolve("fotos");
    }

    /** Automatisches Foto beim Spieler anfragen (Ereignis). Leise, wenn nicht moeglich. */
    public static void anfordern(ServerPlayer p, String anlass) {
        if (p == null || !CrownsConfig.ZEITUNG_AKTIV.get() || !CrownsConfig.ZEITUNG_AUTO_FOTOS.get() || !CcNetwork.present(p)) return;
        long jetzt = TimeUtil.now();
        Long letzte = LETZTE.get(p.getUUID());
        if (letzte != null && jetzt - letzte < 120_000) return;
        LETZTE.put(p.getUUID(), jetzt);
        long token = ZUFALL.nextLong() & Long.MAX_VALUE;
        if (token == 0) token = 1;
        ANFRAGEN.put(token, new Anfrage(p.getUUID(), anlass, ort(p), jetzt));
        CcNetwork.send(p, new ZeitungNetz.FotoAnfrage(token, anlass));
    }

    /** Ort fuer Bildunterschriften: naechste Stadt, sonst das Land der Weltkarte. */
    public static String ort(ServerPlayer p) {
        CrownsData d = CrownsData.get(p.server);
        BlockPos pos = p.blockPosition();
        if (p.level().dimension() != Level.OVERWORLD) return p.level().dimension() == Level.NETHER ? "im Nether" : "im End";
        Stadt best = null;
        double min = 500 * 500;
        for (Stadt s : d.staedte) {
            if (!s.bestaetigt || s.pos == null) continue;
            double dist = s.pos.distSqr(pos);
            if (dist < min) {
                min = dist;
                best = s;
            }
        }
        if (best != null) return best.name + " (" + d.anzeige(best.nation) + ")";
        try {
            if (WorldMap.loaded()) {
                WorldMap.Country c = WorldMap.at(WorldMap.lon(pos.getX()), WorldMap.lat(pos.getZ()));
                if (c != null) {
                    String n = WorldMap.nationFor(d, c);
                    return c.name() + (n == null ? "" : " (" + d.anzeige(n) + ")");
                }
            }
        } catch (RuntimeException ignored) {
        }
        return "in der Wildnis";
    }

    /** Ein Stueck eines Fotos vom Client. */
    static void teil(ServerPlayer p, ZeitungNetz.FotoTeil t) {
        if (!CrownsConfig.ZEITUNG_AKTIV.get()) return;
        if (t.gesamt() < 1 || t.gesamt() > 30 || t.teil() < 0 || t.teil() >= t.gesamt()) return;
        if (t.token() != 0) {
            Anfrage a = ANFRAGEN.get(t.token());
            if (a == null || !a.spieler().equals(p.getUUID())) return;
        }
        Puffer b = PUFFER.get(p.getUUID());
        if (b == null || b.token != t.token() || b.gesamt != t.gesamt()) {
            b = new Puffer(t.token(), t.gesamt());
            PUFFER.put(p.getUUID(), b);
        }
        if (b.teile[t.teil()] == null) {
            b.teile[t.teil()] = t.daten();
            b.da++;
        }
        if (t.teil() == 0) b.unterschrift = t.unterschrift().trim();
        if (b.da < b.gesamt) return;
        PUFFER.remove(p.getUUID());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] x : b.teile) out.writeBytes(x);
        byte[] jpg = out.toByteArray();
        Anfrage a = t.token() == 0 ? null : ANFRAGEN.remove(t.token());
        if (a == null && t.token() != 0) return;
        if (t.token() == 0) {
            int tag = (int) (TimeUtil.now() / 86_400_000L);
            int[] z = KAMERA.computeIfAbsent(p.getUUID(), k -> new int[]{tag, 0});
            if (z[0] != tag) {
                z[0] = tag;
                z[1] = 0;
            }
            if (++z[1] > 20) {
                Msg.player(p, "§cHeute hast du schon 20 Fotos eingereicht.");
                return;
            }
        }
        speichern(p, jpg, a == null ? "" : a.anlass(), a == null ? ort(p) : a.ort(), b.unterschrift, t.token() == 0);
    }

    private static void speichern(ServerPlayer p, byte[] jpg, String anlass, String ort, String unterschrift, boolean kamera) {
        BufferedImage img;
        try {
            img = ImageIO.read(new ByteArrayInputStream(jpg));
        } catch (Exception e) {
            img = null;
        }
        if (img == null || img.getWidth() > 2000 || img.getHeight() > 2000 || jpg.length > 800_000) {
            CrownsCore.LOGGER.warn("Zeitung: ungültiges Foto von {} verworfen", p.getGameProfile().getName());
            return;
        }
        ZeitungData z = ZeitungData.get(p.server);
        String id = "f" + z.naechsteFotoId++;
        try {
            Path dir = ordner(p.server);
            Files.createDirectories(dir);
            Files.write(dir.resolve(id + ".jpg"), jpg);
        } catch (Exception e) {
            CrownsCore.LOGGER.warn("Zeitung: Foto nicht gespeichert: {}", e.toString());
            return;
        }
        String u = unterschrift.length() > 150 ? unterschrift.substring(0, 150) : unterschrift;
        z.fotos.add(new ZeitungData.Foto(id, TimeUtil.now(), p.getGameProfile().getName(), anlass, u, kamera, ort));
        // Alte Fotos aufraeumen (hoechstens 400, aelteste zuerst)
        while (z.fotos.size() > 400) {
            ZeitungData.Foto alt = z.fotos.remove(0);
            try {
                Files.deleteIfExists(ordner(p.server).resolve(alt.id() + ".jpg"));
            } catch (Exception ignored) {
            }
        }
        z.setDirty();
        if (kamera) Msg.player(p, "§aDein Foto ist bei der Redaktion" + (u.isEmpty() ? "." : ": „" + u + "“") + " Es kann in der nächsten Ausgabe erscheinen.");
        CrownsCore.LOGGER.info("Zeitung: Foto {} von {} ({}, {} KB)", id, p.getGameProfile().getName(), kamera ? "Kamera" : anlass, jpg.length / 1024);
    }

    public static byte[] lesen(MinecraftServer server, String id) {
        if (!id.matches("f\\d{1,9}")) return null;
        try {
            return Files.readAllBytes(ordner(server).resolve(id + ".jpg"));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean loeschen(MinecraftServer server, String id) {
        ZeitungData z = ZeitungData.get(server);
        boolean weg = z.fotos.removeIf(f -> f.id().equals(id));
        if (weg) {
            z.setDirty();
            try {
                Files.deleteIfExists(ordner(server).resolve(id + ".jpg"));
            } catch (Exception ignored) {
            }
        }
        return weg;
    }

    /** Jede Minute: alte Anfragen wegwerfen und gelegentlich ein Foto unterwegs (etwa alle 90 Spielerminuten). */
    static void everyMinute(MinecraftServer server) {
        long jetzt = TimeUtil.now();
        for (Iterator<Map.Entry<Long, Anfrage>> it = ANFRAGEN.entrySet().iterator(); it.hasNext(); ) {
            if (jetzt - it.next().getValue().zeit() > 180_000) it.remove();
        }
        if (!CrownsConfig.ZEITUNG_AUTO_FOTOS.get()) return;
        List<ServerPlayer> kandidaten = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!CcNetwork.present(p) || p.isSpectator() || p.isDeadOrDying()) continue;
            if (p.level().dimension() == Level.OVERWORLD && (!p.level().isDay() || !p.level().canSeeSky(p.blockPosition().above()))) continue;
            kandidaten.add(p);
        }
        takt += server.getPlayerList().getPlayerCount();
        if (takt < 90 || kandidaten.isEmpty()) return;
        takt = 0;
        ServerPlayer p = kandidaten.get(ZUFALL.nextInt(kandidaten.size()));
        anfordern(p, "Unterwegs: " + p.getGameProfile().getName() + " bei " + ort(p));
    }
}
