package de.niklasmetzger.crownscore.client;

import de.niklasmetzger.crownscore.boerse.BoerseNetz;
import de.niklasmetzger.crownscore.net.CcNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Oberflaeche der Warenboerse. Der Server schickt den ganzen Stand (Auftraege, Lager, Konto), die Oberflaeche schickt
 * nur Handlungen zurueck und bekommt danach einen neuen Stand. Eingaben bleiben beim Aktualisieren erhalten.
 * Ein Angebot kann bis zu drei Preise zur Wahl haben (je Geld und/oder ein Gegenstand), ein Gesuch genau einen.
 */
public class BoerseScreen extends Screen {
    private static final int W = 384, H = 244, ZEILE = 22, PREISE = 3;
    private static final String[] REITER = {"Angebote", "Gesuche", "Meine", "Neuer Auftrag", "Abholfach", "Preise"};
    private static final int[] REITER_B = {60, 56, 48, 80, 62, 50};
    private static final int GOLD = 0xFFE8C267, GRAU = 0xFFA0A0A0, WEISS = 0xFFFFFFFF, ROT = 0xFFFF6B6B, GRUEN = 0xFF7CDB7C;

    private static BoerseNetz.Stand stand;
    private static String meldung = "";
    private static long meldungBis;

    // Zustand, der ein Neuaufbauen (Fenstergroesse) uebersteht
    private static int reiter;
    private static boolean neuGesuch;
    private static ItemStack neuWare = ItemStack.EMPTY;
    private static final ItemStack[] neuItem = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    private static final String[] sGeld = {"", "", ""}, sItemMenge = {"1", "1", "1"};
    private static int preisZeilen = 1;
    private static String sSuche = "", sLose = "1", sMenge = "64", sAnzahl = "1", sPicker = "", sFrist = "";
    private static BoerseNetz.Preise preisDaten;
    private static ItemStack preisWahl = ItemStack.EMPTY;
    /** Welches Feld die Auswahl rechts fuellt: 0 = Ware, 1..3 = Gegenstand von Preis 1..3. */
    private static int pickerZiel;

    private int left, top, scroll, pickerScroll;
    /** Auftrag, fuer den gerade der Preis gewaehlt wird (0 = keiner). */
    private long wahlId;
    private EditBox suche, lose, menge, anzahl, picker, frist;
    private final EditBox[] geld = new EditBox[PREISE], itemMenge = new EditBox[PREISE];
    private Button erstellen, insLager, insInventar, typAngebot, typGesuch, mehr;
    private final Button[] weg = new Button[PREISE];

    public BoerseScreen() {
        super(Component.literal("Warenbörse"));
    }

    /** Preisverlauf vom Server (Reiter Preise). */
    public static void preise(BoerseNetz.Preise p) {
        preisDaten = p;
        if (preisWahl.isEmpty() && !p.liste().isEmpty()) preisWahl = p.liste().get(0).item();
    }

    /** Neuer Stand vom Server. */
    public static void stand(BoerseNetz.Stand s) {
        stand = s;
        if (!s.meldung().isEmpty()) {
            meldung = s.meldung();
            meldungBis = System.currentTimeMillis() + 10_000;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BoerseScreen b) b.clampScroll();
        else if (s.oeffnen()) mc.setScreen(new BoerseScreen());
    }

    private static void senden(BoerseNetz.Aktion a) {
        CcNetwork.CHANNEL.sendToServer(a);
    }

    private int preisY(int i) {
        return top + 140 + i * 20;
    }

    @Override
    protected void init() {
        left = Math.max(4, (width - W) / 2);
        top = Math.max(4, (height - H) / 2);
        int bx = left + 8;
        for (int i = 0; i < REITER.length; i++) {
            final int r = i;
            addRenderableWidget(Button.builder(Component.literal(REITER[i]), b -> {
                reiter = r;
                scroll = 0;
                wahlId = 0;
                if (r == 5) senden(BoerseNetz.Aktion.einfach(BoerseNetz.Aktion.PREISE, 0, 0));
                sichtbar();
            }).bounds(bx, top + 30, REITER_B[i], 16).build());
            bx += REITER_B[i] + 3;
        }
        suche = feld(left + 8, top + 52, 150, sSuche, s -> {
            sSuche = s;
            scroll = 0;
        });
        lose = feld(left + W - 44, top + 52, 36, sLose, s -> sLose = s);
        // Neuer Auftrag, linke Spalte
        int lx = left + 8;
        menge = feld(lx + 92, top + 98, 60, sMenge, s -> sMenge = s);
        anzahl = feld(lx + 92, top + 118, 60, sAnzahl, s -> sAnzahl = s);
        frist = feld(lx + 140, top + 70, 26, sFrist, s -> sFrist = s);
        frist.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Frist in Tagen (leer = ohne). Danach wird der Auftrag geschlossen und was noch in Treuhand liegt, geht zurück. Ein Gesuch mit Frist ist ein Lieferauftrag.")));
        for (int i = 0; i < PREISE; i++) {
            final int k = i;
            geld[i] = feld(lx + 44, preisY(i), 46, sGeld[i], s -> sGeld[k] = s);
            geld[i].setHint(Component.literal("Geld").withStyle(ChatFormatting.DARK_GRAY));
            itemMenge[i] = feld(lx + 124, preisY(i), 34, sItemMenge[i], s -> sItemMenge[k] = s);
            weg[i] = addRenderableWidget(Button.builder(Component.literal("x"), b -> preisEntfernen(k)).bounds(lx + 162, preisY(i), 14, 14).build());
        }
        mehr = addRenderableWidget(Button.builder(Component.literal("+ weitere Möglichkeit"), b -> {
            if (preisZeilen < PREISE) preisZeilen++;
            sichtbar();
        }).bounds(lx, top + 140, 120, 14).build());
        picker = feld(left + 196, top + 68, 180, sPicker, s -> {
            sPicker = s;
            pickerScroll = 0;
        });
        typAngebot = addRenderableWidget(Button.builder(Component.literal("Angebot"), b -> typ(false)).bounds(lx, top + 54, 86, 16).build());
        typGesuch = addRenderableWidget(Button.builder(Component.literal("Gesuch"), b -> typ(true)).bounds(lx + 90, top + 54, 86, 16).build());
        erstellen = addRenderableWidget(Button.builder(Component.literal("Auftrag erstellen"), b -> erstellen())
                .bounds(left + 196, top + H - 40, 180, 18).build());
        insLager = addRenderableWidget(Button.builder(Component.literal("Alles ins Lager"),
                b -> senden(BoerseNetz.Aktion.einfach(BoerseNetz.Aktion.ABHOLEN_LAGER, 0, 0))).bounds(left + 8, top + H - 48, 120, 18).build());
        insInventar = addRenderableWidget(Button.builder(Component.literal("Alles ins Inventar"),
                b -> senden(BoerseNetz.Aktion.einfach(BoerseNetz.Aktion.ABHOLEN_INVENTAR, 0, 0))).bounds(left + 134, top + H - 48, 120, 18).build());
        sichtbar();
    }

    private void typ(boolean gesuch) {
        neuGesuch = gesuch;
        neuWare = ItemStack.EMPTY;
        Arrays.fill(neuItem, ItemStack.EMPTY);
        if (gesuch) preisZeilen = 1;
        pickerZiel = 0;
        sichtbar();
    }

    private void preisEntfernen(int k) {
        for (int i = k; i < PREISE - 1; i++) {
            neuItem[i] = neuItem[i + 1];
            sGeld[i] = sGeld[i + 1];
            sItemMenge[i] = sItemMenge[i + 1];
        }
        neuItem[PREISE - 1] = ItemStack.EMPTY;
        sGeld[PREISE - 1] = "";
        sItemMenge[PREISE - 1] = "1";
        preisZeilen = Math.max(1, preisZeilen - 1);
        for (int i = 0; i < PREISE; i++) {
            geld[i].setValue(sGeld[i]);
            itemMenge[i].setValue(sItemMenge[i]);
        }
        if (pickerZiel > preisZeilen) pickerZiel = 0;
        sichtbar();
    }

    private EditBox feld(int x, int y, int w, String wert, java.util.function.Consumer<String> aenderung) {
        EditBox e = new EditBox(font, x, y, w, 14, Component.empty());
        e.setMaxLength(40);
        e.setValue(wert);
        e.setResponder(aenderung);
        addRenderableWidget(e);
        return e;
    }

    private void sichtbar() {
        boolean liste = reiter <= 2, neu = reiter == 3, fach = reiter == 4;
        suche.visible = liste || reiter == 5;
        frist.visible = neu;
        lose.visible = reiter <= 1;
        menge.visible = neu;
        anzahl.visible = neu;
        picker.visible = neu;
        for (int i = 0; i < PREISE; i++) {
            boolean z = neu && i < preisZeilen;
            geld[i].visible = z;
            itemMenge[i].visible = z;
            weg[i].visible = z && preisZeilen > 1;
        }
        mehr.visible = neu && !neuGesuch && preisZeilen < PREISE;
        mehr.setY(preisY(preisZeilen));
        erstellen.visible = neu;
        insLager.visible = fach;
        insInventar.visible = fach;
        typAngebot.visible = neu;
        typGesuch.visible = neu;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Daten fuer die Anzeige -----------------------------------------------

    private static long imLager(ItemStack s) {
        if (stand == null || s.isEmpty()) return 0;
        long n = 0;
        for (BoerseNetz.Posten p : stand.bestand()) if (BoerseNetz.passt(s, p.item())) n += p.anzahl();
        return n;
    }

    private List<BoerseNetz.Eintrag> liste() {
        List<BoerseNetz.Eintrag> l = new ArrayList<>();
        if (stand == null) return l;
        String f = sSuche.trim().toLowerCase(Locale.ROOT);
        for (BoerseNetz.Eintrag e : stand.auftraege()) {
            boolean passt = switch (reiter) {
                case 0 -> !e.gesuch() && !e.eigen();
                case 1 -> e.gesuch() && !e.eigen();
                default -> e.eigen();
            };
            if (!passt) continue;
            boolean treffer = f.isEmpty() || BoerseNetz.anzeige(e.ware()).getString().toLowerCase(Locale.ROOT).contains(f)
                    || e.name().toLowerCase(Locale.ROOT).contains(f);
            for (BoerseNetz.Preis p : e.preise()) {
                if (p.mitItem() && BoerseNetz.anzeige(p.item()).getString().toLowerCase(Locale.ROOT).contains(f)) treffer = true;
            }
            if (treffer) l.add(e);
        }
        return l;
    }

    /** Gegenstaende fuer die Auswahl: aus dem Lager (was man gibt) oder alle (was man haben will). */
    private boolean auswahlAusLager() {
        return pickerZiel == 0 ? !neuGesuch : neuGesuch;
    }

    private List<BoerseNetz.Posten> auswahl() {
        String f = sPicker.trim().toLowerCase(Locale.ROOT);
        List<BoerseNetz.Posten> l = new ArrayList<>();
        if (auswahlAusLager()) {
            if (stand != null) for (BoerseNetz.Posten p : stand.bestand()) if (passt(p.item(), f)) l.add(p);
        } else {
            for (ItemStack s : alleGegenstaende()) {
                if (passt(s, f)) l.add(new BoerseNetz.Posten(s, imLager(s)));
                if (l.size() >= 1500) break;
            }
        }
        return l;
    }

    private static List<ItemStack> alle;

    /**
     * Alle Gegenstaende wie im Kreativ-Inventar, also auch jedes Verzauberungsbuch je Stufe, Traenke, Pfeile usw.
     * Faellt auf die Grundtypen zurueck, falls die Kreativ-Reiter nicht gebaut werden koennen.
     */
    private static List<ItemStack> alleGegenstaende() {
        if (alle != null) return alle;
        List<ItemStack> l = new ArrayList<>();
        java.util.Set<Item> drin = new java.util.HashSet<>();
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null && mc.level != null) {
                net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), false, mc.level.registryAccess());
                for (ItemStack s : net.minecraft.world.item.CreativeModeTabs.searchTab().getDisplayItems()) {
                    if (s.isEmpty()) continue;
                    l.add(s.copyWithCount(1));
                    drin.add(s.getItem());
                }
            }
        } catch (RuntimeException e) {
            l.clear();
            drin.clear();
        }
        // Was in keinem Reiter steht (z.B. von Mods), als Grundtyp dazu
        for (Item it : BuiltInRegistries.ITEM) {
            if (it != Items.AIR && !drin.contains(it)) l.add(new ItemStack(it));
        }
        alle = l;
        return l;
    }

    private static boolean passt(ItemStack s, String f) {
        if (f.isEmpty()) return true;
        if (BoerseNetz.anzeige(s).getString().toLowerCase(Locale.ROOT).contains(f)
                || BuiltInRegistries.ITEM.getKey(s.getItem()).toString().contains(f)) return true;
        // auch die englische ID der Verzauberung, z.B. "mending" oder "sharpness"
        for (var e : net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(s).keySet()) {
            var id = BuiltInRegistries.ENCHANTMENT.getKey(e);
            if (id != null && id.getPath().contains(f.replace(' ', '_'))) return true;
        }
        return false;
    }

    /** Kurzer Name: bei Verzauberungsbuechern nur die Verzauberung (das Buch zeigt das Bild). */
    private static String kurz(ItemStack s) {
        String voll = BoerseNetz.anzeige(s).getString();
        if (s.is(Items.ENCHANTED_BOOK)) {
            int i = voll.indexOf(" (");
            if (i > 0 && voll.endsWith(")")) return voll.substring(i + 2, voll.length() - 1);
        }
        return voll;
    }

    private static String zahl(long n) {
        return String.format(Locale.GERMANY, "%,d", n);
    }

    private static String geldText(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) return String.format(Locale.GERMANY, "%,.0f", v);
        return String.format(Locale.GERMANY, "%,.2f", v);
    }

    private static int zahlAus(String s, int def) {
        try {
            return Integer.parseInt(s.trim().replace(".", ""));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double geldAus(String s) {
        try {
            String t = s.trim().replace(".", "").replace(',', '.');
            return t.isEmpty() ? 0 : Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String preisText(BoerseNetz.Preis p, long lose) {
        String g = p.geld() > 0 ? geldText(p.geld() * lose) + " Geld" : "";
        if (p.mitItem()) g += (g.isEmpty() ? "" : " + ") + zahl((long) p.menge() * lose) + "× " + BoerseNetz.anzeige(p.item()).getString();
        return g;
    }

    private static String preise(BoerseNetz.Eintrag e) {
        List<String> l = new ArrayList<>();
        for (BoerseNetz.Preis p : e.preise()) l.add(preisText(p, 1));
        return String.join(" oder ", l);
    }

    /** Kann der Spieler den Preis zahlen (Gegenstand im Lager)? Geld prueft der Server. */
    private static boolean zahlbar(BoerseNetz.Preis p) {
        return !p.mitItem() || (stand.lagerBereit() && imLager(p.item()) >= p.menge());
    }

    // ---- Zeichnen ---------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left, top, left + W, top + H, 0xF0201810);
        g.fill(left, top, left + W, top + 1, 0xFF8A6A30);
        g.fill(left, top + H - 1, left + W, top + H, 0xFF8A6A30);
        g.fill(left, top, left + 1, top + H, 0xFF8A6A30);
        g.fill(left + W - 1, top, left + W, top + H, 0xFF8A6A30);
        g.drawString(font, "Warenbörse", left + 8, top + 7, GOLD, false);
        if (stand != null) {
            String k = stand.konto() + ": " + geldText(stand.kontostand());
            g.drawString(font, k, left + W - 8 - font.width(k), top + 7, WEISS, false);
            String an = stand.anschluss().isEmpty() ? "Ohne Lager: ansehen und Geld-Käufe. Mit Lager handeln am Börsen-Anschluss." : stand.anschluss();
            g.drawString(font, font.plainSubstrByWidth(an, W - 16), left + 8, top + 18, stand.lagerBereit() || stand.anschluss().isEmpty() ? GRAU : ROT, false);
        }
        super.render(g, mx, my, pt);
        if (reiter <= 2) liste(g, mx, my);
        else if (reiter == 3) neu(g, mx, my);
        else if (reiter == 4) fach(g, mx, my);
        else preisVerlauf(g, mx, my);
        if (System.currentTimeMillis() < meldungBis) {
            g.drawString(font, font.plainSubstrByWidth(meldung.replaceAll("§[0-9a-fk-or]", ""), W - 16), left + 8, top + H - 12,
                    meldung.startsWith("§c") ? ROT : meldung.startsWith("§a") ? GRUEN : GRAU, false);
        } else if (stand != null && stand.gebuehr() > 0) {
            g.drawString(font, "Gebühr deiner Nation beim Verkauf: " + geldText(stand.gebuehr()) + " % vom Geld an die Staatskasse", left + 8, top + H - 12, 0xFF707070, false);
        }
        if (wahlId != 0) wahl(g, mx, my);
    }

    private int listeOben() {
        return top + 72;
    }

    private int sichtbareZeilen() {
        return (top + H - 22 - listeOben()) / ZEILE;
    }

    private void liste(GuiGraphics g, int mx, int my) {
        if (reiter <= 1) g.drawString(font, "Lose:", left + W - 74, top + 55, GRAU, false);
        List<BoerseNetz.Eintrag> l = liste();
        int y = listeOben();
        if (l.isEmpty()) {
            g.drawString(font, reiter == 2 ? "Du hast keine offenen Aufträge." : "Keine Aufträge.", left + 12, y + 6, GRAU, false);
            return;
        }
        ItemStack tip = ItemStack.EMPTY;
        for (int i = scroll; i < l.size() && i < scroll + sichtbareZeilen(); i++, y += ZEILE) {
            BoerseNetz.Eintrag e = l.get(i);
            g.fill(left + 6, y, left + W - 6, y + ZEILE - 2, (i % 2 == 0) ? 0x40FFFFFF : 0x20FFFFFF);
            g.renderItem(e.ware(), left + 9, y + 2);
            String kopf = font.plainSubstrByWidth(zahl(e.menge()) + "× " + BoerseNetz.anzeige(e.ware()).getString(), 150);
            g.drawString(font, kopf, left + 30, y + 2, WEISS, false);
            String lose = "  " + e.lose() + (e.loseGesamt() > 1 ? "/" + e.loseGesamt() : "") + (e.lose() == 1 && e.loseGesamt() == 1 ? " Los" : " Lose")
                    + (e.frist() > 0 ? " · noch " + rest(e.frist()) : "");
            g.drawString(font, lose, left + 30 + font.width(kopf), y + 2, 0xFF8C7A5A, false);
            g.drawString(font, font.plainSubstrByWidth((e.gesuch() ? "zahlt " : "für ") + preise(e), 200), left + 30, y + 11, GRAU, false);
            String rechts = font.plainSubstrByWidth(e.name(), 110);
            g.drawString(font, rechts, left + W - 86 - font.width(rechts), y + 2, 0xFFC8B48A, false);
            // "Du hast": beim Gesuch die Ware, beim Angebot mit genau einem Preis dessen Gegenstand
            ItemStack brauche = e.gesuch() ? e.ware() : e.preise().size() == 1 && e.preise().get(0).mitItem() ? e.preise().get(0).item() : ItemStack.EMPTY;
            if (!e.eigen() && !brauche.isEmpty() && stand.lagerBereit()) {
                long hast = imLager(brauche);
                long noetig = e.gesuch() ? e.menge() : e.preise().get(0).menge();
                String h = "Du hast " + zahl(hast);
                g.drawString(font, h, left + W - 86 - font.width(h), y + 11, hast >= noetig ? GRUEN : ROT, false);
            } else if (!e.eigen() && !e.gesuch() && e.preise().size() > 1) {
                String h = e.preise().size() + " Preise zur Wahl";
                g.drawString(font, h, left + W - 86 - font.width(h), y + 11, GOLD, false);
            }
            knopf(g, mx, my, left + W - 80, y + 2, 70, reiter == 2 ? "Zurückziehen" : e.gesuch() ? "Liefern" : "Kaufen", aktiv(e));
            if (wahlId == 0 && mx >= left + 8 && mx < left + 26 && my >= y + 2 && my < y + 18) tip = e.ware();
        }
        if (l.size() > sichtbareZeilen()) {
            String s = (scroll + 1) + "-" + Math.min(l.size(), scroll + sichtbareZeilen()) + " von " + l.size();
            g.drawString(font, s, left + 165, top + 55, GRAU, false);
        }
        if (!tip.isEmpty()) g.renderTooltip(font, tip, mx, my);
    }

    private boolean aktiv(BoerseNetz.Eintrag e) {
        if (e.eigen()) return true;
        if (e.gesuch()) return stand.lagerBereit();
        for (BoerseNetz.Preis p : e.preise()) if (!p.mitItem() || stand.lagerBereit()) return true;
        return false;
    }

    private BoerseNetz.Eintrag eintrag(long id) {
        if (stand == null) return null;
        for (BoerseNetz.Eintrag e : stand.auftraege()) if (e.id() == id) return e;
        return null;
    }

    /** Fenster zur Wahl des Preises beim Kauf eines Angebots mit mehreren Preisen. */
    private void wahl(GuiGraphics g, int mx, int my) {
        BoerseNetz.Eintrag e = eintrag(wahlId);
        if (e == null) {
            wahlId = 0;
            return;
        }
        int lose = Math.max(1, Math.min(e.lose(), zahlAus(sLose, 1)));
        int w = 260, h = 34 + e.preise().size() * 24, x = left + (W - w) / 2, y = top + 70;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFE8C267);
        g.fill(x, y, x + w, y + h, 0xFF2A2014);
        g.drawString(font, font.plainSubstrByWidth("Womit zahlst du für " + zahl((long) e.menge() * lose) + "× " + BoerseNetz.anzeige(e.ware()).getString() + "?", w - 12),
                x + 6, y + 6, GOLD, false);
        for (int i = 0; i < e.preise().size(); i++) {
            BoerseNetz.Preis p = e.preise().get(i);
            int by = y + 20 + i * 24;
            boolean ok = zahlbar(new BoerseNetz.Preis(p.geld(), p.item(), p.menge() * lose));
            knopf(g, mx, my, x + 6, by, w - 12, preisText(p, lose), ok);
            if (p.mitItem()) {
                String lag = "im Lager " + zahl(imLager(p.item()));
                g.drawString(font, lag, x + w - 10 - font.width(lag), by + 4, ok ? GRUEN : ROT, false);
            }
        }
        g.drawString(font, "Abbrechen: Esc oder daneben klicken", x + 6, y + h - 10, 0xFF808080, false);
        g.pose().popPose();
    }

    private void knopf(GuiGraphics g, int mx, int my, int x, int y, int w, String text, boolean aktiv) {
        boolean ueber = aktiv && mx >= x && mx < x + w && my >= y && my < y + 16;
        g.fill(x, y, x + w, y + 16, !aktiv ? 0xFF3A3A3A : ueber ? 0xFF8A6A30 : 0xFF5C4620);
        String t = font.plainSubstrByWidth(text, w - 6);
        g.drawString(font, t, x + (w - font.width(t)) / 2, y + 4, aktiv ? WEISS : 0xFF808080, false);
    }

    private void slot(GuiGraphics g, int x, int y, ItemStack s, boolean markiert) {
        g.fill(x, y, x + 18, y + 18, markiert ? 0xFFE8C267 : 0xFF6B5532);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF1A140C);
        if (!s.isEmpty()) g.renderItem(s, x + 1, y + 1);
    }

    private List<BoerseNetz.Preis> eingegebenePreise() {
        List<BoerseNetz.Preis> l = new ArrayList<>();
        for (int i = 0; i < preisZeilen; i++) {
            double gp = geldAus(sGeld[i]);
            boolean item = !neuItem[i].isEmpty();
            if (gp <= 0 && !item) continue;
            l.add(new BoerseNetz.Preis(Math.max(0, gp), neuItem[i], item ? zahlAus(sItemMenge[i], 0) : 0));
        }
        return l;
    }

    private void neu(GuiGraphics g, int mx, int my) {
        int lx = left + 8;
        g.drawString(font, neuGesuch ? "▶ Du suchst etwas" : "▶ Du bietest an", lx, top + 73, GOLD, false);
        g.drawString(font, "Frist", lx + 112, top + 73, GRAU, false);
        g.drawString(font, "T.", lx + 169, top + 73, GRAU, false);
        g.drawString(font, neuGesuch ? "Gesucht:" : "Ware:", lx, top + 87, GRAU, false);
        slot(g, lx + 92, top + 80, neuWare, pickerZiel == 0);
        g.drawString(font, font.plainSubstrByWidth(neuWare.isEmpty() ? "rechts auswählen" : kurz(neuWare), 64), lx + 114, top + 86,
                neuWare.isEmpty() ? 0xFF707070 : WEISS, false);
        g.drawString(font, "Menge pro Los:", lx, top + 101, GRAU, false);
        g.drawString(font, "Anzahl Lose:", lx, top + 121, GRAU, false);
        for (int i = 0; i < preisZeilen; i++) {
            int y = preisY(i);
            g.drawString(font, neuGesuch ? "Du gibst" : (preisZeilen > 1 ? (i == 0 ? "Preis" : "oder") : "Preis"), lx, y + 3, GRAU, false);
            g.drawString(font, "+", lx + 92, y + 3, GRAU, false);
            slot(g, lx + 99, y - 2, neuItem[i], pickerZiel == i + 1);
            g.drawString(font, "×", lx + 119, y + 3, GRAU, false);
        }
        // Zusammenfassung
        int m = zahlAus(sMenge, 0), n = zahlAus(sAnzahl, 0);
        List<String> z = new ArrayList<>();
        if (!neuWare.isEmpty() && m > 0 && n > 0) {
            long gesamt = (long) m * n;
            if (!neuGesuch) {
                long hast = imLager(neuWare);
                z.add((hast >= gesamt ? "§a" : "§c") + "Du gibst " + zahl(gesamt) + "× " + kurz(neuWare) + " (im Lager " + zahl(hast) + ")");
            } else {
                z.add("§7Du bekommst " + zahl(gesamt) + "× " + kurz(neuWare));
            }
            List<BoerseNetz.Preis> pr = eingegebenePreise();
            if (!pr.isEmpty()) {
                if (neuGesuch) {
                    BoerseNetz.Preis p = pr.get(0);
                    boolean ok = !p.mitItem() || imLager(p.item()) >= (long) p.menge() * n;
                    z.add((ok ? "§a" : "§c") + "Du gibst " + preisText(p, n) + (p.mitItem() ? " (im Lager " + zahl(imLager(p.item())) + ")" : ""));
                } else {
                    List<String> t = new ArrayList<>();
                    for (BoerseNetz.Preis p : pr) t.add(preisText(p, n));
                    z.add("§7Du bekommst " + String.join(" oder ", t));
                }
            }
        }
        double ft = geldAus(sFrist);
        if (ft > 0 && ft <= 60) z.add("§7" + (neuGesuch ? "Lieferauftrag, " : "") + "läuft " + rest((long) (ft * 24) * 3_600_000L) + ", danach geht der Rest zurück");
        int zy = top + 204;
        for (String s : z) {
            g.drawString(font, font.plainSubstrByWidth(s.substring(2), 182), lx, zy, s.startsWith("§a") ? GRUEN : s.startsWith("§c") ? ROT : GRAU, false);
            zy += 10;
        }
        // Auswahl rechts
        int px = left + 196, py = top + 86;
        boolean ausLager = auswahlAusLager();
        g.drawString(font, (pickerZiel == 0 ? (neuGesuch ? "Gesucht" : "Ware") : "Gegenstand für Preis " + pickerZiel)
                + (ausLager ? " aus deinem Lager:" : ", alle:"), px, top + 56, GOLD, false);
        if (ausLager && (stand == null || !stand.lagerBereit())) {
            g.drawString(font, "Kein Lager angeschlossen.", px, py + 4, ROT, false);
            return;
        }
        List<BoerseNetz.Posten> l = auswahl();
        int spalten = 10, zeilen = pickerZeilen();
        ItemStack tip = ItemStack.EMPTY;
        long tipAnz = 0;
        ItemStack aktuell = pickerZiel == 0 ? neuWare : neuItem[pickerZiel - 1];
        for (int i = pickerScroll * spalten, k = 0; i < l.size() && k < spalten * zeilen; i++, k++) {
            int x = px + (k % spalten) * 18, y = py + (k / spalten) * 18;
            BoerseNetz.Posten p = l.get(i);
            slot(g, x, y, p.item(), ItemStack.isSameItemSameTags(aktuell, p.item()));
            if (ausLager) {
                String a = kurz(p.anzahl());
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.drawString(font, a, x + 18 - font.width(a), y + 10, WEISS, true);
                g.pose().popPose();
            }
            if (mx >= x && mx < x + 18 && my >= y && my < y + 18) {
                tip = p.item();
                tipAnz = p.anzahl();
            }
        }
        if (!tip.isEmpty() && wahlId == 0) {
            List<Component> t = new ArrayList<>(getTooltipFromItem(minecraft, tip));
            if (tipAnz > 0) t.add(Component.literal("Im Lager: " + zahl(tipAnz)).withStyle(ChatFormatting.GREEN));
            g.renderComponentTooltip(font, t, mx, my);
        }
    }

    /** Restzeit kurz: "3 T.", "5 Std.", "12 Min.". */
    private static String rest(long ms) {
        long min = Math.max(1, ms / 60_000);
        if (min >= 48 * 60) return (min / 1440) + " T.";
        if (min >= 120) return (min / 60) + " Std.";
        return min + " Min.";
    }

    private List<BoerseNetz.PreisInfo> preisListe() {
        List<BoerseNetz.PreisInfo> l = new ArrayList<>();
        if (preisDaten == null) return l;
        String f = sSuche.trim().toLowerCase(Locale.ROOT);
        for (BoerseNetz.PreisInfo p : preisDaten.liste()) if (f.isEmpty() || passt(p.item(), f)) l.add(p);
        return l;
    }

    /** Reiter Preise: links die gehandelten Gegenstaende, rechts der Verlauf der letzten 30 Tage. */
    private void preisVerlauf(GuiGraphics g, int mx, int my) {
        g.drawString(font, "Preis je Stück, nur Käufe gegen Geld", left + 196, top + 55, GRAU, false);
        List<BoerseNetz.PreisInfo> l = preisListe();
        int y = listeOben();
        if (preisDaten == null) {
            g.drawString(font, "Lade …", left + 12, y + 6, GRAU, false);
            return;
        }
        if (l.isEmpty()) {
            g.drawString(font, "Noch keine Abschlüsse gegen Geld.", left + 12, y + 6, GRAU, false);
            return;
        }
        BoerseNetz.PreisInfo wahl = null;
        for (BoerseNetz.PreisInfo p : l) if (ItemStack.isSameItemSameTags(p.item(), preisWahl)) wahl = p;
        if (wahl == null) {
            wahl = l.get(0);
            preisWahl = wahl.item();
        }
        ItemStack tip = ItemStack.EMPTY;
        for (int i = scroll; i < l.size() && i < scroll + sichtbareZeilen(); i++, y += ZEILE) {
            BoerseNetz.PreisInfo p = l.get(i);
            g.fill(left + 6, y, left + 190, y + ZEILE - 2, p == wahl ? 0x60E8C267 : (i % 2 == 0) ? 0x40FFFFFF : 0x20FFFFFF);
            g.renderItem(p.item(), left + 9, y + 2);
            g.drawString(font, font.plainSubstrByWidth(BoerseNetz.anzeige(p.item()).getString(), 150), left + 30, y + 2, WEISS, false);
            String t = geldText(p.letzter()) + (Double.isNaN(p.schnitt7()) ? "" : " · Ø7T " + geldText(p.schnitt7()));
            g.drawString(font, font.plainSubstrByWidth(t, 156), left + 30, y + 11, GRAU, false);
            if (mx >= left + 8 && mx < left + 26 && my >= y + 2 && my < y + 18) tip = p.item();
        }
        // Diagramm
        int cx = left + 200, cy = listeOben() + 24, cw = W - 212, ch = 90;
        g.renderItem(wahl.item(), left + 196, listeOben());
        g.drawString(font, font.plainSubstrByWidth(BoerseNetz.anzeige(wahl.item()).getString(), cw - 16), left + 216, listeOben() + 4, GOLD, false);
        double lo = Double.MAX_VALUE, hi = 0;
        for (double v : wahl.tage()) {
            if (Double.isNaN(v)) continue;
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        g.fill(cx, cy, cx + cw, cy + ch, 0x30000000);
        if (hi > 0) {
            if (hi - lo < hi * 0.1) {
                lo = Math.max(0, lo - hi * 0.1);
                hi = hi * 1.1;
            }
            double[] t = wahl.tage();
            int n = t.length, px = -1, py = -1;
            for (int i = 0; i < n; i++) {
                if (Double.isNaN(t[i])) continue;
                int x = cx + 2 + (int) ((cw - 4) * (i / (double) Math.max(1, n - 1)));
                int yy = cy + ch - 3 - (int) ((ch - 6) * ((t[i] - lo) / Math.max(1e-9, hi - lo)));
                if (px >= 0) linie(g, px, py, x, yy, GOLD);
                g.fill(x - 1, yy - 1, x + 2, yy + 2, WEISS);
                px = x;
                py = yy;
            }
            g.drawString(font, geldText(hi), cx + 2, cy + 2, 0xFF909090, false);
            g.drawString(font, geldText(lo), cx + 2, cy + ch - 10, 0xFF909090, false);
        }
        g.drawString(font, "vor 30 Tagen", cx, cy + ch + 2, 0xFF707070, false);
        g.drawString(font, "heute", cx + cw - font.width("heute"), cy + ch + 2, 0xFF707070, false);
        int zy = cy + ch + 14;
        g.drawString(font, "Letzter Preis: " + geldText(wahl.letzter()), cx, zy, WEISS, false);
        g.drawString(font, font.plainSubstrByWidth("Ø 7 Tage: " + (Double.isNaN(wahl.schnitt7()) ? "keine Käufe"
                : geldText(wahl.schnitt7()) + " (" + zahl(wahl.menge7()) + " Stück)"), cw), cx, zy + 10, GRAU, false);
        g.drawString(font, font.plainSubstrByWidth("30 Tage: " + zahl(wahl.menge30()) + " Stück"
                + (Double.isNaN(wahl.min30()) ? "" : ", " + geldText(wahl.min30()) + " bis " + geldText(wahl.max30())), cw), cx, zy + 20, GRAU, false);
        if (!tip.isEmpty()) g.renderTooltip(font, tip, mx, my);
    }

    private static void linie(GuiGraphics g, int x0, int y0, int x1, int y1, int farbe) {
        int schritte = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= schritte; i++) {
            int x = x0 + (x1 - x0) * i / Math.max(1, schritte), y = y0 + (y1 - y0) * i / Math.max(1, schritte);
            g.fill(x, y, x + 1, y + 1, farbe);
        }
    }

    private int pickerZeilen() {
        return (top + H - 44 - (top + 86)) / 18;
    }

    private static String kurz(long n) {
        if (n >= 1_000_000) return (n / 1_000_000) + "M";
        if (n >= 10_000) return (n / 1000) + "k";
        return String.valueOf(n);
    }

    private void fach(GuiGraphics g, int mx, int my) {
        List<BoerseNetz.Posten> l = stand == null ? List.of() : stand.abholfach();
        g.drawString(font, "Was nicht ins Lager gepasst hat oder ohne Lager gekauft wurde:", left + 8, top + 54, GRAU, false);
        insLager.active = stand != null && stand.lagerBereit() && !l.isEmpty();
        insInventar.active = !l.isEmpty();
        if (l.isEmpty()) {
            g.drawString(font, "Das Abholfach ist leer.", left + 12, top + 72, GRAU, false);
            return;
        }
        ItemStack tip = ItemStack.EMPTY;
        for (int k = 0; k < l.size() && k < 60; k++) {
            int x = left + 10 + (k % 12) * 30, y = top + 68 + (k / 12) * 26;
            slot(g, x, y, l.get(k).item(), false);
            g.drawString(font, kurz(l.get(k).anzahl()), x + 1, y + 19, WEISS, false);
            if (mx >= x && mx < x + 18 && my >= y && my < y + 18) tip = l.get(k).item();
        }
        if (!tip.isEmpty()) g.renderTooltip(font, tip, mx, my);
    }

    // ---- Eingaben ---------------------------------------------------------------

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (wahlId != 0 && key == 256) { // Esc schliesst nur die Preiswahl
            wahlId = 0;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (wahlId != 0) {
            BoerseNetz.Eintrag e = eintrag(wahlId);
            if (e != null) {
                int lose = Math.max(1, Math.min(e.lose(), zahlAus(sLose, 1)));
                int w = 260, x = left + (W - w) / 2, y = top + 70;
                for (int i = 0; i < e.preise().size(); i++) {
                    int by = y + 20 + i * 24;
                    BoerseNetz.Preis p = e.preise().get(i);
                    if (mx >= x + 6 && mx < x + w - 6 && my >= by && my < by + 16
                            && zahlbar(new BoerseNetz.Preis(p.geld(), p.item(), p.menge() * lose))) {
                        senden(BoerseNetz.Aktion.annehmen(e.id(), lose, i));
                        wahlId = 0;
                        return true;
                    }
                }
            }
            wahlId = 0;
            return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (stand == null) return false;
        if (reiter == 5) {
            List<BoerseNetz.PreisInfo> l = preisListe();
            int y = listeOben();
            for (int i = scroll; i < l.size() && i < scroll + sichtbareZeilen(); i++, y += ZEILE) {
                if (mx >= left + 6 && mx < left + 190 && my >= y && my < y + ZEILE - 2) {
                    preisWahl = l.get(i).item();
                    return true;
                }
            }
            return false;
        }
        if (reiter <= 2) {
            List<BoerseNetz.Eintrag> l = liste();
            int y = listeOben();
            for (int i = scroll; i < l.size() && i < scroll + sichtbareZeilen(); i++, y += ZEILE) {
                BoerseNetz.Eintrag e = l.get(i);
                if (mx >= left + W - 80 && mx < left + W - 10 && my >= y + 2 && my < y + 18 && aktiv(e)) {
                    if (reiter == 2) senden(BoerseNetz.Aktion.einfach(BoerseNetz.Aktion.ZURUECKZIEHEN, e.id(), 0));
                    else if (!e.gesuch() && e.preise().size() > 1) wahlId = e.id();
                    else senden(BoerseNetz.Aktion.annehmen(e.id(), Math.max(1, zahlAus(sLose, 1)), 0));
                    return true;
                }
            }
        } else if (reiter == 3) {
            int lx = left + 8;
            if (mx >= lx + 92 && mx < lx + 110 && my >= top + 80 && my < top + 98) {
                if (button == 1) neuWare = ItemStack.EMPTY;
                pickerZiel = 0;
                pickerScroll = 0;
                return true;
            }
            for (int i = 0; i < preisZeilen; i++) {
                int y = preisY(i) - 2;
                if (mx >= lx + 99 && mx < lx + 117 && my >= y && my < y + 18) {
                    if (button == 1) neuItem[i] = ItemStack.EMPTY;
                    pickerZiel = i + 1;
                    pickerScroll = 0;
                    return true;
                }
            }
            if (auswahlAusLager() && !stand.lagerBereit()) return false;
            int px = left + 196, py = top + 86, spalten = 10, zeilen = pickerZeilen();
            if (mx >= px && mx < px + spalten * 18 && my >= py && my < py + zeilen * 18) {
                int k = (int) ((my - py) / 18) * spalten + (int) ((mx - px) / 18) + pickerScroll * spalten;
                List<BoerseNetz.Posten> l = auswahl();
                if (k >= 0 && k < l.size()) {
                    ItemStack s = l.get(k).item().copyWithCount(1);
                    if (pickerZiel == 0) {
                        neuWare = s;
                        pickerZiel = 1;
                    } else {
                        neuItem[pickerZiel - 1] = s;
                    }
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (reiter == 3 && mx >= left + 196) {
            int max = Math.max(0, (auswahl().size() + 9) / 10 - pickerZeilen());
            pickerScroll = Math.max(0, Math.min(max, pickerScroll - (int) Math.signum(delta)));
            return true;
        }
        scroll -= (int) Math.signum(delta);
        clampScroll();
        return true;
    }

    private void clampScroll() {
        if (reiter > 2 && reiter != 5) return;
        int max = Math.max(0, (reiter == 5 ? preisListe().size() : liste().size()) - sichtbareZeilen());
        scroll = Math.max(0, Math.min(max, scroll));
    }

    private void erstellen() {
        for (int i = 0; i < preisZeilen; i++) {
            if (geldAus(sGeld[i]) < 0) {
                meldung = "§cPreis " + (i + 1) + " ist keine Zahl.";
                meldungBis = System.currentTimeMillis() + 6000;
                return;
            }
        }
        double ft = sFrist.isBlank() ? 0 : geldAus(sFrist);
        if (ft < 0 || ft > 60) {
            meldung = "§cDie Frist ist eine Zahl von Tagen bis 60 (leer = ohne).";
            meldungBis = System.currentTimeMillis() + 6000;
            return;
        }
        senden(new BoerseNetz.Aktion(BoerseNetz.Aktion.ERSTELLEN, 0, zahlAus(sAnzahl, 0), 0, neuGesuch, neuWare, zahlAus(sMenge, 0),
                eingegebenePreise(), (int) Math.round(ft * 24)));
    }
}
