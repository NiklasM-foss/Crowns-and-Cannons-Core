package de.niklasmetzger.crownscore.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Liest eine Ausgabe wie eine Zeitung: Titelseite mit Schlagzeile, Artikel mit Fotos, Kurzmeldungen und Galerie. */
public class ZeitungScreen extends Screen {
    private static final int PAPIER = 0xFFF3EBD8, RAND = 0xFF8A7A5A, TINTE = 0xFF1E1A14, GRAU = 0xFF6B6150, ROT = 0xFF8B1E1E;

    /** Ein Baustein auf einer Seite. */
    private record Block(int art, List<FormattedCharSequence> zeilen, float skala, int farbe, String bild, String unterschrift, int hoehe) {
        static final int TEXT = 0, LINIE = 1, BILD = 2, ABSTAND = 3;
    }

    int nr;
    private JsonObject ausgabe;
    private final List<List<Block>> seiten = new ArrayList<>();
    private int seite, left, top, w, h;

    public ZeitungScreen(int nr) {
        super(Component.literal("Zeitung"));
        this.nr = nr;
        this.ausgabe = ClientZeitung.AUSGABEN.get(nr);
    }

    void setzen(int nr, JsonObject o) {
        this.nr = nr;
        this.ausgabe = o;
        this.seite = 0;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        w = Math.min(440, width - 20);
        h = height - 16;
        left = (width - w) / 2;
        top = 8;
        seiten.clear();
        if (ausgabe != null) aufbauen();
        seite = Math.max(0, Math.min(seite, seiten.size() - 1));
        addRenderableWidget(Button.builder(Component.literal("<"), b -> blaettern(-1)).bounds(left + 6, top + h - 20, 20, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> blaettern(1)).bounds(left + w - 26, top + h - 20, 20, 16).build());
    }

    private void blaettern(int d) {
        seite = Math.max(0, Math.min(seiten.size() - 1, seite + d));
    }

    private String s(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private void text(List<Block> l, String t, float skala, int farbe, boolean fett) {
        if (t.isEmpty()) return;
        int breite = (int) ((w - 24) / skala);
        List<FormattedCharSequence> z = font.split(Component.literal(t).withStyle(Style.EMPTY.withBold(fett)), breite);
        l.add(new Block(Block.TEXT, z, skala, farbe, "", "", (int) Math.ceil(z.size() * 10 * skala)));
    }

    private void bild(List<Block> l, String id) {
        if (id.isEmpty()) return;
        JsonObject f = ausgabe.has("fotos") ? ausgabe.getAsJsonObject("fotos").getAsJsonObject(id) : null;
        String u = f == null ? "" : s(f, "unterschrift") + (s(f, "fotograf").isEmpty() ? "" : " Foto: " + s(f, "fotograf"));
        ClientZeitung.Bild b = ClientZeitung.BILDER.get(id);
        int bh = b == null ? 80 : Math.min(150, (w - 24) * b.hoehe() / Math.max(1, b.breite()));
        List<FormattedCharSequence> z = font.split(Component.literal(u), w - 24);
        l.add(new Block(Block.BILD, z, 1, GRAU, id, u, bh + 4 + z.size() * 9));
    }

    private void linie(List<Block> l) {
        l.add(new Block(Block.LINIE, List.of(), 1, RAND, "", "", 5));
    }

    private void abstand(List<Block> l, int px) {
        l.add(new Block(Block.ABSTAND, List.of(), 1, 0, "", "", px));
    }

    /** Alle Bausteine erzeugen und auf Seiten verteilen. */
    private void aufbauen() {
        List<Block> l = new ArrayList<>();
        JsonArray artikel = ausgabe.has("artikel") ? ausgabe.getAsJsonArray("artikel") : new JsonArray();
        // Titelseite: Kopf, Schlagzeile, Zahlen, erster Artikel
        text(l, s(ausgabe, "name").toUpperCase(Locale.ROOT), 2.2f, TINTE, true);
        text(l, "Nr. " + nr + " · " + s(ausgabe, "datum"), 1, GRAU, false);
        linie(l);
        text(l, s(ausgabe, "schlagzeile"), 1.6f, ROT, true);
        text(l, s(ausgabe, "unterzeile"), 1, GRAU, false);
        abstand(l, 4);
        if (ausgabe.has("zahlen")) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement e : ausgabe.getAsJsonArray("zahlen")) {
                JsonArray a = e.getAsJsonArray();
                if (sb.length() > 0) sb.append("   ");
                sb.append(a.get(0).getAsString()).append(": ").append(a.get(1).getAsString());
            }
            text(l, sb.toString(), 1, GRAU, false);
            linie(l);
        }
        for (JsonElement e : artikel) {
            JsonObject a = e.getAsJsonObject();
            text(l, s(a, "rubrik").toUpperCase(Locale.ROOT), 1, ROT, true);
            text(l, s(a, "titel"), 1.3f, TINTE, true);
            bild(l, s(a, "foto"));
            text(l, s(a, "text"), 1, TINTE, false);
            abstand(l, 6);
            linie(l);
        }
        if (ausgabe.has("kurz") && !ausgabe.getAsJsonArray("kurz").isEmpty()) {
            text(l, "IN KÜRZE", 1.3f, ROT, true);
            for (JsonElement e : ausgabe.getAsJsonArray("kurz")) {
                text(l, "• " + e.getAsString(), 1, TINTE, false);
                abstand(l, 2);
            }
            linie(l);
        }
        if (ausgabe.has("galerie") && !ausgabe.getAsJsonArray("galerie").isEmpty()) {
            text(l, "BILDER DES TAGES", 1.3f, ROT, true);
            for (JsonElement e : ausgabe.getAsJsonArray("galerie")) {
                bild(l, e.getAsString());
                abstand(l, 6);
            }
        }
        // Auf Seiten verteilen; lange Texte zeilenweise teilen
        int hoehe = h - 36;
        List<Block> aktuell = new ArrayList<>();
        int y = 0;
        for (Block b : l) {
            if (b.art() == Block.TEXT && b.hoehe() > hoehe - y) {
                int proZeile = (int) Math.ceil(10 * b.skala());
                List<FormattedCharSequence> rest = new ArrayList<>(b.zeilen());
                while (!rest.isEmpty()) {
                    int passt = Math.max(0, (hoehe - y) / proZeile);
                    if (passt == 0) {
                        seiten.add(aktuell);
                        aktuell = new ArrayList<>();
                        y = 0;
                        continue;
                    }
                    List<FormattedCharSequence> teil = new ArrayList<>(rest.subList(0, Math.min(passt, rest.size())));
                    rest.subList(0, teil.size()).clear();
                    aktuell.add(new Block(Block.TEXT, teil, b.skala(), b.farbe(), "", "", teil.size() * proZeile));
                    y += teil.size() * proZeile;
                }
                continue;
            }
            if (y + b.hoehe() > hoehe && !aktuell.isEmpty()) {
                seiten.add(aktuell);
                aktuell = new ArrayList<>();
                y = 0;
                if (b.art() == Block.LINIE || b.art() == Block.ABSTAND) continue;
            }
            aktuell.add(b);
            y += b.hoehe();
        }
        if (!aktuell.isEmpty()) seiten.add(aktuell);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left - 2, top - 2, left + w + 2, top + h + 2, RAND);
        g.fill(left, top, left + w, top + h, PAPIER);
        if (ausgabe == null) {
            g.drawCenteredString(font, ClientZeitung.AUSGABEN.containsKey(nr) || nr < 0 ? "Diese Ausgabe gibt es nicht." : "Die Zeitung wird geholt …",
                    width / 2, top + h / 2, GRAU);
            super.render(g, mx, my, pt);
            return;
        }
        if (seiten.isEmpty()) aufbauenSpaet();
        int x = left + 12, y = top + 10;
        if (seite < seiten.size()) {
            for (Block b : seiten.get(seite)) {
                switch (b.art()) {
                    case Block.TEXT -> {
                        g.pose().pushPose();
                        g.pose().translate(x, y, 0);
                        g.pose().scale(b.skala(), b.skala(), 1);
                        int zy = 0;
                        for (FormattedCharSequence z : b.zeilen()) {
                            g.drawString(font, z, 0, zy, b.farbe(), false);
                            zy += 10;
                        }
                        g.pose().popPose();
                    }
                    case Block.LINIE -> g.fill(x, y + 2, left + w - 12, y + 3, RAND);
                    case Block.BILD -> {
                        ClientZeitung.Bild bi = ClientZeitung.BILDER.get(b.bild());
                        int bw = w - 24, bh = b.hoehe() - 4 - b.zeilen().size() * 9;
                        if (bi != null) {
                            int dw = Math.min(bw, bh * bi.breite() / Math.max(1, bi.hoehe()));
                            int dx = x + (bw - dw) / 2;
                            g.blit(bi.tex(), dx, y, dw, bh, 0, 0, bi.breite(), bi.hoehe(), bi.breite(), bi.hoehe());
                        } else {
                            g.fill(x, y, x + bw, y + bh, 0xFFD8CCB0);
                            g.drawCenteredString(font, "Foto wird geladen", x + bw / 2, y + bh / 2 - 4, GRAU);
                        }
                        int zy = y + bh + 2;
                        for (FormattedCharSequence z : b.zeilen()) {
                            g.drawString(font, z, x, zy, GRAU, false);
                            zy += 9;
                        }
                    }
                    default -> {
                    }
                }
                y += b.hoehe();
            }
        }
        String fuss = "Seite " + (seite + 1) + " von " + Math.max(1, seiten.size());
        g.drawCenteredString(font, fuss, width / 2, top + h - 16, GRAU);
        super.render(g, mx, my, pt);
    }

    /** Falls die Ausgabe erst nach init kam. */
    private void aufbauenSpaet() {
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        blaettern(delta > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 262 || key == 32) { // rechts, Leertaste
            blaettern(1);
            return true;
        }
        if (key == 263) {
            blaettern(-1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
