package de.niklasmetzger.crownscore.zeitung;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.niklasmetzger.crownscore.activity.TabelleStatistik;
import de.niklasmetzger.crownscore.boerse.BoerseData;
import de.niklasmetzger.crownscore.data.ActivityRecord;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import de.niklasmetzger.crownscore.data.Stadt;
import de.niklasmetzger.crownscore.data.War;
import de.niklasmetzger.crownscore.treasury.TreasuryService;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sammelt die Fakten fuer eine Ausgabe: alle Meldungen seit der letzten Ausgabe und alles, was sich still geaendert
 * hat (Statistiken der Spieler, Mitglieder, Staatskassen und Staedte der Nationen, Boersengeschaefte, Aufenthaltsorte).
 * Dafuer wird bei jeder Ausgabe ein Schnappschuss gespeichert und mit dem vorigen verglichen.
 */
final class ZeitungFakten {
    /** Ein Fakt fuer die Redaktion. gewicht: je hoeher, desto eher auf die Titelseite. */
    record Fakt(String rubrik, String text, int gewicht) {}

    record Ergebnis(List<Fakt> fakten, String schnappschuss, List<String[]> zahlen) {}

    private ZeitungFakten() {}

    /** Auf dem Server-Thread: Fakten und neuen Schnappschuss. */
    static Ergebnis sammeln(MinecraftServer server, ZeitungData z) {
        CrownsData d = CrownsData.get(server);
        List<Fakt> f = new ArrayList<>();
        List<String[]> zahlen = new ArrayList<>();
        // Meldungen (doppelte nur einmal)
        Set<String> gesehen = new LinkedHashSet<>();
        for (ZeitungData.Meldung m : z.meldungen) {
            String t = m.text().replaceAll("§.", "").replaceAll("[*_`]", "").replaceAll(":[a-z_]+:", "").trim();
            if (t.isEmpty() || !gesehen.add(t)) continue;
            f.add(new Fakt(m.rubrik(), t, gewicht(m.rubrik())));
        }
        JsonObject jetzt = schnappschuss(server, d);
        JsonObject vorher = null;
        try {
            if (!z.schnappschuss.isBlank()) vorher = JsonParser.parseString(z.schnappschuss).getAsJsonObject();
        } catch (RuntimeException ignored) {
        }
        if (vorher != null) {
            spieler(vorher, jetzt, f, zahlen);
            nationen(vorher, jetzt, f);
        } else {
            f.add(new Fakt("Gesellschaft", "Dies ist die erste Ausgabe der Zeitung auf diesem Server.", 3));
        }
        boerse(server, z.letzteAusgabe, f, zahlen);
        orte(z, f);
        // Laufende Kriege
        for (War w : d.wars) {
            if (!w.aktiv) continue;
            f.add(new Fakt("Krieg", "Laufender Konflikt: " + d.anzeige(w.angreifer) + " gegen " + d.anzeige(w.verteidiger) + " (" + w.art + ")"
                    + (w.grund.isBlank() ? "" : ", Grund: " + w.grund), 2));
        }
        zahlen.add(0, new String[]{"Nationen", String.valueOf(d.nations.values().stream().filter(Nation::gespielt).count())});
        zahlen.add(1, new String[]{"Städte", String.valueOf(d.staedte.stream().filter(s -> s.bestaetigt).count())});
        return new Ergebnis(f, jetzt.toString(), zahlen);
    }

    static int gewicht(String rubrik) {
        return switch (rubrik) {
            case "Krieg", "Gericht", "Politik" -> 5;
            case "Wirtschaft" -> 3;
            default -> 2;
        };
    }

    /** Stand jetzt: Spieler (die in den letzten 30 Tagen da waren) und Nationen. */
    static JsonObject schnappschuss(MinecraftServer server, CrownsData d) {
        JsonObject o = new JsonObject();
        JsonObject sp = new JsonObject();
        long grenze = de.niklasmetzger.crownscore.util.TimeUtil.now() - 30L * 24 * 3_600_000;
        Set<UUID> ids = new LinkedHashSet<>();
        for (Map.Entry<UUID, ActivityRecord> e : d.activity.entrySet()) if (e.getValue().zuletztOnline >= grenze) ids.add(e.getKey());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) ids.add(p.getUUID());
        for (UUID id : ids) {
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            JsonObject u = TabelleStatistik.zeitung(server, id, online);
            u.addProperty("name", online != null ? online.getGameProfile().getName() : de.niklasmetzger.crownscore.util.Names.of(server, id));
            sp.add(id.toString(), u);
        }
        o.add("spieler", sp);
        JsonObject na = new JsonObject();
        for (Nation n : d.nations.values()) {
            JsonObject x = new JsonObject();
            x.addProperty("name", n.name);
            x.addProperty("chef", n.chef == null ? "" : de.niklasmetzger.crownscore.util.Names.of(server, n.chef));
            com.google.gson.JsonArray m = new com.google.gson.JsonArray();
            for (String s : n.mitglieder.values()) m.add(s);
            x.add("mitglieder", m);
            x.addProperty("kasse", TreasuryService.stand(d, n.key()));
            int st = 0;
            for (Stadt s : d.staedte) if (s.bestaetigt && n.key().equals(s.nation)) st++;
            x.addProperty("staedte", st);
            x.addProperty("laender", n.laender.size());
            na.add(n.key(), x);
        }
        o.add("nationen", na);
        return o;
    }

    private static long l(JsonObject o, String k) {
        return o != null && o.has(k) ? o.get(k).getAsLong() : 0;
    }

    private static void spieler(JsonObject vorher, JsonObject jetzt, List<Fakt> f, List<String[]> zahlen) {
        JsonObject a = vorher.getAsJsonObject("spieler"), b = jetzt.getAsJsonObject("spieler");
        if (a == null || b == null) return;
        record Delta(String name, long wert, String detail) {}
        Map<String, List<Delta>> je = new LinkedHashMap<>();
        long spielzeit = 0;
        int aktiv = 0;
        List<String> neu = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : b.entrySet()) {
            JsonObject jetztU = e.getValue().getAsJsonObject();
            String name = jetztU.get("name").getAsString();
            JsonObject vorU = a.has(e.getKey()) ? a.getAsJsonObject(e.getKey()) : null;
            if (vorU == null) {
                if (l(jetztU, "spielzeit") > 0) neu.add(name);
                vorU = new JsonObject();
            }
            long dz = l(jetztU, "spielzeit") - l(vorU, "spielzeit");
            if (dz > 20 * 60) aktiv++;
            spielzeit += Math.max(0, dz);
            for (String k : new String[]{"spielzeit", "abgebaut", "hergestellt", "kreaturen", "strecke", "tode", "spielerGetoetet", "fische", "handel",
                    "gezuechtet", "benutzt"}) {
                long dv = l(jetztU, k) - l(vorU, k);
                if (dv <= 0) continue;
                String detail = switch (k) {
                    case "abgebaut" -> spitze(vorU, jetztU, "minecraft:mined", "block");
                    case "hergestellt" -> spitze(vorU, jetztU, "minecraft:crafted", "item");
                    case "kreaturen" -> spitze(vorU, jetztU, "minecraft:killed", "entity");
                    default -> "";
                };
                je.computeIfAbsent(k, x -> new ArrayList<>()).add(new Delta(name, dv, detail));
            }
        }
        zahlen.add(new String[]{"Aktive Spieler", String.valueOf(aktiv)});
        zahlen.add(new String[]{"Gespielte Stunden", String.format(Locale.GERMANY, "%.1f", spielzeit / 20.0 / 3600)});
        if (!neu.isEmpty()) f.add(new Fakt("Gesellschaft", "Neu auf dem Server: " + String.join(", ", neu), 4));
        String[][] texte = {
                {"spielzeit", "Am längsten gespielt", "Stunden"},
                {"abgebaut", "Die meisten Blöcke abgebaut", "Blöcke"},
                {"hergestellt", "Am meisten hergestellt", "Gegenstände"},
                {"kreaturen", "Die meisten Kreaturen erlegt", "Kreaturen"},
                {"strecke", "Am weitesten gereist", "km"},
                {"tode", "Am häufigsten gestorben", "Tode"},
                {"spielerGetoetet", "Die meisten Spieler besiegt", "Spieler"},
                {"fische", "Die meisten Fische gefangen", "Fische"},
                {"handel", "Am meisten mit Dorfbewohnern gehandelt", "Tauschgeschäfte"},
                {"gezuechtet", "Die meisten Tiere gezüchtet", "Tiere"}};
        for (String[] t : texte) {
            List<Delta> l = je.get(t[0]);
            if (l == null || l.isEmpty()) continue;
            l.sort((x, y) -> Long.compare(y.wert(), x.wert()));
            List<String> top = new ArrayList<>();
            long summe = 0;
            for (Delta x : l) summe += x.wert();
            for (int i = 0; i < Math.min(3, l.size()); i++) {
                Delta x = l.get(i);
                top.add(x.name() + " (" + format(t[0], x.wert()) + " " + t[2] + (x.detail().isEmpty() ? "" : ", vor allem " + x.detail()) + ")");
            }
            f.add(new Fakt("Rekorde", t[1] + " seit der letzten Ausgabe: " + String.join(", ", top) + ". Alle zusammen: " + format(t[0], summe) + " " + t[2] + ".",
                    t[0].equals("spielerGetoetet") ? 4 : 2));
        }
    }

    private static String format(String k, long v) {
        if (k.equals("spielzeit")) return String.format(Locale.GERMANY, "%.1f", v / 20.0 / 3600);
        if (k.equals("strecke")) return String.format(Locale.GERMANY, "%.1f", v / 100000.0);
        return String.format(Locale.GERMANY, "%,d", v);
    }

    /** Was in einer Liste (abgebaut usw.) am meisten dazugekommen ist, z.B. "1.200x Stein". */
    private static String spitze(JsonObject vor, JsonObject jetzt, String kat, String typ) {
        JsonObject a = vor.has(kat) ? vor.getAsJsonObject(kat) : new JsonObject();
        JsonObject b = jetzt.has(kat) ? jetzt.getAsJsonObject(kat) : null;
        if (b == null) return "";
        String best = null;
        long max = 0;
        for (Map.Entry<String, JsonElement> e : b.entrySet()) {
            long dv = e.getValue().getAsLong() - (a.has(e.getKey()) ? a.get(e.getKey()).getAsLong() : 0);
            if (dv > max) {
                max = dv;
                best = e.getKey();
            }
        }
        return best == null ? "" : String.format(Locale.GERMANY, "%,dx %s", max, TabelleStatistik.anzeigename(best, typ));
    }

    private static void nationen(JsonObject vorher, JsonObject jetzt, List<Fakt> f) {
        JsonObject a = vorher.getAsJsonObject("nationen"), b = jetzt.getAsJsonObject("nationen");
        if (a == null || b == null) return;
        for (Map.Entry<String, JsonElement> e : b.entrySet()) {
            JsonObject n = e.getValue().getAsJsonObject();
            String name = n.get("name").getAsString();
            if (!a.has(e.getKey())) {
                f.add(new Fakt("Politik", "Neue Nation gegründet: " + name + (n.get("chef").getAsString().isEmpty() ? "" : ", Staatschef " + n.get("chef").getAsString()), 5));
                continue;
            }
            JsonObject v = a.getAsJsonObject(e.getKey());
            Set<String> alt = new LinkedHashSet<>(), neu = new LinkedHashSet<>();
            for (JsonElement x : v.getAsJsonArray("mitglieder")) alt.add(x.getAsString());
            for (JsonElement x : n.getAsJsonArray("mitglieder")) neu.add(x.getAsString());
            List<String> dazu = new ArrayList<>(), weg = new ArrayList<>();
            for (String s : neu) if (!alt.contains(s)) dazu.add(s);
            for (String s : alt) if (!neu.contains(s)) weg.add(s);
            if (!dazu.isEmpty()) f.add(new Fakt("Politik", name + " hat neue Bürger: " + String.join(", ", dazu), 3));
            if (!weg.isEmpty()) f.add(new Fakt("Politik", name + " hat Bürger verloren: " + String.join(", ", weg), 3));
            String chefAlt = v.get("chef").getAsString(), chefNeu = n.get("chef").getAsString();
            if (!chefAlt.equals(chefNeu) && !chefNeu.isEmpty()) f.add(new Fakt("Politik", "Neuer Staatschef in " + name + ": " + chefNeu + " (vorher " + chefAlt + ")", 5));
            double kasse = n.get("kasse").getAsDouble() - v.get("kasse").getAsDouble();
            if (Math.abs(kasse) >= 1) {
                f.add(new Fakt("Wirtschaft", "Staatskasse von " + name + (kasse > 0 ? " wuchs um " : " schrumpfte um ") + Msg.money(Math.abs(kasse))
                        + " auf " + Msg.money(n.get("kasse").getAsDouble()), 2));
            }
            long st = n.get("staedte").getAsLong() - v.get("staedte").getAsLong();
            if (st != 0) f.add(new Fakt("Politik", name + (st > 0 ? " hat " + st + " neue Stadt" + (st > 1 ? "e" : "") : " hat " + (-st) + " Stadt" + (st < -1 ? "e" : "") + " verloren")
                    + ", jetzt " + n.get("staedte").getAsLong(), 4));
            long la = (n.has("laender") ? n.get("laender").getAsLong() : 0) - (v.has("laender") ? v.get("laender").getAsLong() : 0);
            if (la != 0) f.add(new Fakt("Krieg", name + (la > 0 ? " hat " + la + " Land/Länder dazugewonnen" : " hat " + (-la) + " Land/Länder verloren"), 4));
        }
        for (Map.Entry<String, JsonElement> e : a.entrySet()) {
            if (!b.has(e.getKey())) f.add(new Fakt("Politik", "Die Nation " + e.getValue().getAsJsonObject().get("name").getAsString() + " gibt es nicht mehr.", 5));
        }
    }

    private static void boerse(MinecraftServer server, long seit, List<Fakt> f, List<String[]> zahlen) {
        BoerseData b = BoerseData.get(server);
        double summe = 0;
        int anzahl = 0;
        BoerseData.Handel groesster = null;
        Map<String, double[]> je = new HashMap<>();
        Map<String, String> namen = new HashMap<>();
        for (BoerseData.Handel h : b.handel) {
            if (h.zeit <= seit) continue;
            anzahl++;
            double wert = h.stueckpreis * h.menge;
            summe += wert;
            if (groesster == null || wert > groesster.stueckpreis * groesster.menge) groesster = h;
            String name = de.niklasmetzger.crownscore.boerse.BoerseNetz.anzeige(h.proto).getString();
            namen.put(name, name);
            double[] x = je.computeIfAbsent(name, k -> new double[2]);
            x[0] += h.menge;
            x[1] += wert;
        }
        zahlen.add(new String[]{"Börsengeschäfte", String.valueOf(anzahl)});
        if (anzahl == 0) return;
        f.add(new Fakt("Wirtschaft", "An der Warenbörse wurden " + anzahl + " Geschäfte gegen Geld abgeschlossen, Umsatz " + Msg.money(summe) + ".", 3));
        if (groesster != null) {
            f.add(new Fakt("Wirtschaft", "Größtes Geschäft: " + groesster.verkaeufer + " verkaufte an " + groesster.kaeufer + " " + groesster.menge + "x "
                    + de.niklasmetzger.crownscore.boerse.BoerseNetz.anzeige(groesster.proto).getString() + " für " + Msg.money(groesster.stueckpreis * groesster.menge) + ".", 3));
        }
        List<Map.Entry<String, double[]>> l = new ArrayList<>(je.entrySet());
        l.sort((x, y) -> Double.compare(y.getValue()[1], x.getValue()[1]));
        List<String> top = new ArrayList<>();
        for (int i = 0; i < Math.min(5, l.size()); i++) {
            double[] x = l.get(i).getValue();
            top.add(l.get(i).getKey() + " (" + (long) x[0] + " Stück, im Schnitt " + Msg.money(x[1] / x[0]) + ")");
        }
        f.add(new Fakt("Wirtschaft", "Meistgehandelt: " + String.join(", ", top) + ".", 2));
    }

    private static void orte(ZeitungData z, List<Fakt> f) {
        if (z.orte.isEmpty()) return;
        List<Map.Entry<String, Integer>> l = new ArrayList<>(z.orte.entrySet());
        l.sort((x, y) -> Integer.compare(y.getValue(), x.getValue()));
        List<String> top = new ArrayList<>();
        for (int i = 0; i < Math.min(5, l.size()); i++) {
            top.add(l.get(i).getKey() + " (" + String.format(Locale.GERMANY, "%.1f", l.get(i).getValue() / 60.0) + " Spielerstunden)");
        }
        f.add(new Fakt("Gesellschaft", "Hier war am meisten los: " + String.join(", ", top) + ".", 2));
    }
}
