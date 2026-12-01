package de.niklasmetzger.crownscore.client;

import de.niklasmetzger.crownscore.election.AbstimmungNetz;
import de.niklasmetzger.crownscore.net.CcNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Stimmzettel: alle Wahlen, Parlaments- und Geschworenenabstimmungen, bei denen der Spieler abstimmen darf oder die
 * ihn betreffen, mit Knopf je Option, eigener Stimme und Zwischenstand. Beendete stehen mit Ergebnis darunter.
 */
public class AbstimmungScreen extends Screen {
    private static final int W = 360, H = 236;
    private static final int GOLD = 0xFFE8C267, GRAU = 0xFFA0A0A0, WEISS = 0xFFFFFFFF, ROT = 0xFFFF6B6B, GRUEN = 0xFF7CDB7C;

    private static AbstimmungNetz.Stand stand;
    private static String meldung = "";
    private static long meldungBis;

    private int left, top, scroll;
    /** Hoehe je Eintrag (im letzten init berechnet) fuer das Zeichnen. */
    private final List<int[]> bereiche = new ArrayList<>();

    public AbstimmungScreen() {
        super(Component.literal("Stimmzettel"));
    }

    public static void stand(AbstimmungNetz.Stand s) {
        stand = s;
        if (!s.meldung().isEmpty()) {
            meldung = s.meldung();
            meldungBis = System.currentTimeMillis() + 8000;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AbstimmungScreen a) a.rebuildWidgets();
        else if (s.oeffnen()) mc.setScreen(new AbstimmungScreen());
    }

    private static void senden(int id, String option) {
        CcNetwork.CHANNEL.sendToServer(new AbstimmungNetz.Aktion(id, option));
    }

    private int oben() {
        return top + 24;
    }

    private int unten() {
        return top + H - 20;
    }

    /** Hoehe eines Eintrags: Kopf (2 Zeilen) plus Knopfzeilen zu je vier Optionen. */
    private static int hoehe(AbstimmungNetz.Eintrag e) {
        int zeilen = (e.optionen().size() + 3) / 4;
        return 24 + (e.beendet() ? 12 : zeilen * 20) + 6;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        bereiche.clear();
        if (stand == null) return;
        List<AbstimmungNetz.Eintrag> l = stand.eintraege();
        int gesamt = 0;
        for (AbstimmungNetz.Eintrag e : l) gesamt += hoehe(e);
        scroll = Math.max(0, Math.min(scroll, gesamt - (unten() - oben())));
        int y = oben() - scroll;
        for (AbstimmungNetz.Eintrag e : l) {
            int h = hoehe(e);
            bereiche.add(new int[]{y, h});
            if (!e.beendet()) {
                int bw = (W - 24) / 4 - 4;
                for (int i = 0; i < e.optionen().size(); i++) {
                    int bx = left + 12 + (i % 4) * (bw + 4), by = y + 24 + (i / 4) * 20;
                    if (by < oben() || by + 18 > unten()) continue;
                    String o = e.optionen().get(i);
                    String zahl = e.stimmen().size() > i ? " (" + e.stimmen().get(i) + ")" : "";
                    boolean meine = o.equals(e.eigene());
                    Button b = Button.builder(Component.literal((meine ? "✔ " : "") + o + zahl), x -> senden(e.id(), o))
                            .bounds(bx, by, bw, 18).build();
                    b.active = e.darf() && !meine;
                    addRenderableWidget(b);
                }
            }
            y += h;
        }
        addRenderableWidget(Button.builder(Component.literal("↻"), b -> senden(0, "")).bounds(left + W - 26, top + 4, 18, 14).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left, top, left + W, top + H, 0xF0201810);
        g.fill(left, top, left + W, top + 1, 0xFF8A6A30);
        g.fill(left, top + H - 1, left + W, top + H, 0xFF8A6A30);
        g.fill(left, top, left + 1, top + H, 0xFF8A6A30);
        g.fill(left + W - 1, top, left + W, top + H, 0xFF8A6A30);
        g.drawString(font, "Stimmzettel", left + 8, top + 7, GOLD, false);
        if (stand == null) {
            g.drawString(font, "Lade …", left + 8, oben() + 4, GRAU, false);
            super.render(g, mx, my, pt);
            return;
        }
        List<AbstimmungNetz.Eintrag> l = stand.eintraege();
        if (l.isEmpty()) g.drawString(font, "Gerade gibt es keine Wahl und keine Abstimmung für dich.", left + 8, oben() + 4, GRAU, false);
        g.enableScissor(left + 2, oben(), left + W - 2, unten());
        for (int i = 0; i < l.size() && i < bereiche.size(); i++) {
            AbstimmungNetz.Eintrag e = l.get(i);
            int y = bereiche.get(i)[0], h = bereiche.get(i)[1];
            if (y + h < oben() || y > unten()) continue;
            g.fill(left + 6, y, left + W - 6, y + h - 4, e.beendet() ? 0x20FFFFFF : 0x40FFFFFF);
            g.drawString(font, font.plainSubstrByWidth(e.wo() + ": " + e.titel(), W - 24), left + 10, y + 3, e.beendet() ? GRAU : WEISS, false);
            String info;
            int farbe = GRAU;
            if (e.beendet()) {
                info = "Ergebnis: " + e.ergebnis();
                g.drawString(font, font.plainSubstrByWidth(info, W - 24), left + 10, y + 13, GRAU, false);
                g.drawString(font, font.plainSubstrByWidth(e.eigene().isEmpty() ? "" : "Deine Stimme: " + e.eigene(), W - 24), left + 10, y + 24, 0xFF808080, false);
                continue;
            }
            if (!e.darf()) {
                info = e.grund();
                farbe = ROT;
            } else {
                info = "noch " + rest(e.restMs()) + (e.eigene().isEmpty() ? ", du hast noch nicht abgestimmt" : ", deine Stimme: " + e.eigene())
                        + (e.stimmen().isEmpty() ? ", Zwischenstand geheim" : "") + (e.discord() ? ", auch im Discord" : "");
                if (e.eigene().isEmpty()) farbe = GOLD;
            }
            g.drawString(font, font.plainSubstrByWidth(info, W - 24), left + 10, y + 13, farbe, false);
        }
        g.disableScissor();
        if (System.currentTimeMillis() < meldungBis) {
            g.drawString(font, font.plainSubstrByWidth(meldung.replaceAll("§[0-9a-fk-or]", ""), W - 16), left + 8, top + H - 13,
                    meldung.startsWith("§c") ? ROT : meldung.startsWith("§a") ? GRUEN : GRAU, false);
        } else {
            g.drawString(font, "Stimmen lassen sich bis zum Ende ändern.", left + 8, top + H - 13, 0xFF707070, false);
        }
        super.render(g, mx, my, pt);
    }

    private static String rest(long ms) {
        long min = Math.max(1, ms / 60_000);
        if (min >= 48 * 60) return (min / 1440) + " Tage";
        if (min >= 120) return (min / 60) + " Stunden";
        return min + " Minuten";
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int alt = scroll;
        scroll = Math.max(0, scroll - (int) Math.signum(delta) * 20);
        if (scroll != alt) rebuildWidgets();
        return true;
    }

    @Override
    public void removed() {
        senden(-1, "");
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
