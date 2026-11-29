package de.niklasmetzger.crownscore.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Seeroute fuer das Navi. Gesucht wird auf den Feldern der Weltkarte (bei der Standardkalibrierung ein Feld pro
 * Chunk), befahrbar ist jedes Feld ohne Land. Felder direkt an der Kueste kosten mehr, damit die Route nicht an
 * Land entlangschrammt, wo die echte Welt etwas anders aussieht als die Karte. Danach wird die Kette der Felder zu
 * wenigen geraden Stuecken geglaettet, aber nur dort, wo die Abkuerzung nicht naeher an die Kueste fuehrt.
 * Laeuft ausserhalb des Server-Threads und liest nur die unveraenderliche Karte.
 */
public final class SeeRoute {
    /** Punkte in Blockkoordinaten (x, z), laenge in Bloecken. fehler != null = keine Route. */
    public record Ergebnis(List<int[]> punkte, double laenge, String fehler) {
        static Ergebnis fehler(String f) {
            return new Ergebnis(List.of(), 0, f);
        }
    }

    /** Abstand zur Kueste in Feldern, ab dem nichts mehr aufgeschlagen wird. */
    private static final int K = 4;
    /** Aufschlag je Schritt nach Abstand zur Kueste (Index = Abstand, 0 = Land). */
    private static final float[] STRAFE = {0f, 3f, 1f, 0.3f, 0f};
    /** Hoechstens so viele Felder untersucht die Suche (die ganze Karte hat 3072 x 1536). */
    private static final int MAX_SCHRITTE = 3_000_000;
    private static final float WURZEL2 = (float) Math.sqrt(2);

    private static byte[] kueste;
    /** Nummer der zusammenhaengenden Wasserflaeche je Feld (0 = Land) und Groesse jeder Flaeche. */
    private static int[] flaeche, groesse;
    /** Kleinere Wasserflaechen (Seen, Luecken zwischen Grenzen) sind kein Meer fuer das Navi. */
    private static final int MIN_FLAECHE = 400;

    /**
     * Meerengen, die auf dem Raster der Karte zu schmal sind und als Land gelten (Laenge, Breite in Grad). Ohne sie
     * waeren Ostsee, Mittelmeer und Schwarzes Meer vom Atlantik abgeschnitten.
     */
    private static final double[][][] MEERENGEN = {
            {{-6.6, 35.9}, {-5.6, 35.95}, {-4.8, 36.1}},                 // Gibraltar
            {{12.4, 56.3}, {12.65, 56.0}, {12.8, 55.6}, {12.9, 55.3}},   // Oeresund
            {{11.0, 56.0}, {10.95, 55.5}, {11.0, 55.0}, {11.2, 54.6}},   // Grosser Belt
            {{26.0, 39.95}, {26.4, 40.15}, {26.7, 40.4}, {27.0, 40.6}},  // Dardanellen
            {{28.9, 40.9}, {29.05, 41.1}, {29.15, 41.35}},               // Bosporus
            {{36.4, 45.2}, {36.6, 45.35}, {36.7, 45.6}},                 // Strasse von Kertsch
    };
    private static boolean[] engen;

    private SeeRoute() {}

    /** Befahrbar: Meer auf der Karte oder eine der Meerengen. Ausserhalb der Karte nichts. */
    public static boolean meer(int i, int j) {
        if (WorldMap.meer(i, j)) return true;
        int w = WorldMap.breite();
        if (i < 0 || j < 0 || i >= w || j >= WorldMap.hoehe()) return false;
        return engen()[j * w + i];
    }

    private static synchronized boolean[] engen() {
        if (engen != null) return engen;
        int w = WorldMap.breite(), h = WorldMap.hoehe();
        boolean[] e = new boolean[w * h];
        for (double[][] linie : MEERENGEN) {
            for (int k = 0; k + 1 < linie.length; k++) {
                int j0 = (int) ((90 - linie[k][1]) / 180 * h), i0 = (int) ((linie[k][0] + 180) / 360 * w);
                int j1 = (int) ((90 - linie[k + 1][1]) / 180 * h), i1 = (int) ((linie[k + 1][0] + 180) / 360 * w);
                int n = Math.max(Math.abs(j1 - j0), Math.abs(i1 - i0)) * 4 + 1;
                int lj = Integer.MIN_VALUE, li = 0;
                for (int t = 0; t <= n; t++) {
                    int j = (int) Math.round(j0 + (j1 - j0) * (double) t / n), i = (int) Math.round(i0 + (i1 - i0) * (double) t / n);
                    if (lj != Integer.MIN_VALUE && lj != j && li != i) e[lj * w + i] = true; // ohne Diagonalsprung
                    e[j * w + i] = true;
                    lj = j;
                    li = i;
                }
            }
        }
        engen = e;
        return e;
    }

    /** Abstand jedes Felds zum naechsten Land (0 = Land, hoechstens K), einmal berechnet. */
    static synchronized byte[] kueste() {
        if (kueste != null) return kueste;
        int w = WorldMap.breite(), h = WorldMap.hoehe();
        byte[] d = new byte[w * h];
        int[] q = new int[w * h];
        int kopf = 0, ende = 0;
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                int c = j * w + i;
                if (meer(i, j)) d[c] = K;
                else q[ende++] = c; // Land, Abstand 0
            }
        }
        while (kopf < ende) {
            int c = q[kopf++];
            int i = c % w, j = c / w, nd = d[c] + 1;
            if (nd >= K) continue;
            for (int dj = -1; dj <= 1; dj++) {
                for (int di = -1; di <= 1; di++) {
                    int ni = i + di, nj = j + dj;
                    if ((di | dj) == 0 || ni < 0 || nj < 0 || ni >= w || nj >= h) continue;
                    int n = nj * w + ni;
                    if (d[n] > nd) {
                        d[n] = (byte) nd;
                        q[ende++] = n;
                    }
                }
            }
        }
        kueste = d;
        return d;
    }

    /** Zusammenhaengende Wasserflaechen (8 Nachbarn wie die Suche), einmal berechnet. */
    static synchronized int[] flaechen() {
        if (flaeche != null) return flaeche;
        int w = WorldMap.breite(), h = WorldMap.hoehe();
        int[] f = new int[w * h];
        int[] q = new int[w * h];
        List<Integer> gr = new ArrayList<>();
        gr.add(0);
        for (int c0 = 0; c0 < w * h; c0++) {
            if (f[c0] != 0 || !meer(c0 % w, c0 / w)) continue;
            int nr = gr.size(), kopf = 0, ende = 0;
            f[c0] = nr;
            q[ende++] = c0;
            while (kopf < ende) {
                int c = q[kopf++], i = c % w, j = c / w;
                for (int dj = -1; dj <= 1; dj++) {
                    for (int di = -1; di <= 1; di++) {
                        int ni = i + di, nj = j + dj;
                        if ((di | dj) == 0 || !meer(ni, nj)) continue;
                        if (di != 0 && dj != 0 && !meer(i + di, j) && !meer(i, j + dj)) continue;
                        int n = nj * w + ni;
                        if (f[n] == 0) {
                            f[n] = nr;
                            q[ende++] = n;
                        }
                    }
                }
            }
            gr.add(ende);
        }
        int[] g = new int[gr.size()];
        for (int i = 0; i < g.length; i++) g[i] = gr.get(i);
        groesse = g;
        flaeche = f;
        return f;
    }

    private static boolean passt(int i, int j, int nur) {
        if (!meer(i, j)) return false;
        int f = flaechen()[j * WorldMap.breite() + i];
        return nur > 0 ? f == nur : groesse[f] >= MIN_FLAECHE;
    }

    /** Naechstes Meeresfeld um (i, j) im Umkreis von r Feldern, oder null. nur > 0 = nur in dieser Wasserflaeche. */
    static int[] naechstesMeer(int i, int j, int r, int nur) {
        if (passt(i, j, nur)) return new int[]{i, j};
        for (int ring = 1; ring <= r; ring++) {
            int[] best = null;
            int bestD = Integer.MAX_VALUE;
            for (int dj = -ring; dj <= ring; dj++) {
                for (int di = -ring; di <= ring; di++) {
                    if (Math.max(Math.abs(di), Math.abs(dj)) != ring || !passt(i + di, j + dj, nur)) continue;
                    int dd = di * di + dj * dj;
                    if (dd < bestD) {
                        bestD = dd;
                        best = new int[]{i + di, j + dj};
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static float schritt(byte[] k, int c) {
        return 1f + STRAFE[Math.min(K, k[c])];
    }

    /** Route von (sx, sz) nach (zx, zz) in Blockkoordinaten. */
    public static Ergebnis suchen(double sx, double sz, double zx, double zz) {
        if (!WorldMap.loaded()) return Ergebnis.fehler("Die Weltkarte ist nicht geladen.");
        int w = WorldMap.breite(), h = WorldMap.hoehe();
        double feld = WorldMap.blockX(1) - WorldMap.blockX(0);
        if (Math.hypot(zx - sx, zz - sz) < 2 * feld) return Ergebnis.fehler("Du bist schon am Ziel.");
        int[] a = naechstesMeer(WorldMap.feldI(sx), WorldMap.feldJ(sz), 24, 0);
        if (a == null) return Ergebnis.fehler("Hier ist kein Meer in der Naehe. Fahr erst an die Kueste.");
        int[] b = naechstesMeer(WorldMap.feldI(zx), WorldMap.feldJ(zz), 32, flaechen()[a[1] * w + a[0]]);
        if (b == null) {
            return Ergebnis.fehler(naechstesMeer(WorldMap.feldI(zx), WorldMap.feldJ(zz), 32, 0) == null
                    ? "Beim Ziel ist kein Meer in der Naehe, dahin kommt man nicht mit dem Schiff."
                    : "Das Ziel liegt an einem anderen Gewaesser, dahin gibt es keine Seeroute von hier.");
        }
        byte[] k = kueste();
        int start = a[1] * w + a[0], ziel = b[1] * w + b[0];

        float[] g = new float[w * h];
        Arrays.fill(g, Float.POSITIVE_INFINITY);
        int[] von = new int[w * h];
        boolean[] fertig = new boolean[w * h];
        Heap offen = new Heap();
        g[start] = 0;
        von[start] = -1;
        offen.add(start, h(start, ziel, w));
        int schritte = 0;
        boolean gefunden = false;
        while (offen.size > 0) {
            int c = offen.poll();
            if (fertig[c]) continue;
            fertig[c] = true;
            if (c == ziel) {
                gefunden = true;
                break;
            }
            if (++schritte > MAX_SCHRITTE) break;
            int i = c % w, j = c / w;
            for (int dj = -1; dj <= 1; dj++) {
                for (int di = -1; di <= 1; di++) {
                    if ((di | dj) == 0) continue;
                    int ni = i + di, nj = j + dj;
                    if (!meer(ni, nj)) continue;
                    // diagonal nur, wenn nicht beide Ecken Land sind
                    if (di != 0 && dj != 0 && !meer(i + di, j) && !meer(i, j + dj)) continue;
                    int n = nj * w + ni;
                    if (fertig[n]) continue;
                    float ng = g[c] + (di != 0 && dj != 0 ? WURZEL2 : 1f) * schritt(k, n);
                    if (ng < g[n]) {
                        g[n] = ng;
                        von[n] = c;
                        offen.add(n, ng + h(n, ziel, w));
                    }
                }
            }
        }
        if (!gefunden) return Ergebnis.fehler("Keine Seeroute gefunden, der Weg ist zu weit verwinkelt.");

        List<Integer> kette = new ArrayList<>();
        for (int c = ziel; c != -1; c = von[c]) kette.add(c);
        java.util.Collections.reverse(kette);
        List<Integer> glatt = glaetten(kette, g, k, w);

        List<int[]> punkte = new ArrayList<>();
        punkte.add(new int[]{(int) Math.floor(sx), (int) Math.floor(sz)});
        for (int idx = 0; idx < glatt.size(); idx++) {
            int c = glatt.get(idx);
            // Erstes und letztes Feld weglassen, wenn man selbst bzw. das Ziel schon dort im Wasser liegt
            if (idx == 0 && c == start && a[0] == WorldMap.feldI(sx) && a[1] == WorldMap.feldJ(sz)) continue;
            if (idx == glatt.size() - 1 && c == ziel && b[0] == WorldMap.feldI(zx) && b[1] == WorldMap.feldJ(zz)) continue;
            punkte.add(new int[]{(int) Math.floor(WorldMap.blockX(c % w + 0.5)), (int) Math.floor(WorldMap.blockZ(c / w + 0.5))});
        }
        punkte.add(new int[]{(int) Math.floor(zx), (int) Math.floor(zz)});
        double laenge = 0;
        for (int idx = 1; idx < punkte.size(); idx++) {
            laenge += Math.hypot(punkte.get(idx)[0] - punkte.get(idx - 1)[0], punkte.get(idx)[1] - punkte.get(idx - 1)[1]);
        }
        return new Ergebnis(punkte, laenge, null);
    }

    /** Schaetzung bis zum Ziel: Achtel-Abstand, nie mehr als die echten Kosten. */
    private static float h(int c, int ziel, int w) {
        int dx = Math.abs(c % w - ziel % w), dz = Math.abs(c / w - ziel / w);
        return Math.max(dx, dz) + (WURZEL2 - 1f) * Math.min(dx, dz);
    }

    /** Laesst Zwischenfelder weg, solange die gerade Strecke nicht teurer ist als der gefundene Weg. */
    static List<Integer> glaetten(List<Integer> kette, float[] g, byte[] k, int w) {
        List<Integer> out = new ArrayList<>();
        if (kette.isEmpty()) return out;
        int anker = 0;
        out.add(kette.get(0));
        for (int i = 2; i < kette.size(); i++) {
            float weg = g[kette.get(i)] - g[kette.get(anker)];
            if (strecke(kette.get(anker), kette.get(i), k, w) > weg + 0.01f) {
                anker = i - 1;
                out.add(kette.get(anker));
            }
        }
        if (kette.size() > 1) out.add(kette.get(kette.size() - 1));
        return out;
    }

    /** Kosten der geraden Strecke zwischen zwei Feldmitten, unendlich ueber Land. */
    static float strecke(int a, int b, byte[] k, int w) {
        double ax = a % w + 0.5, az = a / w + 0.5, bx = b % w + 0.5, bz = b / w + 0.5;
        double len = Math.hypot(bx - ax, bz - az);
        int n = Math.max(1, (int) Math.ceil(len * 4));
        float summe = 0;
        for (int s = 0; s < n; s++) {
            double t = (s + 0.5) / n;
            int i = (int) Math.floor(ax + (bx - ax) * t), j = (int) Math.floor(az + (bz - az) * t);
            if (!meer(i, j)) return Float.POSITIVE_INFINITY;
            summe += (float) (len / n) * schritt(k, j * w + i);
        }
        return summe;
    }

    /** Kleiner Min-Heap aus Feldnummer und Wert, doppelte Eintraege werden beim Herausnehmen uebersprungen. */
    private static final class Heap {
        int[] feld = new int[1 << 16];
        float[] wert = new float[1 << 16];
        int size;

        void add(int f, float v) {
            if (size == feld.length) {
                feld = Arrays.copyOf(feld, size * 2);
                wert = Arrays.copyOf(wert, size * 2);
            }
            int i = size++;
            while (i > 0) {
                int p = (i - 1) >> 1;
                if (wert[p] <= v) break;
                feld[i] = feld[p];
                wert[i] = wert[p];
                i = p;
            }
            feld[i] = f;
            wert[i] = v;
        }

        int poll() {
            int top = feld[0];
            int lf = feld[--size];
            float lv = wert[size];
            int i = 0;
            while (true) {
                int l = 2 * i + 1;
                if (l >= size) break;
                int r = l + 1, m = r < size && wert[r] < wert[l] ? r : l;
                if (wert[m] >= lv) break;
                feld[i] = feld[m];
                wert[i] = wert[m];
                i = m;
            }
            feld[i] = lf;
            wert[i] = lv;
            return top;
        }
    }
}
