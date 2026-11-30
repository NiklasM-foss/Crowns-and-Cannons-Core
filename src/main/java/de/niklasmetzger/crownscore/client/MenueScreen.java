package de.niklasmetzger.crownscore.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import de.niklasmetzger.crownscore.help.CommandCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Crowns-Menue: alle Befehle aus der Befehlsliste (commands.tsv) als Oberflaeche. Es zeigt nur, was der Spieler darf
 * (der Server schickt nur erlaubte Befehle im Befehlsbaum), baut fuer jeden Platzhalter ein Feld mit Vorschlaegen aus
 * der Tab-Vervollstaendigung oder einen Auswahlknopf und fuehrt am Ende ganz normal den Befehl aus. Die Antwort des
 * Servers erscheint unten im Menue (und wie immer im Chat), Knoepfe in der Antwort lassen sich anklicken.
 */
public class MenueScreen extends Screen {
    private static final int GOLD = 0xFFE8C267, GRAU = 0xFFA0A0A0, WEISS = 0xFFFFFFFF, ROT = 0xFFFF6B6B, RAND = 0xFF8A6A30;
    private static final int ZEILE = 22, MODUL_ZEILE = 14, FELD = 20;
    private static final Pattern TEIL = Pattern.compile("<[^>]*>|\\[[^\\]]*\\]|\\S+");

    enum Art { WORT, WAHL, SCHALTER, FREI }

    /** Ein Stueck der Syntax: festes Wort, Auswahl, Schalter (wie --force) oder freies Feld. */
    record Teil(String name, Art art, boolean optional, List<String> wahl) {
        String anzeige() {
            String n = name.replace("|", " oder ");
            return n.isEmpty() ? "Auswahl" : n;
        }
    }

    /** Befehl, den der Spieler nutzen darf, mit seinen Teilen und den Knoten im Befehlsbaum (fuer Anfuehrungszeichen). */
    record Befehl(CommandCatalog.Entry eintrag, List<Teil> teile, List<CommandNode<SharedSuggestionProvider>> knoten) {}

    // Zustand, der Schliessen und Neuaufbau uebersteht
    private static String modul = "";
    private static String gewaehlt = "";
    private static String sSuche = "";
    private static final Map<String, String[]> WERTE = new HashMap<>();
    private static final List<Component> AUSGABE = new ArrayList<>();
    private static long fangBis;
    /** Antwort, an deren Anfang die Ausgabe springen soll (-1 = keine). */
    private static int anker = -1;

    private final List<Befehl> befehle = new ArrayList<>();
    private final List<CommandCatalog.Module> module = new ArrayList<>();
    private int left, top, w, h, modulScroll, listScroll, ausgabeScroll;
    private EditBox suche;
    private final Map<Integer, EditBox> felder = new HashMap<>();
    private String fehler = "";

    // Vorschlaege fuer das gerade bearbeitete Feld
    private int vorschlagFeld = -1, vorschlagWahl;
    private List<String> vorschlaege = List.of(), alleVorschlaege = List.of();
    private String vorschlagBasis = "";
    private long anfrage;

    public MenueScreen() {
        super(Component.literal("Crowns-Menü"));
    }

    public static void oeffnen() {
        Minecraft.getInstance().setScreen(new MenueScreen());
    }

    /** Vom Chat-Ereignis: Antworten kurz nach einem Befehl aus dem Menue mitschreiben. */
    public static void nachricht(Component c) {
        if (System.currentTimeMillis() > fangBis) return;
        AUSGABE.add(c);
        if (AUSGABE.size() > 200) {
            AUSGABE.remove(0);
            anker--;
        }
    }

    // ---- Befehle aus der Liste lesen -----------------------------------

    static List<Teil> zerlegen(String syntax) {
        List<Teil> out = new ArrayList<>();
        Matcher m = TEIL.matcher(syntax.replaceFirst("^/", ""));
        while (m.find()) {
            String t = m.group();
            if (t.startsWith("<") || t.startsWith("[")) {
                boolean opt = t.startsWith("[");
                String innen = t.substring(1, t.length() - 1).trim();
                if (innen.contains("|")) {
                    int sp = innen.lastIndexOf(' ');
                    String o = sp >= 0 ? innen.substring(sp + 1) : innen;
                    String label = sp >= 0 ? innen.substring(0, sp) : "";
                    List<String> wahl = List.of(o.split("\\|"));
                    if (wahl.stream().anyMatch(MenueScreen::platzhalter)) out.add(new Teil(innen, Art.FREI, opt, wahl));
                    else out.add(new Teil(label, Art.WAHL, opt, wahl));
                } else if (opt && innen.startsWith("-")) {
                    out.add(new Teil(innen, Art.SCHALTER, true, List.of()));
                } else {
                    out.add(new Teil(innen, Art.FREI, opt, List.of()));
                }
            } else if (t.contains("|")) {
                out.add(new Teil("", Art.WAHL, false, List.of(t.split("\\|"))));
            } else {
                out.add(new Teil(t.toLowerCase(Locale.ROOT), Art.WORT, false, List.of()));
            }
        }
        return out;
    }

    /** "Prozent", "Seite" sind Platzhalter, "standard", "KEINE" feste Woerter. */
    static boolean platzhalter(String s) {
        return s.length() > 1 && Character.isUpperCase(s.charAt(0)) && !s.equals(s.toUpperCase(Locale.ROOT));
    }

    /** Weg durch den Befehlsbaum des Clients, null = Befehl gibt es fuer diesen Spieler nicht. */
    private static List<CommandNode<SharedSuggestionProvider>> pfad(CommandNode<SharedSuggestionProvider> node, List<Teil> teile, int i,
                                                                    List<CommandNode<SharedSuggestionProvider>> acc) {
        if (i == teile.size()) return acc;
        Teil t = teile.get(i);
        List<CommandNode<SharedSuggestionProvider>> kandidaten = new ArrayList<>();
        switch (t.art()) {
            case WORT, SCHALTER -> {
                CommandNode<SharedSuggestionProvider> c = node.getChild(t.name());
                if (c != null) kandidaten.add(c);
            }
            case WAHL -> {
                // feste Woerter oder ein Textargument mit Vorschlaegen (z.B. Wahlmodus)
                for (String o : t.wahl()) {
                    CommandNode<SharedSuggestionProvider> c = node.getChild(o);
                    if (c != null) kandidaten.add(c);
                }
                for (CommandNode<SharedSuggestionProvider> c : node.getChildren()) if (c instanceof ArgumentCommandNode) kandidaten.add(c);
            }
            case FREI -> {
                for (CommandNode<SharedSuggestionProvider> c : node.getChildren()) if (c instanceof ArgumentCommandNode) kandidaten.add(c);
            }
        }
        for (CommandNode<SharedSuggestionProvider> c : kandidaten) {
            acc.add(c);
            List<CommandNode<SharedSuggestionProvider>> r = pfad(c, teile, i + 1, acc);
            if (r != null) return r;
            acc.remove(acc.size() - 1);
        }
        if (t.optional()) {
            while (acc.size() < teile.size()) acc.add(null);
            return acc;
        }
        return null;
    }

    private void laden() {
        befehle.clear();
        module.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        CommandDispatcher<SharedSuggestionProvider> d = mc.getConnection().getCommands();
        for (CommandCatalog.Entry e : CommandCatalog.entries()) {
            if (e.syntax().startsWith("/cccore menue")) continue;
            List<Teil> teile = zerlegen(e.syntax());
            List<CommandNode<SharedSuggestionProvider>> p = pfad(d.getRoot(), teile, 0, new ArrayList<>());
            if (p == null) continue;
            befehle.add(new Befehl(e, teile, p));
            if (!module.contains(e.module())) module.add(e.module());
        }
        if (module.stream().noneMatch(m -> m.key().equals(modul)) && !module.isEmpty()) modul = module.get(0).key();
    }

    private Befehl befehl() {
        for (Befehl b : befehle) if (b.eintrag().syntax().equals(gewaehlt)) return b;
        return null;
    }

    private List<Befehl> sichtbar() {
        List<Befehl> out = new ArrayList<>();
        String s = sSuche.trim().toLowerCase(Locale.ROOT);
        for (Befehl b : befehle) {
            if (s.isEmpty() ? b.eintrag().module().key().equals(modul)
                    : (b.eintrag().syntax() + " " + b.eintrag().description() + " " + b.eintrag().module().title()).toLowerCase(Locale.ROOT).contains(s)) {
                out.add(b);
            }
        }
        return out;
    }

    private static String[] werte(Befehl b) {
        return WERTE.computeIfAbsent(b.eintrag().syntax(), k -> {
            String[] v = new String[b.teile().size()];
            for (int i = 0; i < v.length; i++) {
                Teil t = b.teile().get(i);
                v[i] = t.art() == Art.WAHL && !t.optional() ? t.wahl().get(0) : "";
            }
            return v;
        });
    }

    // ---- Aufbau ---------------------------------------------------------

    private int ausgabeHoehe() {
        return Math.max(44, Math.min(78, h / 4));
    }

    private int rechtsX() {
        return left + 118;
    }

    private int rechtsB() {
        return w - 124;
    }

    private int formY() {
        return top + 24 + 12 + 2 * 10 + 4;
    }

    @Override
    protected void init() {
        w = Math.min(width - 16, 480);
        h = Math.min(height - 16, 310);
        left = (width - w) / 2;
        top = (height - h) / 2;
        laden();
        felder.clear();
        vorschlaege = List.of();
        vorschlagFeld = -1;
        vorschlagBasis = "";
        suche = new EditBox(font, left + w - 156, top + 5, 150, 12, Component.literal("Suche"));
        suche.setHint(Component.literal("Suchen …"));
        suche.setValue(sSuche);
        suche.setResponder(s -> {
            sSuche = s;
            listScroll = 0;
            if (!s.isBlank() && !gewaehlt.isEmpty()) {
                gewaehlt = "";
                rebuildWidgets();
            }
        });
        addRenderableWidget(suche);
        Befehl b = befehl();
        if (b == null) {
            gewaehlt = "";
            return;
        }
        String[] v = werte(b);
        int y = formY(), rx = rechtsX(), rb = rechtsB();
        for (int i = 0; i < b.teile().size(); i++) {
            Teil t = b.teile().get(i);
            if (t.art() == Art.WORT) continue;
            final int idx = i;
            switch (t.art()) {
                case WAHL -> addRenderableWidget(Button.builder(Component.literal(wahlText(t, v[i])), btn -> {
                    List<String> opts = new ArrayList<>();
                    if (t.optional()) opts.add("");
                    opts.addAll(t.wahl());
                    int k = opts.indexOf(v[idx]);
                    v[idx] = opts.get((k + 1) % opts.size());
                    btn.setMessage(Component.literal(wahlText(t, v[idx])));
                }).bounds(rx + 96, y, Math.min(160, rb - 96), 16).build());
                case SCHALTER -> addRenderableWidget(Button.builder(Component.literal("1".equals(v[i]) ? "an" : "aus"), btn -> {
                    v[idx] = "1".equals(v[idx]) ? "" : "1";
                    btn.setMessage(Component.literal("1".equals(v[idx]) ? "an" : "aus"));
                }).bounds(rx + 96, y, 60, 16).build());
                default -> {
                    EditBox e = new EditBox(font, rx + 97, y + 1, rb - 98, 14, Component.literal(t.anzeige()));
                    e.setMaxLength(256);
                    e.setValue(v[i]);
                    e.setHint(Component.literal(t.optional() ? "(optional)" : ""));
                    e.setResponder(s -> {
                        v[idx] = s;
                        vorschlagen(idx);
                    });
                    felder.put(i, e);
                    addRenderableWidget(e);
                }
            }
            y += FELD;
        }
        addRenderableWidget(Button.builder(Component.literal("Ausführen"), btn -> ausfuehren()).bounds(rx + 96, y + 4, 90, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Zurück"), btn -> {
            gewaehlt = "";
            fehler = "";
            rebuildWidgets();
        }).bounds(rx, y + 4, 60, 18).build());
    }

    private static String wahlText(Teil t, String wert) {
        return wert.isEmpty() ? "–" : wert;
    }

    // ---- Befehl bauen und ausfuehren -----------------------------------

    private static boolean anfuehrung(CommandNode<SharedSuggestionProvider> n, String v) {
        if (!(n instanceof ArgumentCommandNode<?, ?> a) || !(a.getType() instanceof StringArgumentType s)) return false;
        if (s.getType() != StringArgumentType.StringType.QUOTABLE_PHRASE || v.startsWith("\"")) return false;
        for (char c : v.toCharArray()) if (!StringReader.isAllowedInUnquotedString(c)) return true;
        return false;
    }

    /** Befehl ohne Schraegstrich bis vor Teil "bis" (exklusiv), null = Pflichtfeld fehlt (Text in fehler). */
    private String bauen(Befehl b, int bis) {
        String[] v = werte(b);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bis; i++) {
            Teil t = b.teile().get(i);
            String wert = t.art() == Art.WORT ? t.name() : v[i].trim();
            if (t.art() == Art.SCHALTER) {
                if (!"1".equals(v[i])) break;
                wert = t.name();
            }
            if (wert.isEmpty()) {
                if (t.optional()) break;
                fehler = "Bitte „" + t.anzeige() + "“ ausfüllen.";
                return null;
            }
            if (t.art() == Art.FREI && anfuehrung(b.knoten().get(i), wert)) wert = "\"" + wert.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
            if (sb.length() > 0) sb.append(' ');
            sb.append(wert);
        }
        return sb.toString();
    }

    private void ausfuehren() {
        Befehl b = befehl();
        Minecraft mc = Minecraft.getInstance();
        if (b == null || mc.player == null) return;
        fehler = "";
        String cmd = bauen(b, b.teile().size());
        if (cmd == null) return;
        senden(cmd);
    }

    private void senden(String cmd) {
        Minecraft mc = Minecraft.getInstance();
        anker = AUSGABE.size();
        AUSGABE.add(Component.literal("§8> /" + cmd));
        fangBis = System.currentTimeMillis() + 5000;
        mc.player.connection.sendCommand(cmd);
    }

    // ---- Vorschlaege ---------------------------------------------------

    /**
     * Vorschlaege fuer ein Feld: einmal alle holen (Tab-Vervollstaendigung mit leerem Feld), danach beim Tippen hier
     * filtern. So passen auch Teilwoerter und Namen mit Leerzeichen, die der Server in Anfuehrungszeichen vorschlaegt.
     */
    private void vorschlagen(int idx) {
        Befehl b = befehl();
        Minecraft mc = Minecraft.getInstance();
        if (b == null || mc.getConnection() == null) return;
        String vorne = bauen(b, idx);
        fehler = "";
        if (vorne == null || vorne.split(" ").length < countVorne(b, idx)) {
            vorschlaege = List.of();
            return;
        }
        String basis = vorne + " ";
        if (idx == vorschlagFeld && basis.equals(vorschlagBasis)) {
            filtern(idx);
            return;
        }
        CommandDispatcher<SharedSuggestionProvider> d = mc.getConnection().getCommands();
        ParseResults<SharedSuggestionProvider> parse = d.parse(basis, mc.getConnection().getSuggestionsProvider());
        long nr = ++anfrage;
        d.getCompletionSuggestions(parse, basis.length()).thenAccept(s -> mc.execute(() -> {
            if (nr != anfrage) return;
            vorschlagFeld = idx;
            vorschlagBasis = basis;
            List<String> l = new ArrayList<>();
            for (Suggestion x : s.getList()) {
                String t = ohneAnfuehrung(x.getText());
                if (!t.isEmpty() && !l.contains(t)) l.add(t);
            }
            alleVorschlaege = l;
            filtern(idx);
        }));
    }

    private void filtern(int idx) {
        Befehl b = befehl();
        if (b == null) return;
        String e = werte(b)[idx].trim().toLowerCase(Locale.ROOT);
        List<String> vorn = new ArrayList<>(), mitte = new ArrayList<>();
        for (String t : alleVorschlaege) {
            String k = t.toLowerCase(Locale.ROOT);
            if (k.equals(e)) continue;
            if (k.startsWith(e)) vorn.add(t);
            else if (k.contains(e)) mitte.add(t);
        }
        vorn.addAll(mitte);
        vorschlaege = vorn;
        vorschlagWahl = 0;
    }

    static String ohneAnfuehrung(String t) {
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) {
            return t.substring(1, t.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return t;
    }

    /** Wie viele Woerter mindestens vor dem Feld stehen muessen (sonst fehlt ein optionales davor). */
    private static int countVorne(Befehl b, int idx) {
        int n = 0;
        for (int i = 0; i < idx; i++) if (b.teile().get(i).art() != Art.SCHALTER) n++;
        return n;
    }

    private void uebernehmen(String wert) {
        EditBox e = felder.get(vorschlagFeld);
        if (e != null) {
            e.setValue(wert);
            e.moveCursorToEnd();
        }
        vorschlaege = List.of();
    }

    private boolean vorschlaegeSichtbar() {
        EditBox e = felder.get(vorschlagFeld);
        return e != null && e.isFocused() && !vorschlaege.isEmpty();
    }

    // ---- Zeichnen -------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left, top, left + w, top + h, 0xF0201810);
        g.fill(left, top, left + w, top + 1, RAND);
        g.fill(left, top + h - 1, left + w, top + h, RAND);
        g.fill(left, top, left + 1, top + h, RAND);
        g.fill(left + w - 1, top, left + w, top + h, RAND);
        g.drawString(font, "Crowns-Menü", left + 8, top + 7, GOLD, false);
        if (befehle.isEmpty()) {
            g.drawString(font, "Keine Befehle verfügbar (ist Crowns Core auf dem Server?).", left + 8, top + 30, GRAU, false);
        }
        module(g, mx, my);
        Befehl b = befehl();
        if (b == null) liste(g, mx, my);
        else formular(g, b);
        ausgabe(g, mx, my);
        super.render(g, mx, my, pt);
        if (vorschlaegeSichtbar()) vorschlaegeZeichnen(g, mx, my);
    }

    private void module(GuiGraphics g, int mx, int my) {
        int x = left + 6, y0 = top + 24, y1 = top + h - 6;
        g.fill(x, y0, x + 106, y1, 0x30FFFFFF);
        int sichtbar = (y1 - y0) / MODUL_ZEILE;
        modulScroll = Math.max(0, Math.min(modulScroll, module.size() - sichtbar));
        g.enableScissor(x, y0, x + 106, y1);
        for (int i = modulScroll; i < module.size(); i++) {
            int y = y0 + (i - modulScroll) * MODUL_ZEILE;
            if (y > y1) break;
            CommandCatalog.Module m = module.get(i);
            boolean aktiv = sSuche.isBlank() && m.key().equals(modul);
            boolean ueber = mx >= x && mx < x + 106 && my >= y && my < y + MODUL_ZEILE;
            if (aktiv) g.fill(x, y, x + 106, y + MODUL_ZEILE, 0xFF5C4620);
            else if (ueber) g.fill(x, y, x + 106, y + MODUL_ZEILE, 0x40FFFFFF);
            g.drawString(font, font.plainSubstrByWidth(m.title(), 100), x + 4, y + 3, aktiv ? GOLD : WEISS, false);
        }
        g.disableScissor();
    }

    private int listeUnten() {
        return top + h - 10 - ausgabeHoehe();
    }

    private void liste(GuiGraphics g, int mx, int my) {
        int rx = rechtsX(), rb = rechtsB(), y0 = top + 24, y1 = listeUnten();
        List<Befehl> l = sichtbar();
        if (sSuche.isBlank()) {
            CommandCatalog.Module m = module.stream().filter(x -> x.key().equals(modul)).findFirst().orElse(null);
            if (m != null && !m.intro().isEmpty()) {
                g.drawString(font, font.plainSubstrByWidth(m.intro(), rb), rx, y0, GRAU, false);
                y0 += 12;
            }
        } else {
            g.drawString(font, l.size() + " Treffer", rx, y0, GRAU, false);
            y0 += 12;
        }
        int sichtbar = Math.max(1, (y1 - y0) / ZEILE);
        listScroll = Math.max(0, Math.min(listScroll, l.size() - sichtbar));
        g.enableScissor(rx, y0, rx + rb, y1);
        for (int i = listScroll; i < l.size(); i++) {
            int y = y0 + (i - listScroll) * ZEILE;
            if (y + ZEILE - 2 > y1) break;
            CommandCatalog.Entry e = l.get(i).eintrag();
            boolean ueber = mx >= rx && mx < rx + rb && my >= y && my < y + ZEILE - 2 && my < y1;
            g.fill(rx, y, rx + rb, y + ZEILE - 2, ueber ? 0x50FFFFFF : (i % 2 == 0 ? 0x30FFFFFF : 0x18FFFFFF));
            String rolle = e.role().label;
            int rw = font.width(rolle);
            g.drawString(font, font.plainSubstrByWidth(e.syntax(), rb - rw - 12), rx + 4, y + 2, WEISS, false);
            g.drawString(font, rolle, rx + rb - rw - 4, y + 2, rollenFarbe(e.role()), false);
            g.drawString(font, font.plainSubstrByWidth(e.description(), rb - 8), rx + 4, y + 11, GRAU, false);
        }
        g.disableScissor();
        if (l.isEmpty() && !befehle.isEmpty()) g.drawString(font, "Nichts gefunden.", rx, y0 + 4, GRAU, false);
    }

    private static int rollenFarbe(CommandCatalog.Role r) {
        return switch (r) {
            case ALLE -> 0xFF7CDB7C;
            case BUERGER -> 0xFF6BC8FF;
            case BEAMTER -> 0xFFFFE066;
            case CHEF -> GOLD;
            case ADMIN -> ROT;
        };
    }

    private void formular(GuiGraphics g, Befehl b) {
        int rx = rechtsX(), rb = rechtsB(), y = top + 24;
        g.drawString(font, font.plainSubstrByWidth(b.eintrag().syntax(), rb), rx, y, GOLD, false);
        List<FormattedCharSequence> text = font.split(Component.literal(b.eintrag().description()), rb);
        for (int i = 0; i < Math.min(2, text.size()); i++) g.drawString(font, text.get(i), rx, y + 12 + i * 10, GRAU, false);
        int fy = formY();
        for (Teil t : b.teile()) {
            if (t.art() == Art.WORT) continue;
            g.drawString(font, font.plainSubstrByWidth(t.anzeige() + (t.optional() ? "" : " *"), 92), rx, fy + 4, WEISS, false);
            fy += FELD;
        }
        if (!fehler.isEmpty()) g.drawString(font, fehler, rx + 192, fy + 9, ROT, false);
    }

    private void ausgabe(GuiGraphics g, int mx, int my) {
        int rx = rechtsX(), rb = rechtsB(), oh = ausgabeHoehe(), y0 = top + h - 6 - oh;
        g.fill(rx - 1, y0 - 1, rx + rb + 1, y0 + oh + 1, 0xFF5C4620);
        g.fill(rx, y0, rx + rb, y0 + oh, 0xFF15100A);
        List<FormattedCharSequence> zeilen = zeilen(rb - 8);
        int sichtbar = (oh - 4) / 10;
        if (anker >= 0) {
            // an den Anfang der letzten Antwort springen
            int z = 0;
            for (int i = 0; i < anker && i < AUSGABE.size(); i++) z += font.split(AUSGABE.get(i), rb - 8).size();
            ausgabeScroll = z;
        }
        ausgabeScroll = Math.max(0, Math.min(ausgabeScroll, zeilen.size() - sichtbar));
        if (zeilen.isEmpty()) g.drawString(font, "Antworten des Servers erscheinen hier.", rx + 4, y0 + 3, 0xFF606060, false);
        g.enableScissor(rx, y0, rx + rb, y0 + oh);
        for (int i = ausgabeScroll; i < zeilen.size() && i < ausgabeScroll + sichtbar; i++) {
            g.drawString(font, zeilen.get(i), rx + 4, y0 + 3 + (i - ausgabeScroll) * 10, WEISS, false);
        }
        g.disableScissor();
        Style s = stilBei(mx, my);
        if (s != null && s.getHoverEvent() != null) g.renderComponentHoverEffect(font, s, mx, my);
    }

    private List<FormattedCharSequence> zeilen(int breite) {
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component c : AUSGABE) out.addAll(font.split(c, breite));
        return out;
    }

    private Style stilBei(double mx, double my) {
        int rx = rechtsX(), rb = rechtsB(), oh = ausgabeHoehe(), y0 = top + h - 6 - oh;
        if (mx < rx + 4 || mx >= rx + rb || my < y0 + 3 || my >= y0 + oh) return null;
        List<FormattedCharSequence> zeilen = zeilen(rb - 8);
        int i = ausgabeScroll + (int) ((my - y0 - 3) / 10);
        if (i < 0 || i >= zeilen.size()) return null;
        return font.getSplitter().componentStyleAtWidth(zeilen.get(i), (int) (mx - rx - 4));
    }

    private void vorschlaegeZeichnen(GuiGraphics g, int mx, int my) {
        EditBox e = felder.get(vorschlagFeld);
        int n = Math.min(8, vorschlaege.size());
        int bw = e.getWidth();
        int x = e.getX(), y = e.getY() + e.getHeight() + 1;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x - 1, y - 1, x + bw + 1, y + n * 11 + 1, GOLD);
        g.fill(x, y, x + bw, y + n * 11, 0xFF1A140C);
        int start = Math.max(0, Math.min(vorschlagWahl - n + 1, vorschlaege.size() - n));
        for (int i = 0; i < n; i++) {
            int k = start + i;
            int yy = y + i * 11;
            boolean ueber = mx >= x && mx < x + bw && my >= yy && my < yy + 11;
            if (k == vorschlagWahl || ueber) g.fill(x, yy, x + bw, yy + 11, 0xFF5C4620);
            g.drawString(font, font.plainSubstrByWidth(vorschlaege.get(k), bw - 6), x + 3, yy + 2, WEISS, false);
        }
        g.pose().popPose();
    }

    // ---- Eingaben -------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (vorschlaegeSichtbar()) {
            EditBox e = felder.get(vorschlagFeld);
            int n = Math.min(8, vorschlaege.size());
            int x = e.getX(), y = e.getY() + e.getHeight() + 1;
            if (mx >= x && mx < x + e.getWidth() && my >= y && my < y + n * 11) {
                int start = Math.max(0, Math.min(vorschlagWahl - n + 1, vorschlaege.size() - n));
                uebernehmen(vorschlaege.get(start + (int) ((my - y) / 11)));
                return true;
            }
        }
        Style s = stilBei(mx, my);
        if (s != null && s.getClickEvent() != null) {
            fangBis = System.currentTimeMillis() + 5000;
            anker = AUSGABE.size();
            return handleComponentClicked(s);
        }
        // Module
        int x = left + 6, y0 = top + 24, y1 = top + h - 6;
        if (mx >= x && mx < x + 106 && my >= y0 && my < y1) {
            int i = modulScroll + (int) ((my - y0) / MODUL_ZEILE);
            if (i >= 0 && i < module.size()) {
                modul = module.get(i).key();
                gewaehlt = "";
                fehler = "";
                sSuche = "";
                listScroll = 0;
                rebuildWidgets();
            }
            return true;
        }
        // Befehlsliste
        if (befehl() == null) {
            int rx = rechtsX(), rb = rechtsB(), ly0 = top + 24 + 12, ly1 = listeUnten();
            if (mx >= rx && mx < rx + rb && my >= ly0 && my < ly1) {
                List<Befehl> l = sichtbar();
                int i = listScroll + (int) ((my - ly0) / ZEILE);
                if (i >= 0 && i < l.size()) {
                    gewaehlt = l.get(i).eintrag().syntax();
                    modul = l.get(i).eintrag().module().key();
                    fehler = "";
                    rebuildWidgets();
                    return true;
                }
            }
        }
        boolean r = super.mouseClicked(mx, my, button);
        // Vorschlaege gleich beim Anklicken eines Feldes zeigen
        for (Map.Entry<Integer, EditBox> e : felder.entrySet()) {
            if (e.getValue().isFocused() && vorschlagFeld != e.getKey()) vorschlagen(e.getKey());
        }
        return r;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int d = delta > 0 ? -1 : 1;
        int rx = rechtsX(), oh = ausgabeHoehe();
        if (mx < rx) modulScroll += d;
        else if (my >= top + h - 6 - oh) {
            anker = -1;
            ausgabeScroll = Math.max(0, Math.min(ausgabeScroll, zeilen(rechtsB() - 8).size()) + d);
        } else if (vorschlaegeSichtbar()) vorschlagWahl = Math.floorMod(vorschlagWahl + d, vorschlaege.size());
        else listScroll += d;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (vorschlaegeSichtbar()) {
            switch (key) {
                case GLFW.GLFW_KEY_TAB -> {
                    uebernehmen(vorschlaege.get(vorschlagWahl));
                    return true;
                }
                case GLFW.GLFW_KEY_DOWN -> {
                    vorschlagWahl = (vorschlagWahl + 1) % vorschlaege.size();
                    return true;
                }
                case GLFW.GLFW_KEY_UP -> {
                    vorschlagWahl = Math.floorMod(vorschlagWahl - 1, vorschlaege.size());
                    return true;
                }
                case GLFW.GLFW_KEY_ESCAPE -> {
                    vorschlaege = List.of();
                    return true;
                }
                default -> {
                }
            }
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && befehl() != null) {
            if (vorschlaegeSichtbar()) uebernehmen(vorschlaege.get(vorschlagWahl));
            else ausfuehren();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
