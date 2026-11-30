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
 * Richterpult: Verhandlung eroeffnen und schliessen, Teilnehmer der Discord-Buehne mit IGN und Discord-Name, Wort
 * geben und entziehen. Der Server schickt bei jeder Aenderung (auch aus dem Discord) einen neuen Stand.
 */
public class GerichtScreen extends Screen {
    private static final int W = 360, H = 236, ZEILE = 20;
    private static final int GOLD = 0xFFE8C267, GRAU = 0xFFA0A0A0, WEISS = 0xFFFFFFFF, ROT = 0xFFFF6B6B, GRUEN = 0xFF7CDB7C, GELB = 0xFFFFE066;

    private static GerichtNetz.Stand stand;
    private static String sTitel = "";
    private static String meldung = "";
    private static long meldungBis;

    private int left, top, scroll;
    private EditBox titel;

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
        return top + 62;
    }

    private int sichtbar() {
        return (H - 62 - 46) / ZEILE;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        if (stand == null) return;
        if (!stand.offen()) {
            titel = new EditBox(font, left + 8, top + 36, W - 110, 16, Component.literal("Titel"));
            titel.setMaxLength(100);
            titel.setHint(Component.literal("Titel, z.B. Anklage gegen …"));
            titel.setValue(sTitel);
            titel.setResponder(s -> sTitel = s);
            addRenderableWidget(titel);
            addRenderableWidget(Button.builder(Component.literal("Eröffnen"), b -> senden(GerichtNetz.Aktion.EROEFFNEN, sTitel))
                    .bounds(left + W - 96, top + 35, 88, 18).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Schließen"), b -> {
                sTitel = "";
                senden(GerichtNetz.Aktion.SCHLIESSEN, "");
            }).bounds(left + W - 96, top + 35, 88, 18).build());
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
        addRenderableWidget(Button.builder(Component.literal("Allen das Wort nehmen"), b -> senden(GerichtNetz.Aktion.ALLE_ENTZIEHEN, ""))
                .bounds(left + 8, top + H - 40, 140, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Aktualisieren"), b -> senden(GerichtNetz.Aktion.AKTUALISIEREN, ""))
                .bounds(left + W - 96, top + H - 40, 88, 18).build());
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
            g.drawString(font, "Lade …", left + 8, top + 24, GRAU, false);
            super.render(g, mx, my, pt);
            return;
        }
        String status = stand.offen() ? "Verhandlung läuft" : "Keine Verhandlung";
        g.drawString(font, status, left + W - 8 - font.width(status), top + 7, stand.offen() ? GRUEN : GRAU, false);
        if (!stand.discord()) {
            g.drawString(font, font.plainSubstrByWidth("Discord-Bühne nicht verbunden (Bot und kanalGerichtBuehne in der Config).", W - 16), left + 8, top + 20, ROT, false);
        } else {
            g.drawString(font, "Wer das Wort hat, spricht auf der Gerichts-Bühne im Discord.", left + 8, top + 20, GRAU, false);
        }
        if (stand.offen()) {
            g.drawString(font, font.plainSubstrByWidth("„" + stand.titel() + "“", W - 116), left + 8, top + 36, WEISS, false);
            g.drawString(font, "Vorsitz: " + stand.vorsitz(), left + 8, top + 46, GRAU, false);
        }
        List<GerichtNetz.Eintrag> l = stand.eintraege();
        int y0 = listeY();
        g.fill(left + 6, y0 - 2, left + W - 6, y0 + sichtbar() * ZEILE, 0x30FFFFFF);
        if (l.isEmpty()) {
            g.drawString(font, "Niemand auf der Bühne und keine Wortmeldungen.", left + 12, y0 + 4, GRAU, false);
        }
        for (int i = scroll; i < l.size() && i < scroll + sichtbar(); i++) {
            GerichtNetz.Eintrag e = l.get(i);
            int y = y0 + (i - scroll) * ZEILE;
            int farbe = e.sprecher() ? GRUEN : e.meldung() ? GELB : GRAU;
            g.fill(left + 10, y + 6, left + 16, y + 12, farbe);
            String name = !e.ign().isEmpty() ? e.ign() : e.discord();
            String zusatz = e.ign().isEmpty() ? "Discord, nicht verknüpft"
                    : e.discord().isEmpty() ? "nicht auf der Bühne" : "Discord: " + e.discord();
            String was = e.sprecher() ? "hat das Wort" : e.meldung() ? "meldet sich" : "";
            int frei = W - 140;
            g.drawString(font, font.plainSubstrByWidth(name, frei), left + 22, y + 1, WEISS, false);
            g.drawString(font, font.plainSubstrByWidth(zusatz + (was.isEmpty() ? "" : " · " + was), frei), left + 22, y + 10, farbe == GRAU ? GRAU : farbe, false);
        }
        if (l.size() > sichtbar()) {
            String s = (scroll + 1) + "–" + Math.min(l.size(), scroll + sichtbar()) + " von " + l.size();
            g.drawString(font, s, left + 154, top + H - 35, GRAU, false);
        }
        if (System.currentTimeMillis() < meldungBis) {
            g.drawString(font, font.plainSubstrByWidth(meldung.replaceAll("§[0-9a-fk-or]", ""), W - 16), left + 8, top + H - 14,
                    meldung.startsWith("§c") ? ROT : meldung.startsWith("§a") ? GRUEN : GRAU, false);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (stand == null) return false;
        int alt = scroll;
        scroll = Math.max(0, Math.min(scroll + (delta > 0 ? -1 : 1), stand.eintraege().size() - sichtbar()));
        if (scroll != alt) rebuildWidgets();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
