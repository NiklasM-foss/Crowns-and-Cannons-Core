package de.niklasmetzger.crownscore.client;

import de.niklasmetzger.crownscore.gericht.GerichtNetz;
import de.niklasmetzger.crownscore.net.CcNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Richterpult in drei Reitern. Verhandlung: eroeffnen und schliessen, Teilnehmer der Discord-Buehne mit IGN und
 * Discord-Name, Wort geben und entziehen. Faelle: Klagen verhandeln oder abweisen. Urteil: Geschworene auslosen oder
 * ernennen, abstimmen lassen, Urteil sprechen. Der Server schickt bei jeder Aenderung (auch aus dem Discord) einen
 * neuen Stand.
 */
public class GerichtScreen extends Screen {
    private static final int W = 380, H = 256, ZEILE = 20;
    private static final int GOLD = 0xFFE8C267, GRAU = 0xFFA0A0A0, WEISS = 0xFFFFFFFF, ROT = 0xFFFF6B6B, GRUEN = 0xFF7CDB7C, GELB = 0xFFFFE066;
    private static final String[] REITER = {"Verhandlung", "Fälle", "Urteil"};

    private static GerichtNetz.Stand stand;
    private static String sTitel = "", sName = "", sMinuten = "10", sAnzahl = "", sBetrag = "", sHaft = "30", sBann = "24", sGrund = "";
    private static boolean anKlaeger = true;
    private static int reiter;
    private static String meldung = "";
    private static long meldungBis;

    private int left, top, scroll;

    public GerichtScreen() {
        super(Component.literal("Gericht"));
    }

    public static void stand(GerichtNetz.Stand s) {
        stand = s;
        if (!s.meldung().isEmpty()) {
            meldung = s.meldung();
            meldungBis = System.currentTimeMillis() + 8000;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof GerichtScreen g) g.rebuildWidgets();
        else if (s.oeffnen()) mc.setScreen(new GerichtScreen());
    }

    private static void senden(int art, String text) {
        CcNetwork.CHANNEL.sendToServer(new GerichtNetz.Aktion(art, text));
    }

    private int listeY() {
        return top + 76;
    }

    private int sichtbar() {
        return (H - 76 - 46) / ZEILE;
    }

    private EditBox feld(int x, int y, int w, String wert, String hinweis, java.util.function.Consumer<String> c) {
        EditBox e = new EditBox(font, x, y, w, 16, Component.literal(hinweis));
        e.setMaxLength(200);
        e.setValue(wert);
        e.setHint(Component.literal(hinweis));
        e.setResponder(c);
        addRenderableWidget(e);
        return e;
    }

    private void knopf(String text, int x, int y, int w, boolean aktiv, Runnable r) {
        Button b = Button.builder(Component.literal(text), x2 -> r.run()).bounds(x, y, w, 18).build();
        b.active = aktiv;
        addRenderableWidget(b);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int bx = left + 8;
        for (int i = 0; i < REITER.length; i++) {
            final int r = i;
            Button b = Button.builder(Component.literal(REITER[i]), x -> {
                reiter = r;
                scroll = 0;
                rebuildWidgets();
            }).bounds(bx, top + 20, 80, 16).build();
            b.active = reiter != i;
            addRenderableWidget(b);
            bx += 84;
        }
        if (stand == null) return;
        switch (reiter) {
            case 1 -> faelle();
            case 2 -> urteil();
            default -> verhandlung();
        }
    }

    private void verhandlung() {
        if (!stand.offen()) {
            feld(left + 8, top + 42, W - 110, sTitel, "Titel, z.B. Anklage gegen …", s -> sTitel = s);
            knopf("Eröffnen", left + W - 96, top + 41, 88, true, () -> senden(GerichtNetz.Aktion.EROEFFNEN, sTitel));
        } else {
            knopf("Schließen", left + W - 96, top + 41, 88, true, () -> {
                sTitel = "";
                senden(GerichtNetz.Aktion.SCHLIESSEN, "");
            });
        }
        List<GerichtNetz.Eintrag> l = stand.eintraege();
        scroll = Math.max(0, Math.min(scroll, l.size() - sichtbar()));
        for (int i = scroll; i < l.size() && i < scroll + sichtbar(); i++) {
            GerichtNetz.Eintrag e = l.get(i);
            int y = listeY() + (i - scroll) * ZEILE;
            if (e.sprecher()) {
                addRenderableWidget(Button.builder(Component.literal("Wort nehmen"), b -> senden(GerichtNetz.Aktion.ENTZIEHEN, e.schluessel()))
                        .bounds(left + W - 96, y + 1, 88, 16).build());
            } else {
                Button g = Button.builder(Component.literal("Wort geben"), b -> senden(GerichtNetz.Aktion.WORT, e.schluessel()))
                        .bounds(left + W - 96, y + 1, 88, 16).build();
                g.active = stand.offen() && !e.discord().isEmpty();
                addRenderableWidget(g);
                if (e.meldung()) {
                    addRenderableWidget(Button.builder(Component.literal("✕"), b -> senden(GerichtNetz.Aktion.ABLEHNEN, e.schluessel()))
                            .bounds(left + W - 116, y + 1, 18, 16).build());
                }
            }
        }
        knopf("Allen das Wort nehmen", left + 8, top + H - 40, 140, true, () -> senden(GerichtNetz.Aktion.ALLE_ENTZIEHEN, ""));
        knopf("Aktualisieren", left + W - 96, top + H - 40, 88, true, () -> senden(GerichtNetz.Aktion.AKTUALISIEREN, ""));
    }

    private void faelle() {
        List<GerichtNetz.FallInfo> l = stand.faelle();
        int n = (H - 60 - 46) / 24;
        scroll = Math.max(0, Math.min(scroll, l.size() - n));
        for (int i = scroll; i < l.size() && i < scroll + n; i++) {
            GerichtNetz.FallInfo f = l.get(i);
            int y = top + 44 + (i - scroll) * 24;
            boolean offen = f.status().equals("OFFEN");
            if (offen) {
                knopf("Verhandeln", left + W - 150, y + 2, 76, !stand.offen(), () -> {
                    reiter = 2;
                    senden(GerichtNetz.Aktion.VERHANDELN, String.valueOf(f.id()));
                });
            }
            if (offen || f.status().equals("VERHANDLUNG")) {
                knopf("Abweisen", left + W - 70, y + 2, 62, true, () -> senden(GerichtNetz.Aktion.ABWEISEN, String.valueOf(f.id())));
            }
        }
    }

    private void urteil() {
        boolean fall = stand.fall() > 0;
        int y = top + 58;
        // Geschworene
        feld(left + 8, y, 40, sAnzahl, "Anz.", s -> sAnzahl = s);
        knopf("Auslosen", left + 52, y - 1, 70, fall && !stand.abstimmung(), () -> senden(GerichtNetz.Aktion.AUSLOSEN, sAnzahl.isBlank() ? "0" : sAnzahl.trim()));
        feld(left + 130, y, 110, sName, "Spielername", s -> sName = s);
        knopf("Ernennen", left + 244, y - 1, 64, fall && !stand.abstimmung(), () -> senden(GerichtNetz.Aktion.ERNENNEN, sName));
        knopf("Entlassen", left + 312, y - 1, 60, fall && !stand.abstimmung(), () -> senden(GerichtNetz.Aktion.ENTLASSEN, sName));
        y += 34;
        feld(left + 8, y, 40, sMinuten, "Min.", s -> sMinuten = s);
        knopf("Geschworene abstimmen lassen", left + 52, y - 1, 170, fall && !stand.abstimmung() && !stand.geschworene().isEmpty(),
                () -> senden(GerichtNetz.Aktion.ABSTIMMEN, sMinuten.trim()));
        knopf("Jetzt auszählen", left + 226, y - 1, 100, fall && stand.abstimmung(), () -> senden(GerichtNetz.Aktion.AUSZAEHLEN, ""));
        // Urteil
        y += 46;
        feld(left + 8, y, W - 16, sGrund, "Begründung (optional)", s -> sGrund = s);
        y += 22;
        knopf("Freispruch", left + 8, y, 80, fall, () -> urteilSenden("FREISPRUCH", ""));
        y += 22;
        feld(left + 8, y + 1, 60, sBetrag, "Betrag", s -> sBetrag = s);
        knopf(anKlaeger ? "an Kläger" : "an Staat", left + 72, y, 70, fall, () -> {
            anKlaeger = !anKlaeger;
            rebuildWidgets();
        });
        knopf("Geldstrafe", left + 146, y, 80, fall, () -> urteilSenden("GELDSTRAFE", sBetrag));
        y += 22;
        feld(left + 8, y + 1, 40, sHaft, "Min.", s -> sHaft = s);
        knopf("Haft", left + 52, y, 60, fall && stand.gefaengnis(), () -> urteilSenden("HAFT", sHaft));
        feld(left + 130, y + 1, 40, sBann, "Std.", s -> sBann = s);
        knopf("Bann", left + 174, y, 60, fall, () -> urteilSenden("BANN", sBann));
    }

    private void urteilSenden(String art, String wert) {
        senden(GerichtNetz.Aktion.URTEIL, art + "|" + wert.trim() + "|" + (anKlaeger ? "1" : "0") + "|" + sGrund.replace("|", "/"));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left, top, left + W, top + H, 0xF0201810);
        g.fill(left, top, left + W, top + 1, 0xFF8A6A30);
        g.fill(left, top + H - 1, left + W, top + H, 0xFF8A6A30);
        g.fill(left, top, left + 1, top + H, 0xFF8A6A30);
        g.fill(left + W - 1, top, left + W, top + H, 0xFF8A6A30);
        g.drawString(font, "Gericht", left + 8, top + 7, GOLD, false);
        if (stand == null) {
            g.drawString(font, "Lade …", left + 8, top + 44, GRAU, false);
            super.render(g, mx, my, pt);
            return;
        }
        String status = stand.offen() ? "Verhandlung läuft" + (stand.fall() > 0 ? " (Fall " + stand.fall() + ")" : "") : "Keine Verhandlung";
        g.drawString(font, status, left + W - 8 - font.width(status), top + 7, stand.offen() ? GRUEN : GRAU, false);
        switch (reiter) {
            case 1 -> renderFaelle(g);
            case 2 -> renderUrteil(g);
            default -> renderVerhandlung(g);
        }
        if (System.currentTimeMillis() < meldungBis) {
            g.drawString(font, font.plainSubstrByWidth(meldung.replaceAll("§[0-9a-fk-or]", ""), W - 16), left + 8, top + H - 14,
                    meldung.startsWith("§c") ? ROT : meldung.startsWith("§a") ? GRUEN : GRAU, false);
        }
        super.render(g, mx, my, pt);
    }

    private void renderVerhandlung(GuiGraphics g) {
        if (stand.offen()) {
            g.drawString(font, font.plainSubstrByWidth("„" + stand.titel() + "“", W - 116), left + 8, top + 42, WEISS, false);
            g.drawString(font, "Vorsitz: " + stand.vorsitz(), left + 8, top + 52, GRAU, false);
        }
        g.drawString(font, font.plainSubstrByWidth(stand.discord() ? "Wer das Wort hat, spricht auf der Gerichts-Bühne im Discord."
                : "Discord-Bühne nicht verbunden (Bot und kanalGerichtBuehne in der Config).", W - 16), left + 8, top + 63, stand.discord() ? GRAU : ROT, false);
        List<GerichtNetz.Eintrag> l = stand.eintraege();
        int y0 = listeY();
        g.fill(left + 6, y0 - 2, left + W - 6, y0 + sichtbar() * ZEILE, 0x30FFFFFF);
        if (l.isEmpty()) g.drawString(font, "Niemand auf der Bühne und keine Wortmeldungen.", left + 12, y0 + 4, GRAU, false);
        for (int i = scroll; i < l.size() && i < scroll + sichtbar(); i++) {
            GerichtNetz.Eintrag e = l.get(i);
            int y = y0 + (i - scroll) * ZEILE;
            int farbe = e.sprecher() ? GRUEN : e.meldung() ? GELB : GRAU;
            g.fill(left + 10, y + 6, left + 16, y + 12, farbe);
            String name = !e.ign().isEmpty() ? e.ign() : e.discord();
            String zusatz = e.ign().isEmpty() ? "Discord, nicht verknüpft" : e.discord().isEmpty() ? "nicht auf der Bühne" : "Discord: " + e.discord();
            String was = e.sprecher() ? "hat das Wort" : e.meldung() ? "meldet sich" : "";
            int frei = W - 140;
            g.drawString(font, font.plainSubstrByWidth(name, frei), left + 22, y + 1, WEISS, false);
            g.drawString(font, font.plainSubstrByWidth(zusatz + (was.isEmpty() ? "" : " · " + was), frei), left + 22, y + 10, farbe == GRAU ? GRAU : farbe, false);
        }
    }

    private void renderFaelle(GuiGraphics g) {
        List<GerichtNetz.FallInfo> l = stand.faelle();
        if (l.isEmpty()) {
            g.drawString(font, "Keine Klagen. Spieler klagen mit /gericht klage <Spieler> <Grund>.", left + 8, top + 46, GRAU, false);
            return;
        }
        int n = (H - 60 - 46) / 24;
        for (int i = scroll; i < l.size() && i < scroll + n; i++) {
            GerichtNetz.FallInfo f = l.get(i);
            int y = top + 44 + (i - scroll) * 24;
            g.fill(left + 6, y, left + W - 6, y + 22, (i % 2 == 0) ? 0x30FFFFFF : 0x18FFFFFF);
            String st = switch (f.status()) {
                case "OFFEN" -> "offen";
                case "VERHANDLUNG" -> "in Verhandlung";
                case "ENTSCHIEDEN" -> "entschieden";
                default -> "abgewiesen";
            };
            int frei = W - 170;
            g.drawString(font, font.plainSubstrByWidth("Fall " + f.id() + ": " + f.klaeger() + " gegen " + f.beklagter(), frei), left + 10, y + 2, WEISS, false);
            String zweite = f.urteil().isEmpty() ? f.grund() : f.urteil();
            g.drawString(font, font.plainSubstrByWidth(st + " · " + zweite, frei), left + 10, y + 12,
                    f.status().equals("OFFEN") ? GELB : f.status().equals("VERHANDLUNG") ? GRUEN : GRAU, false);
        }
    }

    private void renderUrteil(GuiGraphics g) {
        if (stand.fall() == 0) {
            g.drawString(font, "Erst im Reiter Fälle einen Fall verhandeln.", left + 8, top + 44, GELB, false);
        } else {
            g.drawString(font, font.plainSubstrByWidth(stand.titel(), W - 16), left + 8, top + 42, WEISS, false);
        }
        g.drawString(font, font.plainSubstrByWidth("Geschworene: " + (stand.geschworene().isEmpty() ? "keine" : stand.geschworene())
                + " · " + stand.pool() + " gemeldet", W - 16), left + 8, top + 79, GRAU, false);
        String jury = stand.abstimmung() ? "Die Geschworenen stimmen gerade ab (Stimmzettel und Discord)."
                : stand.juryErgebnis().isEmpty() ? "" : "Ergebnis der Geschworenen: " + stand.juryErgebnis();
        g.drawString(font, font.plainSubstrByWidth(jury, W - 16), left + 8, top + 113, stand.abstimmung() ? GELB : GRUEN, false);
        g.drawString(font, "Urteil", left + 8, top + 126, GOLD, false);
        if (!stand.gefaengnis()) g.drawString(font, "Kein Gefängnis gesetzt", left + 240, top + 210, ROT, false);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (stand == null) return false;
        int alt = scroll;
        int max = reiter == 1 ? stand.faelle().size() - (H - 60 - 46) / 24 : stand.eintraege().size() - sichtbar();
        scroll = Math.max(0, Math.min(scroll + (delta > 0 ? -1 : 1), max));
        if (scroll != alt) rebuildWidgets();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
