package de.niklasmetzger.crownscore.activity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Alle Statistiken eines Spielers fuer die Google-Tabelle: saemtliche Minecraft-Statistiken (Strecken, Zeiten, Schaden,
 * Aktionen, abgebaute Bloecke, hergestellte Items, getoetete Kreaturen ...) aus world/stats und die Werte aus Crowns Core
 * (Konto, Nation, Staatskasse, Boerse, Staedte, Discord, Richter). Dazu Zahlen fuer die Ranglisten.
 */
public final class TabelleStatistik {
    private TabelleStatistik() {}

    private enum Einheit { ANZAHL, STRECKE, ZEIT, SCHADEN }

    private record Art(String label, Einheit einheit) {}

    /** Bekannte Minecraft-Statistiken mit deutschem Namen, in dieser Reihenfolge. Unbekannte (auch von Mods) folgen danach. */
    private static final Map<String, Art> ARTEN = new LinkedHashMap<>();

    private static void art(String key, String label, Einheit e) {
        ARTEN.put("minecraft:" + key, new Art(label, e));
    }

    static {
        Einheit Z = Einheit.ZEIT, S = Einheit.STRECKE, D = Einheit.SCHADEN, A = Einheit.ANZAHL;
        art("play_time", "Spielzeit (Minecraft)", Z);
        art("total_world_time", "Zeit in der Welt", Z);
        art("time_since_death", "Zeit seit dem letzten Tod", Z);
        art("time_since_rest", "Zeit seit dem letzten Schlaf", Z);
        art("sneak_time", "Zeit geschlichen", Z);
        art("deaths", "Tode", A);
        art("player_kills", "Spieler getötet", A);
        art("mob_kills", "Mobs getötet", A);
        art("damage_dealt", "Schaden ausgeteilt (Herzen)", D);
        art("damage_taken", "Schaden erlitten (Herzen)", D);
        art("damage_blocked_by_shield", "Mit Schild abgewehrt (Herzen)", D);
        art("damage_absorbed", "Schaden absorbiert (Herzen)", D);
        art("damage_resisted", "Schaden widerstanden (Herzen)", D);
        art("damage_dealt_absorbed", "Ausgeteilt, absorbiert (Herzen)", D);
        art("damage_dealt_resisted", "Ausgeteilt, widerstanden (Herzen)", D);
        art("walk_one_cm", "Gelaufen", S);
        art("sprint_one_cm", "Gesprintet", S);
        art("crouch_one_cm", "Geschlichen", S);
        art("swim_one_cm", "Geschwommen", S);
        art("walk_on_water_one_cm", "Auf dem Wasser gelaufen", S);
        art("walk_under_water_one_cm", "Unter Wasser gelaufen", S);
        art("climb_one_cm", "Geklettert", S);
        art("fall_one_cm", "Gefallen", S);
        art("fly_one_cm", "Geflogen", S);
        art("aviate_one_cm", "Mit Elytren geflogen", S);
        art("boat_one_cm", "Mit dem Boot gefahren", S);
        art("minecart_one_cm", "Mit der Lore gefahren", S);
        art("horse_one_cm", "Geritten", S);
        art("pig_one_cm", "Auf dem Schwein geritten", S);
        art("strider_one_cm", "Auf dem Schreiter geritten", S);
        art("jump", "Sprünge", A);
        art("drop", "Gegenstände fallen gelassen", A);
        art("fish_caught", "Fische gefangen", A);
        art("animals_bred", "Tiere gezüchtet", A);
        art("traded_with_villager", "Mit Dorfbewohnern gehandelt", A);
        art("talked_to_villager", "Mit Dorfbewohnern gesprochen", A);
        art("enchant_item", "Gegenstände verzaubert", A);
        art("sleep_in_bed", "Im Bett geschlafen", A);
        art("raid_trigger", "Überfälle ausgelöst", A);
        art("raid_win", "Überfälle gewonnen", A);
        art("bell_ring", "Glocken geläutet", A);
        art("eat_cake_slice", "Kuchenstücke gegessen", A);
        art("open_chest", "Truhen geöffnet", A);
        art("trigger_trapped_chest", "Redstonetruhen ausgelöst", A);
        art("open_enderchest", "Endertruhen geöffnet", A);
        art("open_barrel", "Fässer geöffnet", A);
        art("open_shulker_box", "Shulkerkisten geöffnet", A);
        art("inspect_hopper", "Trichter untersucht", A);
        art("inspect_dropper", "Spender untersucht", A);
        art("inspect_dispenser", "Werfer untersucht", A);
        art("interact_with_crafting_table", "Werkbank benutzt", A);
        art("interact_with_furnace", "Ofen benutzt", A);
        art("interact_with_blast_furnace", "Schmelzofen benutzt", A);
        art("interact_with_smoker", "Räucherofen benutzt", A);
        art("interact_with_campfire", "Lagerfeuer benutzt", A);
        art("interact_with_anvil", "Amboss benutzt", A);
        art("interact_with_grindstone", "Schleifstein benutzt", A);
        art("interact_with_smithing_table", "Schmiedetisch benutzt", A);
        art("interact_with_stonecutter", "Steinsäge benutzt", A);
        art("interact_with_loom", "Webstuhl benutzt", A);
        art("interact_with_cartography_table", "Kartentisch benutzt", A);
        art("interact_with_lectern", "Lesepult benutzt", A);
        art("interact_with_beacon", "Leuchtfeuer benutzt", A);
        art("interact_with_brewingstand", "Braustand benutzt", A);
        art("fill_cauldron", "Kessel gefüllt", A);
        art("use_cauldron", "Wasser aus Kessel genommen", A);
        art("clean_armor", "Rüstung gewaschen", A);
        art("clean_banner", "Banner gewaschen", A);
        art("clean_shulker_box", "Shulkerkisten gewaschen", A);
        art("pot_flower", "Blumen eingepflanzt", A);
        art("play_noteblock", "Notenblöcke gespielt", A);
        art("tune_noteblock", "Notenblöcke gestimmt", A);
        art("play_record", "Schallplatten abgespielt", A);
        art("target_hit", "Zielblöcke getroffen", A);
        art("leave_game", "Spiel verlassen", A);
    }

    /** Listen: Kategorie in der Statistikdatei, Ueberschrift, Art der Namen (Block, Item oder Kreatur). */
    private static final String[][] LISTEN = {
            {"minecraft:mined", "Abgebaute Blöcke", "block"},
            {"minecraft:used", "Benutzt und gesetzt", "item"},
            {"minecraft:crafted", "Hergestellt", "item"},
            {"minecraft:picked_up", "Aufgehoben", "item"},
            {"minecraft:dropped", "Fallen gelassen", "item"},
            {"minecraft:broken", "Verbraucht (kaputt)", "item"},
            {"minecraft:killed", "Getötete Kreaturen", "entity"},
            {"minecraft:killed_by", "Getötet von", "entity"},
    };

    private record Datei(long geaendert, JsonObject stats) {}

    private static final Map<UUID, Datei> CACHE = new HashMap<>();
    /** Letzter bekannter Kontostand (Money for Everyone kennt nur Spieler, die online sind). */
    static final Map<UUID, Double> KONTO = new HashMap<>();

    /** "stats"-Objekt der Statistikdatei (online wird erst gespeichert, damit es aktuell ist). */
    static JsonObject stats(MinecraftServer server, UUID id, ServerPlayer online) {
        if (online != null) {
            try {
                online.getStats().save();
            } catch (RuntimeException e) {
                CrownsCore.LOGGER.debug("Tabelle: Statistik von {} nicht gespeichert: {}", id, e.toString());
            }
            try {
                KONTO.put(id, de.niklasmetzger.crownscore.economy.Economy.get().balance(online));
            } catch (RuntimeException ignored) {
            }
        }
        File f = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json").toFile();
        if (!f.isFile()) return new JsonObject();
        Datei c = CACHE.get(id);
        if (c != null && c.geaendert() == f.lastModified()) return c.stats();
        JsonObject s = new JsonObject();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(f.toPath())).getAsJsonObject();
            if (root.has("stats")) s = root.getAsJsonObject("stats");
        } catch (Exception e) {
            CrownsCore.LOGGER.debug("Tabelle: Statistik {} nicht lesbar: {}", f, e.toString());
        }
        CACHE.put(id, new Datei(f.lastModified(), s));
        return s;
    }

    private static long wert(JsonObject stats, String kategorie, String key) {
        JsonObject k = stats.has(kategorie) ? stats.getAsJsonObject(kategorie) : null;
        return k != null && k.has(key) ? k.get(key).getAsLong() : 0;
    }

    private static long summe(JsonObject stats, String kategorie) {
        JsonObject k = stats.has(kategorie) ? stats.getAsJsonObject(kategorie) : null;
        long s = 0;
        if (k != null) for (Map.Entry<String, JsonElement> e : k.entrySet()) s += e.getValue().getAsLong();
        return s;
    }

    /** Gesamte Strecke aller Fortbewegungsarten in Zentimetern. */
    private static long strecke(JsonObject stats) {
        JsonObject k = stats.has("minecraft:custom") ? stats.getAsJsonObject("minecraft:custom") : null;
        long s = 0;
        if (k != null) for (Map.Entry<String, JsonElement> e : k.entrySet()) if (e.getKey().endsWith("_one_cm")) s += e.getValue().getAsLong();
        return s;
    }

    static String km(long cm) {
        return String.format(Locale.GERMANY, "%,.2f km", cm / 100000.0);
    }

    static String hm(long ticks) {
        long m = ticks / 20 / 60;
        return m / 60 + "h " + String.format("%02d", m % 60) + "m";
    }

    private static String format(long v, Einheit e) {
        return switch (e) {
            case STRECKE -> km(v);
            case ZEIT -> hm(v);
            case SCHADEN -> String.format(Locale.GERMANY, "%,.1f", v / 20.0);
            case ANZAHL -> String.format(Locale.GERMANY, "%,d", v);
        };
    }

    private static String lesbar(String key) {
        String k = key.startsWith("minecraft:") ? key.substring(10) : key;
        k = k.replace("_one_cm", "").replace('_', ' ');
        return k.isEmpty() ? key : Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }

    private static String name(String id, String typ) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return lesbar(id);
        try {
            String n = switch (typ) {
                case "entity" -> BuiltInRegistries.ENTITY_TYPE.containsKey(rl) ? BuiltInRegistries.ENTITY_TYPE.get(rl).getDescription().getString() : null;
                case "block" -> BuiltInRegistries.BLOCK.containsKey(rl) ? BuiltInRegistries.BLOCK.get(rl).getName().getString() : null;
                default -> BuiltInRegistries.ITEM.containsKey(rl) ? BuiltInRegistries.ITEM.get(rl).getDescription().getString() : null;
            };
            if (n != null && !n.isBlank() && !n.contains(".")) return n;
        } catch (RuntimeException ignored) {
        }
        return lesbar(id);
    }

    private static JsonArray zeile(String label, String wert) {
        JsonArray a = new JsonArray();
        a.add(label);
        a.add(wert);
        return a;
    }

    /**
     * Fuer die Zeitung: Rohwerte eines Spielers (Spielzeit in Ticks, Strecke in cm) und die Listen abgebaut,
     * hergestellt und getoetet, damit sich die Unterschiede zur letzten Ausgabe berechnen lassen.
     */
    public static JsonObject zeitung(MinecraftServer server, UUID id, ServerPlayer online) {
        JsonObject s = stats(server, id, online);
        JsonObject u = new JsonObject();
        u.addProperty("spielzeit", wert(s, "minecraft:custom", "minecraft:play_time"));
        u.addProperty("tode", wert(s, "minecraft:custom", "minecraft:deaths"));
        u.addProperty("spielerGetoetet", wert(s, "minecraft:custom", "minecraft:player_kills"));
        u.addProperty("kreaturen", summe(s, "minecraft:killed"));
        u.addProperty("abgebaut", summe(s, "minecraft:mined"));
        u.addProperty("hergestellt", summe(s, "minecraft:crafted"));
        u.addProperty("benutzt", summe(s, "minecraft:used"));
        u.addProperty("strecke", strecke(s));
        u.addProperty("fische", wert(s, "minecraft:custom", "minecraft:fish_caught"));
        u.addProperty("handel", wert(s, "minecraft:custom", "minecraft:traded_with_villager"));
        u.addProperty("gezuechtet", wert(s, "minecraft:custom", "minecraft:animals_bred"));
        for (String k : new String[]{"minecraft:mined", "minecraft:crafted", "minecraft:killed"}) {
            if (s.has(k)) u.add(k, s.get(k).deepCopy());
        }
        return u;
    }

    /** Lesbarer Name eines Blocks, Items oder Wesens (typ "block", "item", "entity"). */
    public static String anzeigename(String id, String typ) {
        return name(id, typ);
    }

    /** Zahlen fuer Uebersicht und Ranglisten. */
    static void zahlen(JsonObject u, JsonObject stats, UUID id) {
        u.addProperty("strecke", Math.round(strecke(stats) / 1000.0) / 100.0);
        u.addProperty("abgebaut", summe(stats, "minecraft:mined"));
        u.addProperty("hergestellt", summe(stats, "minecraft:crafted"));
        u.addProperty("gesetzt", summe(stats, "minecraft:used"));
        u.addProperty("kreaturen", summe(stats, "minecraft:killed"));
        u.addProperty("fische", wert(stats, "minecraft:custom", "minecraft:fish_caught"));
        u.addProperty("handel", wert(stats, "minecraft:custom", "minecraft:traded_with_villager"));
        u.addProperty("gezuechtet", wert(stats, "minecraft:custom", "minecraft:animals_bred"));
        u.addProperty("schaden", Math.round(wert(stats, "minecraft:custom", "minecraft:damage_dealt") / 2.0) / 10.0);
        u.addProperty("spruenge", wert(stats, "minecraft:custom", "minecraft:jump"));
        u.addProperty("boot", Math.round(wert(stats, "minecraft:custom", "minecraft:boat_one_cm") / 1000.0) / 100.0);
        Double k = KONTO.get(id);
        u.addProperty("konto", k == null ? -1 : Math.round(k * 100) / 100.0);
    }

    /** Alle Statistiken fuer das Blatt eines Spielers. */
    static JsonObject blatt(MinecraftServer server, UUID id, JsonObject stats) {
        JsonObject o = new JsonObject();
        CrownsData d = CrownsData.get(server);
        Nation n = d.nationOf(id);

        JsonArray crowns = new JsonArray();
        Double k = KONTO.get(id);
        crowns.add(zeile("Kontostand", k == null ? "unbekannt (war noch nicht online)" : Msg.money(k)));
        if (n != null) {
            crowns.add(zeile("Staatskasse " + n.name, Msg.money(d.treasury(n.key()).stand)));
            crowns.add(zeile("Mitglieder der Nation", String.valueOf(n.mitglieder.size())));
            crowns.add(zeile("Länder der Nation", String.valueOf(n.laender.size())));
            crowns.add(zeile("Städte der Nation", String.valueOf(d.staedte.stream().filter(s -> n.key().equals(s.nation)).count())));
            crowns.add(zeile("Laufende Kriege der Nation", String.valueOf(d.activeWarsOf(n.key()).size())));
            crowns.add(zeile("Börsengebühr der Nation", Msg.money(de.niklasmetzger.crownscore.boerse.BoerseService.gebuehrSatz(server, n.key())) + " %"));
        }
        crowns.add(zeile("Städte gegründet", String.valueOf(d.staedte.stream().filter(s -> id.equals(s.von)).count())));
        try {
            var bd = de.niklasmetzger.crownscore.boerse.BoerseData.get(server);
            String konto = "p:" + id;
            crowns.add(zeile("Offene Börsenaufträge", String.valueOf(bd.auftraege.values().stream().filter(a -> konto.equals(a.konto)).count())));
            crowns.add(zeile("Im Abholfach (Stück)", String.valueOf(bd.abholfach.getOrDefault(konto, List.of()).stream().mapToLong(x -> x.anzahl).sum())));
        } catch (RuntimeException ignored) {
        }
        crowns.add(zeile("Discord verknüpft", d.discord.containsValue(id) ? "ja" : "nein"));
        crowns.add(zeile("Richter", de.niklasmetzger.crownscore.gericht.GerichtData.get(server).richter.contains(id) ? "ja" : "nein"));
        o.add("crowns", crowns);

        JsonArray mc = new JsonArray();
        mc.add(zeile("Strecke gesamt", km(strecke(stats))));
        JsonObject custom = stats.has("minecraft:custom") ? stats.getAsJsonObject("minecraft:custom") : new JsonObject();
        for (Map.Entry<String, Art> e : ARTEN.entrySet()) {
            if (custom.has(e.getKey())) mc.add(zeile(e.getValue().label(), format(custom.get(e.getKey()).getAsLong(), e.getValue().einheit())));
        }
        List<String> rest = new ArrayList<>();
        for (String key : custom.keySet()) if (!ARTEN.containsKey(key)) rest.add(key);
        rest.sort(null);
        for (String key : rest) {
            long v = custom.get(key).getAsLong();
            mc.add(zeile(lesbar(key), key.endsWith("_one_cm") ? km(v) : key.contains("time") ? hm(v) : format(v, Einheit.ANZAHL)));
        }
        o.add("minecraft", mc);

        JsonArray listen = new JsonArray();
        for (String[] l : LISTEN) {
            JsonObject kat = stats.has(l[0]) ? stats.getAsJsonObject(l[0]) : new JsonObject();
            List<Map.Entry<String, JsonElement>> eintraege = new ArrayList<>(kat.entrySet());
            eintraege.sort((x, y) -> Long.compare(y.getValue().getAsLong(), x.getValue().getAsLong()));
            JsonObject liste = new JsonObject();
            liste.addProperty("titel", l[1]);
            liste.addProperty("summe", summe(stats, l[0]));
            liste.addProperty("arten", eintraege.size());
            JsonArray top = new JsonArray();
            for (int i = 0; i < Math.min(15, eintraege.size()); i++) {
                JsonArray z = new JsonArray();
                z.add(name(eintraege.get(i).getKey(), l[2]));
                z.add(eintraege.get(i).getValue().getAsLong());
                top.add(z);
            }
            liste.add("top", top);
            listen.add(liste);
        }
        o.add("listen", listen);
        return o;
    }
}
