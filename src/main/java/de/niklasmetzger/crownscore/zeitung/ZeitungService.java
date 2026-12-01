package de.niklasmetzger.crownscore.zeitung;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsConfig;
import de.niklasmetzger.crownscore.config.CrownsGeheim;
import de.niklasmetzger.crownscore.data.ActivityRecord;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.discord.DiscordBot;
import de.niklasmetzger.crownscore.handel.Postfach;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Tageszeitung: sammelt alles, was passiert, schreibt einmal am Tag eine Ausgabe (mit Sprachmodell, sonst schlicht),
 * legt sie jedem Spieler als Gegenstand ins Postfach und veroeffentlicht sie im Discord.
 */
public final class ZeitungService {
    private static final ConcurrentLinkedQueue<ZeitungData.Meldung> NEU = new ConcurrentLinkedQueue<>();
    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN);
    private static volatile boolean laeuft;

    private ZeitungService() {}

    public static Path ordner(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("crownscore").resolve("zeitung");
    }

    public static void start(MinecraftServer server) {
        NEU.clear();
        laeuft = false;
        try {
            Files.createDirectories(ordner(server).resolve("ausgaben"));
            Files.createDirectories(ZeitungFotos.ordner(server));
        } catch (Exception e) {
            CrownsCore.LOGGER.warn("Zeitung: Ordner nicht angelegt: {}", e.toString());
        }
    }

    // ---------------------------------------------------------------- Meldungen sammeln

    /** Meldung fuer die naechste Ausgabe merken (von jedem Thread aus). rubrik null = aus dem Text raten. */
    public static void merken(String rubrik, String text) {
        if (text == null || text.isBlank()) return;
        String t = text.replaceAll("§.", "").trim();
        if (t.length() > 600) t = t.substring(0, 600);
        NEU.add(new ZeitungData.Meldung(TimeUtil.now(), rubrik == null ? rubrik(t) : rubrik, t));
    }

    static String rubrik(String t) {
        String s = t.toLowerCase(Locale.ROOT);
        if (s.contains("krieg") || s.contains("frieden") || s.contains("besetz") || s.contains("belager") || s.contains("front") || s.contains("schlacht")) return "Krieg";
        if (s.contains("gericht") || s.contains("urteil") || s.contains("klage") || s.contains("geschworene")) return "Gericht";
        if (s.contains("börse") || s.contains("boerse") || s.contains("staatskasse") || s.contains("darlehen") || s.contains("handel")) return "Wirtschaft";
        if (s.contains("wahl") || s.contains("parlament") || s.contains("abstimmung") || s.contains("nation") || s.contains("stadt")
                || s.contains("staatschef") || s.contains("kolonie") || s.contains("visum")) return "Politik";
        return "Gesellschaft";
    }

    // ---------------------------------------------------------------- Zeitplan

    public static void everyMinute(MinecraftServer server) {
        ZeitungData z = ZeitungData.get(server);
        ZeitungData.Meldung m;
        boolean neu = false;
        while ((m = NEU.poll()) != null) {
            z.meldungen.add(m);
            neu = true;
        }
        while (z.meldungen.size() > 600) z.meldungen.remove(0);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            z.orte.merge(ZeitungFotos.ort(p), 1, Integer::sum);
            neu = true;
        }
        if (neu) z.setDirty();
        if (!CrownsConfig.ZEITUNG_AKTIV.get()) return;
        ZeitungFotos.everyMinute(server);
        LocalTime uhr;
        try {
            uhr = LocalTime.parse(CrownsConfig.ZEITUNG_UHRZEIT.get().trim());
        } catch (Exception e) {
            uhr = LocalTime.of(7, 0);
        }
        String heute = LocalDate.now().toString();
        if (!heute.equals(z.letzterTag) && !LocalTime.now().isBefore(uhr) && !laeuft) {
            z.letzterTag = heute;
            z.setDirty();
            erstellen(server, null);
        }
    }

    /**
     * Neue Ausgabe erstellen: Fakten jetzt sammeln, schreiben im Hintergrund, dann veroeffentlichen. wer = Spieler, der
     * sie von Hand angestossen hat (bekommt Rueckmeldung), sonst null.
     */
    public static String erstellen(MinecraftServer server, ServerPlayer wer) {
        if (laeuft) return "§cDie Redaktion schreibt gerade schon eine Ausgabe.";
        laeuft = true;
        ZeitungData z = ZeitungData.get(server);
        long stand = TimeUtil.now();
        int meldungen = z.meldungen.size();
        ZeitungFakten.Ergebnis e;
        try {
            e = ZeitungFakten.sammeln(server, z);
        } catch (RuntimeException ex) {
            laeuft = false;
            CrownsCore.LOGGER.error("Zeitung: Fakten konnten nicht gesammelt werden", ex);
            return "§cFehler beim Sammeln der Fakten, siehe Log.";
        }
        List<ZeitungNim.Foto> fotos = new ArrayList<>();
        List<ZeitungData.Foto> kandidaten = new ArrayList<>();
        for (ZeitungData.Foto f : z.fotos) if (f.zeit() > z.letzteAusgabe) kandidaten.add(f);
        // Pressefotos zuerst, dann Ereignisse, dann Unterwegs-Bilder, je neueste zuerst
        kandidaten.sort((a, b) -> {
            int ra = a.kamera() ? 0 : a.anlass().startsWith("Unterwegs") ? 2 : 1, rb = b.kamera() ? 0 : b.anlass().startsWith("Unterwegs") ? 2 : 1;
            return ra != rb ? Integer.compare(ra, rb) : Long.compare(b.zeit(), a.zeit());
        });
        for (ZeitungData.Foto f : kandidaten) {
            if (fotos.size() >= 8) break;
            fotos.add(new ZeitungNim.Foto(f.id(), f.anlass(), f.unterschrift(), f.fotograf(), f.ort(), f.kamera()));
        }
        int nr = z.naechsteNr();
        String datum = LocalDate.now().format(DATUM);
        String name = CrownsConfig.ZEITUNG_NAME.get();
        String url = CrownsConfig.ZEITUNG_URL.get(), modell = CrownsConfig.ZEITUNG_MODELL.get(), schluessel = CrownsGeheim.NIM_SCHLUESSEL.get();
        CrownsCore.LOGGER.info("Zeitung: schreibe Ausgabe {} aus {} Fakten und {} Fotos", nr, e.fakten().size(), fotos.size());
        CompletableFuture.supplyAsync(() -> ZeitungNim.schreiben(name, datum, nr, e.fakten(), fotos, url, modell, schluessel))
                .whenComplete((json, fehler) -> server.execute(() -> {
                    laeuft = false;
                    if (fehler != null || json == null) {
                        CrownsCore.LOGGER.error("Zeitung: Ausgabe {} fehlgeschlagen", nr, fehler);
                        if (wer != null) Msg.player(wer, "§cDie Ausgabe konnte nicht geschrieben werden, siehe Log.");
                        return;
                    }
                    veroeffentlichen(server, nr, datum, name, json, e, stand, meldungen);
                    if (wer != null) Msg.player(wer, "§aAusgabe Nr. " + nr + " ist erschienen.");
                }));
        return "§aDie Redaktion schreibt Ausgabe Nr. " + nr + " (" + e.fakten().size() + " Fakten, " + fotos.size() + " Fotos). Das kann eine Minute dauern.";
    }

    private static void veroeffentlichen(MinecraftServer server, int nr, String datum, String name, JsonObject json, ZeitungFakten.Ergebnis e,
                                         long stand, int meldungen) {
        ZeitungData z = ZeitungData.get(server);
        json.addProperty("nr", nr);
        json.addProperty("datum", datum);
        json.addProperty("name", name);
        JsonArray zahlen = new JsonArray();
        for (String[] x : e.zahlen()) {
            JsonArray a = new JsonArray();
            a.add(x[0]);
            a.add(x[1]);
            zahlen.add(a);
        }
        json.add("zahlen", zahlen);
        // Bildunterschriften und Fotografen mitliefern
        JsonObject fotos = new JsonObject();
        for (String id : fotoIds(json)) {
            ZeitungData.Foto f = z.foto(id);
            if (f == null) continue;
            JsonObject o = new JsonObject();
            o.addProperty("fotograf", f.fotograf());
            o.addProperty("unterschrift", f.unterschrift().isEmpty() ? (f.anlass().isEmpty() ? f.ort() : f.anlass()) : f.unterschrift());
            o.addProperty("ort", f.ort());
            fotos.add(id, o);
        }
        json.add("fotos", fotos);
        try {
            Files.writeString(ordner(server).resolve("ausgaben").resolve(nr + ".json"), json.toString(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            CrownsCore.LOGGER.error("Zeitung: Ausgabe {} nicht gespeichert", nr, ex);
            return;
        }
        String schlagzeile = json.get("schlagzeile").getAsString();
        z.ausgaben.add(new ZeitungData.Ausgabe(nr, TimeUtil.now(), datum, schlagzeile));
        // Was in dieser Ausgabe steht, ist erledigt; was waehrend des Schreibens dazukam, bleibt fuer morgen
        z.meldungen.subList(0, Math.min(meldungen, z.meldungen.size())).clear();
        z.orte.clear();
        z.schnappschuss = e.schnappschuss();
        z.letzteAusgabe = stand;
        z.setDirty();
        CrownsCore.LOGGER.info("Zeitung: Ausgabe {} erschienen: {}", nr, schlagzeile);
        verteilen(server, nr, datum, name, schlagzeile);
        discord(server, json);
    }

    static Set<String> fotoIds(JsonObject json) {
        Set<String> ids = new LinkedHashSet<>();
        if (json.has("artikel")) {
            for (JsonElement e : json.getAsJsonArray("artikel")) {
                String f = e.getAsJsonObject().has("foto") ? e.getAsJsonObject().get("foto").getAsString() : "";
                if (!f.isEmpty()) ids.add(f);
            }
        }
        if (json.has("galerie")) for (JsonElement e : json.getAsJsonArray("galerie")) ids.add(e.getAsString());
        return ids;
    }

    /** Zeitung als Gegenstand. */
    public static ItemStack exemplar(int nr, String datum, String name, String schlagzeile) {
        ItemStack s = new ItemStack(de.niklasmetzger.crownscore.boerse.BoerseRegistry.ZEITUNG.get());
        CompoundTag t = s.getOrCreateTag();
        t.putInt("nr", nr);
        t.putString("datum", datum);
        t.putString("name", name);
        t.putString("schlagzeile", schlagzeile);
        return s;
    }

    public static ItemStack exemplar(MinecraftServer server, int nr) {
        for (ZeitungData.Ausgabe a : ZeitungData.get(server).ausgaben) {
            if (a.nr() == nr) return exemplar(nr, a.datum(), CrownsConfig.ZEITUNG_NAME.get(), a.schlagzeile());
        }
        return ItemStack.EMPTY;
    }

    /** Ins Postfach aller, die in den letzten Tagen online waren; wer online ist, bekommt einen Hinweis. */
    static void verteilen(MinecraftServer server, int nr, String datum, String name, String schlagzeile) {
        CrownsData d = CrownsData.get(server);
        long grenze = TimeUtil.now() - CrownsConfig.ZEITUNG_EMPFAENGER_TAGE.get() * 86_400_000L;
        Set<UUID> an = new LinkedHashSet<>();
        for (var e : d.activity.entrySet()) {
            ActivityRecord r = e.getValue();
            if (r.zuletztOnline >= grenze) an.add(e.getKey());
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) an.add(p.getUUID());
        for (UUID u : an) {
            Postfach.an(server, u, name + " Nr. " + nr, schlagzeile, "/zeitung lesen " + nr, exemplar(nr, datum, name, schlagzeile));
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            MutableComponent c = Component.literal(Msg.PREFIX + "§6" + name + " Nr. " + nr + ": §f" + schlagzeile + " ");
            c.append(Component.literal("[Lesen]").setStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/zeitung lesen " + nr))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Die Zeitung liegt auch in deinem Postfach")))));
            p.sendSystemMessage(c);
        }
    }

    static void discord(MinecraftServer server, JsonObject json) {
        if (!CrownsConfig.ZEITUNG_DISCORD.get()) return;
        StringBuilder kopf = new StringBuilder();
        kopf.append("# ").append(json.get("name").getAsString()).append(" Nr. ").append(json.get("nr").getAsInt()).append('\n')
                .append("*").append(json.get("datum").getAsString()).append("*\n\n")
                .append("## ").append(json.get("schlagzeile").getAsString()).append('\n');
        String unter = json.has("unterzeile") ? json.get("unterzeile").getAsString() : "";
        if (!unter.isEmpty()) kopf.append(unter).append('\n');
        List<String> teile = new ArrayList<>();
        teile.add(kopf.toString());
        for (JsonElement e : json.getAsJsonArray("artikel")) {
            JsonObject a = e.getAsJsonObject();
            teile.add("**" + a.get("rubrik").getAsString().toUpperCase(Locale.ROOT) + ": " + a.get("titel").getAsString() + "**\n" + a.get("text").getAsString());
        }
        if (json.has("kurz") && !json.getAsJsonArray("kurz").isEmpty()) {
            StringBuilder k = new StringBuilder("**IN KÜRZE**\n");
            for (JsonElement e : json.getAsJsonArray("kurz")) k.append("• ").append(e.getAsString()).append('\n');
            teile.add(k.toString());
        }
        List<byte[]> bilder = new ArrayList<>();
        for (String id : fotoIds(json)) {
            byte[] b = ZeitungFotos.lesen(server, id);
            if (b != null && bilder.size() < 10) bilder.add(b);
        }
        String kanal = CrownsConfig.ZEITUNG_KANAL.get().trim();
        DiscordBot.zeitung(kanal, teile, bilder);
    }

    // ---------------------------------------------------------------- Lesen

    static JsonObject laden(MinecraftServer server, int nr) {
        try {
            Path f = ordner(server).resolve("ausgaben").resolve(nr + ".json");
            if (!Files.isRegularFile(f)) return null;
            return JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }

    public static int neueste(MinecraftServer server) {
        List<ZeitungData.Ausgabe> l = ZeitungData.get(server).ausgaben;
        return l.isEmpty() ? 0 : l.get(l.size() - 1).nr();
    }

    /** Client will eine Ausgabe lesen: Inhalt und fehlende Fotos schicken. */
    public static void anfrage(ServerPlayer p, int nr, List<String> habe, boolean oeffnen) {
        if (!CcNetwork.present(p)) {
            Msg.player(p, "§cZum Lesen der Zeitung brauchst du Crowns Core im Spiel (Modpack).");
            return;
        }
        int n = nr <= 0 ? neueste(p.server) : nr;
        JsonObject json = n == 0 ? null : laden(p.server, n);
        if (json == null) {
            CcNetwork.send(p, new ZeitungNetz.Inhalt(nr, "", oeffnen));
            return;
        }
        for (String id : fotoIds(json)) {
            if (habe.contains(id)) continue;
            byte[] b = ZeitungFotos.lesen(p.server, id);
            if (b != null) CcNetwork.send(p, new ZeitungNetz.Bild(id, b));
        }
        CcNetwork.send(p, new ZeitungNetz.Inhalt(n, json.toString(), oeffnen));
    }

    public static final class Events {
        @SubscribeEvent
        public void onDeath(LivingDeathEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) merken("Gesellschaft", e.getSource().getLocalizedDeathMessage(p).getString());
        }

        @SubscribeEvent
        public void onAdvancement(AdvancementEvent.AdvancementEarnEvent e) {
            DisplayInfo info = e.getAdvancement().getDisplay();
            if (info == null || !info.shouldAnnounceChat()) return;
            merken("Rekorde", e.getEntity().getGameProfile().getName() + " hat den Fortschritt „" + info.getTitle().getString() + "“ erreicht"
                    + (info.getFrame() == net.minecraft.advancements.FrameType.CHALLENGE ? " (eine Herausforderung)" : ""));
        }
    }
}
