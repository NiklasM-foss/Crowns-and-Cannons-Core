package de.niklasmetzger.crownscore.activity;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.config.CrownsGeheim;
import de.niklasmetzger.crownscore.data.ActivityRecord;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Spielzeit live in eine Google-Tabelle: Der Server schickt regelmaessig den Stand an ein Apps Script, das an der Tabelle
 * haengt (tools/google-tabelle/Code.gs). Das Script fuehrt eine Uebersicht und je Spieler ein eigenes Blatt mit
 * Wochen, Sitzungen und Statistik. Adresse und Schluessel stehen in config/crownscore-geheim.toml.
 */
public final class TabelleService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Beginn der laufenden Sitzung je Spieler. */
    private static final Map<UUID, Long> SITZUNG = new HashMap<>();
    /** Abgeschlossene Sitzungen, die noch nicht verschickt sind. */
    private static final List<JsonObject> SITZUNGEN = new ArrayList<>();
    /** Spieler, deren Blatt beim naechsten Senden neu geschrieben wird. */
    private static final Set<UUID> GEAENDERT = new HashSet<>();
    private static final Map<UUID, long[]> MC_CACHE = new HashMap<>();

    private static boolean alle = true, dringend, unterwegs;
    private static int minute;
    private static long letzterErfolg;
    private static String letzterFehler = "";

    private TabelleService() {}

    public static boolean eingerichtet() {
        return CrownsConfig.TABELLE_AKTIV.get() && !CrownsGeheim.TABELLE_URL.get().isBlank() && !CrownsGeheim.TABELLE_SCHLUESSEL.get().isBlank();
    }

    public static void login(ServerPlayer p) {
        SITZUNG.put(p.getUUID(), TimeUtil.now());
        GEAENDERT.add(p.getUUID());
        dringend = true;
    }

    public static void logout(ServerPlayer p) {
        mc(p.server, p.getUUID(), p); // letzter Stand der Statistik, danach liest die Uebersicht den Cache
        Long start = SITZUNG.remove(p.getUUID());
        GEAENDERT.add(p.getUUID());
        dringend = true;
        if (start == null) return;
        long ende = TimeUtil.now();
        JsonObject s = new JsonObject();
        s.addProperty("uuid", p.getUUID().toString());
        s.addProperty("name", p.getGameProfile().getName());
        s.addProperty("beginn", zeit(start));
        s.addProperty("ende", zeit(ende));
        s.addProperty("minuten", Math.round((ende - start) / 60000.0));
        synchronized (SITZUNGEN) {
            SITZUNGEN.add(s);
            while (SITZUNGEN.size() > 2000) SITZUNGEN.remove(0);
        }
    }

    /** Aus dem Minutentakt: alle intervallMinuten senden, nach Login/Logout sofort. */
    public static void everyMinute(MinecraftServer server) {
        if (!eingerichtet()) return;
        minute++;
        if (dringend || alle || minute % Math.max(1, CrownsConfig.TABELLE_INTERVALL.get()) == 0) senden(server, false);
    }

    /** Alles neu schicken (z.B. /cccore tabelle senden). */
    public static String allesSenden(MinecraftServer server) {
        if (!eingerichtet()) return "Die Tabelle ist nicht eingerichtet (tabelle.aktiv und tabelleUrl/tabelleSchluessel in crownscore-geheim.toml).";
        alle = true;
        senden(server, true);
        return null;
    }

    public static String status() {
        if (!eingerichtet()) return "nicht eingerichtet";
        String ok = letzterErfolg == 0 ? "noch nichts gesendet" : "zuletzt gesendet " + zeit(letzterErfolg);
        return ok + (letzterFehler.isEmpty() ? "" : ", letzter Fehler: " + letzterFehler);
    }

    private static void senden(MinecraftServer server, boolean erzwingen) {
        if (unterwegs && !erzwingen) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            GEAENDERT.add(p.getUUID());
            SITZUNG.putIfAbsent(p.getUUID(), TimeUtil.now());
        }
        JsonObject body = stand(server, alle ? null : GEAENDERT);
        List<JsonObject> mitgeschickt;
        synchronized (SITZUNGEN) {
            mitgeschickt = new ArrayList<>(SITZUNGEN);
        }
        JsonArray sz = new JsonArray();
        mitgeschickt.forEach(sz::add);
        body.add("sitzungen", sz);
        Set<UUID> geschickt = new HashSet<>(GEAENDERT);
        boolean warAlle = alle;
        alle = false;
        dringend = false;
        GEAENDERT.clear();
        unterwegs = true;
        HttpRequest req = HttpRequest.newBuilder(URI.create(CrownsGeheim.TABELLE_URL.get().trim()))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(new Gson().toJson(body), StandardCharsets.UTF_8)).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((r, ex) -> server.execute(() -> {
            unterwegs = false;
            String fehler = null;
            if (ex != null) fehler = ex.getClass().getSimpleName() + ": " + ex.getMessage();
            else if (r.statusCode() != 200) fehler = "HTTP " + r.statusCode();
            else {
                try {
                    JsonObject antwort = JsonParser.parseString(r.body()).getAsJsonObject();
                    if (!antwort.has("ok") || !antwort.get("ok").getAsBoolean()) {
                        fehler = "Script: " + (antwort.has("fehler") ? antwort.get("fehler").getAsString() : r.body());
                    }
                } catch (Exception e) {
                    fehler = "Antwort ist kein JSON (Script als Web-App fuer \"Jeder\" bereitgestellt?)";
                }
            }
            if (fehler == null) {
                letzterErfolg = TimeUtil.now();
                if (!letzterFehler.isEmpty()) CrownsCore.LOGGER.info("Tabelle: wieder erreichbar");
                letzterFehler = "";
                synchronized (SITZUNGEN) {
                    SITZUNGEN.removeAll(mitgeschickt);
                }
            } else {
                if (!fehler.equals(letzterFehler)) CrownsCore.LOGGER.warn("Tabelle: Senden fehlgeschlagen: {}", fehler);
                letzterFehler = fehler;
                // naechstes Mal noch einmal
                GEAENDERT.addAll(geschickt);
                if (warAlle) alle = true;
            }
        }));
    }

    /** Stand fuer die Tabelle. nur = Spieler mit eigenem Blatt (null = alle), die Uebersicht enthaelt immer alle. */
    static JsonObject stand(MinecraftServer server, Set<UUID> nur) {
        CrownsData d = CrownsData.get(server);
        long now = TimeUtil.now();
        String woche = TimeUtil.weekKey(now);
        double zielWoche = CrownsConfig.AKTIV_WOCHE_STUNDEN.get(), zielWe = CrownsConfig.AKTIV_WOCHENENDE_STUNDEN.get();
        Map<UUID, String> namen = new LinkedHashMap<>();
        for (Map.Entry<UUID, ActivityRecord> e : d.activity.entrySet()) namen.put(e.getKey(), e.getValue().name);
        for (Nation n : d.nations.values()) n.mitglieder.forEach(namen::putIfAbsent);

        JsonObject body = new JsonObject();
        body.addProperty("schluessel", CrownsGeheim.TABELLE_SCHLUESSEL.get().trim());
        body.addProperty("zeit", zeit(now));
        body.addProperty("woche", woche);
        body.addProperty("zielWoche", zielWoche);
        body.addProperty("zielWochenende", zielWe);
        JsonArray uebersicht = new JsonArray(), spieler = new JsonArray();
        for (Map.Entry<UUID, String> e : namen.entrySet()) {
            UUID id = e.getKey();
            if (e.getValue() == null || e.getValue().isBlank()) continue;
            ActivityRecord r = d.activity.get(id);
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            Nation n = d.nationOf(id);
            long[] mc = mc(server, id, online);
            long ges = r == null ? 0 : r.gesamt(woche), we = r == null ? 0 : r.wochenende(woche);
            boolean pause = r != null && r.pauseBis > now;
            String ziel = pause ? "Pause" : ges >= zielWoche * 3600 && we >= zielWe * 3600 ? "erfuellt" : "offen";

            long allesGes = 0, allesWe = 0;
            if (r != null) for (long[] w : r.wochen.values()) {
                allesGes += w[0] + w[1];
                allesWe += w[1];
            }
            JsonObject u = new JsonObject();
            u.addProperty("uuid", id.toString());
            u.addProperty("kuerzel", n == null ? "" : n.kuerzel);
            u.addProperty("gesamtSek", allesGes);
            u.addProperty("wochenendeSek", allesWe);
            u.addProperty("name", e.getValue());
            u.addProperty("nation", n == null ? "" : n.name);
            u.addProperty("online", online != null);
            u.addProperty("woche", stunden(ges));
            u.addProperty("wochenende", stunden(we));
            u.addProperty("ziel", ziel);
            u.addProperty("zuletztOnline", online != null ? "jetzt" : r == null || r.zuletztOnline == 0 ? "" : zeit(r.zuletztOnline));
            u.addProperty("tode", mc[0]);
            u.addProperty("spielerKills", mc[1]);
            u.addProperty("mobKills", mc[2]);
            JsonObject stats = TabelleStatistik.stats(server, id, online);
            TabelleStatistik.zahlen(u, stats, id);
            uebersicht.add(u);
            if (nur != null && !nur.contains(id)) continue;

            JsonObject s = u.deepCopy();
            s.addProperty("rolle", n == null ? "" : id.equals(n.chef) ? "Staatschef" : n.beamte.contains(id) ? "Beamter" : "Buerger");
            s.addProperty("modus", de.niklasmetzger.crownscore.mode.ModeService.mode(id).name());
            s.addProperty("pause", pause ? "bis " + zeit(r.pauseBis) + (r.pauseGrund.isBlank() ? "" : ": " + r.pauseGrund) : "");
            Long start = SITZUNG.get(id);
            s.addProperty("sitzungSeit", online != null && start != null ? zeit(start) : "");
            s.addProperty("spielzeitMinecraft", stunden(mc[3] / 20));
            long summe = 0;
            JsonArray wochen = new JsonArray();
            if (r != null) {
                List<String> keys = new ArrayList<>(r.wochen.keySet());
                keys.sort(java.util.Comparator.reverseOrder());
                int max = CrownsConfig.TABELLE_WOCHEN.get();
                for (String k : keys) {
                    long[] w = r.wochen.get(k);
                    summe += w[0] + w[1];
                    if (wochen.size() >= max) continue;
                    JsonObject wo = new JsonObject();
                    wo.addProperty("woche", k);
                    wo.addProperty("gesamt", stunden(w[0] + w[1]));
                    wo.addProperty("werktage", stunden(w[0]));
                    wo.addProperty("wochenende", stunden(w[1]));
                    wo.addProperty("ziel", w[0] + w[1] >= zielWoche * 3600 && w[1] >= zielWe * 3600 ? "erfuellt" : k.equals(woche) ? "laeuft" : "verfehlt");
                    wochen.add(wo);
                }
            }
            s.addProperty("gesamtStunden", stunden(summe));
            s.add("wochen", wochen);
            s.add("statistik", TabelleStatistik.blatt(server, id, stats));
            spieler.add(s);
        }
        body.add("uebersicht", uebersicht);
        body.add("spieler", spieler);
        return body;
    }

    /** Minecraft-Statistik {Tode, Spielerkills, Mobkills, Spielzeit in Ticks}: online direkt, offline aus world/stats. */
    static long[] mc(MinecraftServer server, UUID id, ServerPlayer online) {
        if (online != null) {
            var st = online.getStats();
            long[] v = {st.getValue(Stats.CUSTOM.get(Stats.DEATHS)), st.getValue(Stats.CUSTOM.get(Stats.PLAYER_KILLS)),
                    st.getValue(Stats.CUSTOM.get(Stats.MOB_KILLS)), st.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME))};
            MC_CACHE.put(id, v);
            return v;
        }
        long[] c = MC_CACHE.get(id);
        if (c != null) return c;
        long[] v = new long[4];
        File f = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json").toFile();
        if (f.isFile()) {
            try {
                JsonObject custom = JsonParser.parseString(Files.readString(f.toPath())).getAsJsonObject()
                        .getAsJsonObject("stats").getAsJsonObject("minecraft:custom");
                if (custom != null) {
                    String[] keys = {"minecraft:deaths", "minecraft:player_kills", "minecraft:mob_kills", "minecraft:play_time"};
                    for (int i = 0; i < 4; i++) v[i] = custom.has(keys[i]) ? custom.get(keys[i]).getAsLong() : 0;
                }
            } catch (Exception e) {
                CrownsCore.LOGGER.debug("Tabelle: Statistik {} nicht lesbar: {}", f, e.toString());
            }
        }
        MC_CACHE.put(id, v);
        return v;
    }

    static double stunden(long sekunden) {
        return Math.round(sekunden / 36.0) / 100.0;
    }

    static String zeit(long millis) {
        return TimeUtil.zoned(millis).format(FORMAT);
    }
}
