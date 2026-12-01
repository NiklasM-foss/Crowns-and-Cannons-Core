package de.niklasmetzger.crownscore.zeitung;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.niklasmetzger.crownscore.CrownsCore;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Schreibt eine Ausgabe: mit Schluessel ueber ein Sprachmodell bei NVIDIA NIM (OpenAI-kompatible Schnittstelle), sonst
 * oder wenn das Modell nicht antwortet eine schlichte Ausgabe direkt aus den Fakten. Laeuft nicht auf dem Server-Thread.
 *
 * Ergebnis (JSON): schlagzeile, unterzeile, artikel [{rubrik, titel, text, foto}], kurz [..], modell.
 */
final class ZeitungNim {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    record Foto(String id, String anlass, String unterschrift, String fotograf, String ort, boolean kamera) {}

    private ZeitungNim() {}

    static JsonObject schreiben(String zeitung, String datum, int nr, List<ZeitungFakten.Fakt> fakten, List<Foto> fotos,
                                String url, String modell, String schluessel) {
        if (schluessel != null && !schluessel.isBlank() && !fakten.isEmpty()) {
            for (int versuch = 0; versuch < 2; versuch++) {
                try {
                    JsonObject o = fragen(zeitung, datum, nr, fakten, fotos, url, modell, schluessel.trim());
                    if (o != null) {
                        o.addProperty("modell", modell);
                        return pruefen(o, fotos);
                    }
                } catch (Exception e) {
                    CrownsCore.LOGGER.warn("Zeitung: Sprachmodell nicht erreichbar ({}), Versuch {}", e.toString(), versuch + 1);
                }
            }
            CrownsCore.LOGGER.warn("Zeitung: schreibe die Ausgabe ohne Sprachmodell");
        }
        return schlicht(fakten, fotos);
    }

    static String anweisung(String zeitung) {
        return "Du bist die Redaktion der Tageszeitung \"" + zeitung + "\" eines deutschen Minecraft-Rollenspielservers. Auf dem Server gibt es "
                + "Nationen mit Staatschefs, Städte, Kriege und Besetzungen, eine Warenbörse, Wahlen, ein Parlament und ein Gericht. "
                + "Du bekommst eine Liste von Fakten seit der letzten Ausgabe und eine Liste von Fotos. Schreibe daraus eine lebendige Ausgabe "
                + "auf Deutsch im Ton einer Lokalzeitung, gern mit etwas Witz, aber respektvoll gegenüber allen Spielern.\n"
                + "Regeln:\n"
                + "- Verwende nur die gelieferten Fakten. Erfinde keine Ereignisse, Zahlen, Zitate oder Namen.\n"
                + "- Spielernamen genau so schreiben wie geliefert.\n"
                + "- 3 bis 7 Artikel, wichtigste zuerst. Jeder Artikel 50 bis 160 Wörter, mit Überschrift und einer Rubrik aus: "
                + "Politik, Krieg, Wirtschaft, Gericht, Gesellschaft, Rekorde.\n"
                + "- Kleinere Fakten als Kurzmeldungen (je ein Satz), höchstens 8.\n"
                + "- Ein Foto kommt höchstens zu einem Artikel, nur wenn es zum Thema passt (Feld foto = ID des Fotos, sonst leer).\n"
                + "- Keine Gedankenstriche, keine Emojis, kein Markdown.\n"
                + "Antworte ausschließlich mit JSON in genau diesem Format:\n"
                + "{\"schlagzeile\":\"...\",\"unterzeile\":\"...\",\"artikel\":[{\"rubrik\":\"...\",\"titel\":\"...\",\"text\":\"...\",\"foto\":\"\"}],"
                + "\"kurz\":[\"...\"]}";
    }

    static String eingabe(String datum, int nr, List<ZeitungFakten.Fakt> fakten, List<Foto> fotos) {
        StringBuilder sb = new StringBuilder("Ausgabe Nr. " + nr + " vom " + datum + ".\n\nFakten (Rubrik, Wichtigkeit 1 bis 5):\n");
        List<ZeitungFakten.Fakt> l = new ArrayList<>(fakten);
        l.sort((a, b) -> Integer.compare(b.gewicht(), a.gewicht()));
        int n = 0;
        for (ZeitungFakten.Fakt f : l) {
            if (++n > 120) break;
            sb.append("- [").append(f.rubrik()).append(", ").append(f.gewicht()).append("] ").append(kuerzen(f.text(), 400)).append('\n');
        }
        sb.append("\nFotos:\n");
        if (fotos.isEmpty()) sb.append("(keine)\n");
        for (Foto f : fotos) {
            sb.append("- ID ").append(f.id()).append(": ").append(f.kamera() ? "Pressefoto von " + f.fotograf() : "Foto von " + f.fotograf())
                    .append(f.ort().isEmpty() ? "" : ", aufgenommen bei " + f.ort())
                    .append(f.anlass().isEmpty() ? "" : ", Anlass: " + f.anlass())
                    .append(f.unterschrift().isEmpty() ? "" : ", Bildunterschrift des Fotografen: \"" + f.unterschrift() + "\"").append('\n');
        }
        return sb.toString();
    }

    private static JsonObject fragen(String zeitung, String datum, int nr, List<ZeitungFakten.Fakt> fakten, List<Foto> fotos,
                                     String url, String modell, String schluessel) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("model", modell);
        body.addProperty("temperature", 0.7);
        body.addProperty("max_tokens", 4000);
        JsonArray msgs = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", anweisung(zeitung));
        msgs.add(sys);
        JsonObject user = new JsonObject();
        user.addProperty("role", "user");
        user.addProperty("content", eingabe(datum, nr, fakten, fotos));
        msgs.add(user);
        body.add("messages", msgs);
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(180))
                .header("Authorization", "Bearer " + schluessel)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() != 200) {
            CrownsCore.LOGGER.warn("Zeitung: Sprachmodell antwortet mit {}: {}", res.statusCode(), kuerzen(res.body(), 300));
            return null;
        }
        JsonObject r = JsonParser.parseString(res.body()).getAsJsonObject();
        String text = r.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString();
        return json(text);
    }

    /** JSON aus der Antwort holen (auch wenn das Modell Text oder Codeblock drumherum schreibt). */
    static JsonObject json(String text) {
        if (text == null) return null;
        String t = text;
        int think = t.lastIndexOf("</think>");
        if (think >= 0) t = t.substring(think + 8);
        int a = t.indexOf('{'), b = t.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            JsonElement e = JsonParser.parseString(t.substring(a, b + 1));
            return e.isJsonObject() && e.getAsJsonObject().has("artikel") ? e.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Antwort bereinigen: Pflichtfelder, keine unbekannten oder doppelten Fotos, Laengen begrenzen. */
    static JsonObject pruefen(JsonObject o, List<Foto> fotos) {
        Set<String> erlaubt = new LinkedHashSet<>();
        for (Foto f : fotos) erlaubt.add(f.id());
        JsonObject out = new JsonObject();
        out.addProperty("schlagzeile", kuerzen(text(o, "schlagzeile", "Neues vom Server"), 140));
        out.addProperty("unterzeile", kuerzen(text(o, "unterzeile", ""), 240));
        JsonArray artikel = new JsonArray();
        Set<String> benutzt = new LinkedHashSet<>();
        if (o.has("artikel") && o.get("artikel").isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray("artikel")) {
                if (!e.isJsonObject() || artikel.size() >= 10) continue;
                JsonObject a = e.getAsJsonObject();
                JsonObject x = new JsonObject();
                x.addProperty("rubrik", kuerzen(text(a, "rubrik", "Gesellschaft"), 30));
                x.addProperty("titel", kuerzen(text(a, "titel", ""), 140));
                x.addProperty("text", kuerzen(text(a, "text", ""), 2500));
                String foto = text(a, "foto", "");
                x.addProperty("foto", erlaubt.contains(foto) && benutzt.add(foto) ? foto : "");
                if (!x.get("text").getAsString().isBlank()) artikel.add(x);
            }
        }
        out.add("artikel", artikel);
        JsonArray kurz = new JsonArray();
        if (o.has("kurz") && o.get("kurz").isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray("kurz")) {
                if (e.isJsonPrimitive() && kurz.size() < 10) kurz.add(kuerzen(e.getAsString(), 300));
            }
        }
        out.add("kurz", kurz);
        // Fotos, die kein Artikel nimmt, kommen in die Bildergalerie
        JsonArray galerie = new JsonArray();
        for (String id : erlaubt) if (!benutzt.contains(id)) galerie.add(id);
        out.add("galerie", galerie);
        if (o.has("modell")) out.add("modell", o.get("modell"));
        return out;
    }

    private static String text(JsonObject o, String k, String def) {
        if (!o.has(k) || o.get(k).isJsonNull()) return def;
        try {
            return o.get(k).getAsString().replace('—', ',').replace('–', ',').trim();
        } catch (RuntimeException e) {
            return def;
        }
    }

    /** Ohne Sprachmodell: je Rubrik ein Artikel aus den Fakten, Kleinkram als Kurzmeldung. */
    static JsonObject schlicht(List<ZeitungFakten.Fakt> fakten, List<Foto> fotos) {
        Map<String, List<ZeitungFakten.Fakt>> je = new LinkedHashMap<>();
        List<ZeitungFakten.Fakt> l = new ArrayList<>(fakten);
        l.sort((a, b) -> Integer.compare(b.gewicht(), a.gewicht()));
        for (ZeitungFakten.Fakt f : l) je.computeIfAbsent(f.rubrik(), k -> new ArrayList<>()).add(f);
        JsonObject o = new JsonObject();
        o.addProperty("schlagzeile", l.isEmpty() ? "Ein ruhiger Tag" : schlagzeile(l.get(0).text()));
        o.addProperty("unterzeile", "Alles, was seit der letzten Ausgabe passiert ist");
        JsonArray artikel = new JsonArray();
        JsonArray kurz = new JsonArray();
        String[] titel = {"Politik", "Aus der Politik", "Krieg", "Von der Front", "Gericht", "Aus dem Gericht", "Wirtschaft", "Wirtschaft und Börse",
                "Rekorde", "Rekorde des Tages", "Gesellschaft", "Aus dem Land"};
        for (int i = 0; i < titel.length; i += 2) {
            List<ZeitungFakten.Fakt> x = je.remove(titel[i]);
            if (x == null || x.isEmpty()) continue;
            if (x.size() == 1 && x.get(0).gewicht() < 3) {
                kurz.add(x.get(0).text());
                continue;
            }
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < Math.min(12, x.size()); k++) {
                String t = x.get(k).text();
                sb.append(t).append(t.endsWith(".") || t.endsWith("!") || t.endsWith("?") ? " " : ". ");
            }
            JsonObject a = new JsonObject();
            a.addProperty("rubrik", titel[i]);
            a.addProperty("titel", titel[i + 1]);
            a.addProperty("text", sb.toString().trim());
            a.addProperty("foto", "");
            artikel.add(a);
        }
        for (List<ZeitungFakten.Fakt> rest : je.values()) for (ZeitungFakten.Fakt f : rest) if (kurz.size() < 10) kurz.add(f.text());
        // Fotos: zum Artikel passender Rubrik, sonst Galerie
        JsonArray galerie = new JsonArray();
        for (Foto f : fotos) {
            boolean platz = false;
            for (JsonElement e : artikel) {
                JsonObject a = e.getAsJsonObject();
                if (!a.get("foto").getAsString().isEmpty()) continue;
                String r = a.get("rubrik").getAsString();
                if (f.anlass().toLowerCase().contains(r.toLowerCase())) {
                    a.addProperty("foto", f.id());
                    platz = true;
                    break;
                }
            }
            if (!platz) galerie.add(f.id());
        }
        o.add("artikel", artikel);
        o.add("kurz", kurz);
        o.add("galerie", galerie);
        o.addProperty("modell", "");
        return o;
    }

    /** Erster Satz, hoechstens etwa 80 Zeichen, an einer Wortgrenze gekuerzt. */
    static String schlagzeile(String t) {
        String s = t.trim();
        int punkt = s.indexOf(". ");
        if (punkt > 15) s = s.substring(0, punkt);
        if (s.length() <= 80) return s;
        int cut = s.lastIndexOf(' ', 80);
        return s.substring(0, cut > 30 ? cut : 80) + " …";
    }

    static String kuerzen(String s, int n) {
        return s == null ? "" : s.length() <= n ? s : s.substring(0, n - 1) + "…";
    }
}
