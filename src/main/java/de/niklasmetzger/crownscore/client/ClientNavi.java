package de.niklasmetzger.crownscore.client;

import de.niklasmetzger.crownscore.net.CcNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Navi auf dem Client: malt die Route, die der Server schickt, als Linie auf Xaero's Minimap und World Map, zeigt
 * unterwegs in der Actionbar, wohin es geht, und fragt eine neue Route an, wenn man vom Kurs abkommt.
 * Die Karten fragen aus eigenen Threads, deshalb liegt alles in einem unveraenderlichen Stand.
 */
public final class ClientNavi {
    /** xs/zs = Punkte, rest[i] = Weg von Punkt i bis zum Ziel, chunks = Chunks, in denen etwas gemalt wird. */
    private record Stand(String ziel, int[] xs, int[] zs, double[] rest, Set<Long> chunks, int hash) {
        int n() {
            return xs.length;
        }
    }

    /** Halbe Breite der Linie (Kern und Rand) und Radius des Zielrings, in Bloecken. */
    private static final double KERN = 3.5, RAND = 6, RING = 14;
    /** Ab so vielen Bloecken neben der Route wird neu berechnet, unter so vielen am Ziel ist man da. */
    private static final double ABWEICHUNG = 96, ANGEKOMMEN = 40;

    private static volatile Stand stand;
    private static int tick;
    private static long letzteNeu;

    private ClientNavi() {}

    public static boolean aktiv() {
        return stand != null;
    }

    public static int hash() {
        Stand s = stand;
        return s == null ? 0 : s.hash();
    }

    public static String ziel() {
        Stand s = stand;
        return s == null ? "" : s.ziel();
    }

    /** Ziel (letzter Punkt) oder null. */
    public static int[] zielPunkt() {
        Stand s = stand;
        return s == null ? null : new int[]{s.xs()[s.n() - 1], s.zs()[s.n() - 1]};
    }

    public static void clear() {
        if (stand == null) return;
        stand = null;
        ClientMapFlags.neuZeichnen();
    }

    public static void route(CcNetwork.NaviRoute msg) {
        List<int[]> p = msg.punkte();
        if (p.size() < 2) {
            clear();
            return;
        }
        int n = p.size();
        int[] xs = new int[n], zs = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = p.get(i)[0];
            zs[i] = p.get(i)[1];
        }
        double[] rest = new double[n];
        for (int i = n - 2; i >= 0; i--) rest[i] = rest[i + 1] + Math.hypot(xs[i + 1] - xs[i], zs[i + 1] - zs[i]);
        Set<Long> chunks = new HashSet<>();
        double weit = 11.32 + RAND; // halbe Chunkdiagonale plus Linienbreite
        for (int i = 0; i + 1 < n; i++) {
            int c0x = (Math.min(xs[i], xs[i + 1]) - (int) weit) >> 4, c1x = (Math.max(xs[i], xs[i + 1]) + (int) weit) >> 4;
            int c0z = (Math.min(zs[i], zs[i + 1]) - (int) weit) >> 4, c1z = (Math.max(zs[i], zs[i + 1]) + (int) weit) >> 4;
            for (int cz = c0z; cz <= c1z; cz++) {
                for (int cx = c0x; cx <= c1x; cx++) {
                    if (abstand2(cx * 16 + 8, cz * 16 + 8, xs[i], zs[i], xs[i + 1], zs[i + 1]) <= weit * weit) chunks.add(key(cx, cz));
                }
            }
        }
        int zx = xs[n - 1], zz = zs[n - 1];
        int r = (int) Math.ceil(RING + 2);
        for (int cz = (zz - r) >> 4; cz <= (zz + r) >> 4; cz++) {
            for (int cx = (zx - r) >> 4; cx <= (zx + r) >> 4; cx++) chunks.add(key(cx, cz));
        }
        // Linienbreite gehoert dazu: Xaero haelt gezeichnete Regionen nach diesem Wert vor
        int h = msg.ziel().hashCode() * 31 + java.util.Objects.hash(KERN, RAND, RING);
        for (int i = 0; i < n; i++) h = (h * 31 + xs[i]) * 31 + zs[i];
        stand = new Stand(msg.ziel(), xs, zs, rest, Set.copyOf(chunks), h == 0 ? 1 : h);
        letzteNeu = System.currentTimeMillis();
        ClientMapFlags.neuZeichnen();
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    static double abstand2(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, l = dx * dx + dz * dz;
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / l));
        double qx = ax + t * dx - px, qz = az + t * dz - pz;
        return qx * qx + qz * qz;
    }

    /** Liegt im Chunk ein Stueck der Route oder der Zielring? */
    public static boolean imChunk(int cx, int cz) {
        Stand s = stand;
        return s != null && s.chunks().contains(key(cx, cz));
    }

    /** Malt Linie und Zielring in {@code out} (16 x 16, Farben im Xaero-Format). true = etwas gemalt. */
    public static boolean malen(int cx, int cz, int[] out) {
        Stand s = stand;
        if (s == null || !s.chunks().contains(key(cx, cz))) return false;
        double mx = cx * 16 + 8, mz = cz * 16 + 8, weit = (11.32 + RAND) * (11.32 + RAND);
        // nur die Stuecke, die den Chunk beruehren
        int[] nah = new int[s.n()];
        int k = 0;
        for (int i = 0; i + 1 < s.n(); i++) {
            if (abstand2(mx, mz, s.xs()[i], s.zs()[i], s.xs()[i + 1], s.zs()[i + 1]) <= weit) nah[k++] = i;
        }
        int rand = ClientMapFlags.xaero(0x0A, 0x2A, 0x55, 0xF0), kern = ClientMapFlags.xaero(0x38, 0xC8, 0xFF, 0xF8);
        int ringFarbe = ClientMapFlags.xaero(0xFF, 0xFF, 0xFF, 0xF8);
        int zx = s.xs()[s.n() - 1], zz = s.zs()[s.n() - 1];
        boolean any = false;
        for (int z = 0; z < 16; z++) {
            double bz = cz * 16 + z + 0.5;
            for (int x = 0; x < 16; x++) {
                double bx = cx * 16 + x + 0.5;
                double best = Double.MAX_VALUE;
                for (int j = 0; j < k; j++) {
                    int i = nah[j];
                    best = Math.min(best, abstand2(bx, bz, s.xs()[i], s.zs()[i], s.xs()[i + 1], s.zs()[i + 1]));
                }
                double dz = Math.hypot(bx - zx, bz - zz);
                if (dz <= RING + 2) {
                    // Zielring: weiss mit dunklem Rand, innen der Kern
                    if (dz >= RING - 1.5 && dz <= RING + 0.5) out[(z << 4) | x] = ringFarbe;
                    else if (dz > RING + 0.5 || (dz >= RING - 3 && dz < RING - 1.5)) out[(z << 4) | x] = rand;
                    else if (dz <= 3) out[(z << 4) | x] = kern;
                    else if (best <= RAND * RAND) out[(z << 4) | x] = best <= KERN * KERN ? kern : rand;
                    else continue;
                    any = true;
                } else if (best <= RAND * RAND) {
                    out[(z << 4) | x] = best <= KERN * KERN ? kern : rand;
                    any = true;
                }
            }
        }
        return any;
    }

    // ---- Unterwegs --------------------------------------------------------

    /** Jeden Client-Tick: alle halbe Sekunde Lage pruefen und Hinweis zeigen. */
    public static void tick() {
        Stand s = stand;
        if (s == null || ++tick % 10 != 0) return;
        Minecraft mc = Minecraft.getInstance();
        Player pl = mc.player;
        if (pl == null || pl.level().dimension() != Level.OVERWORLD) return;
        double px = pl.getX(), pz = pl.getZ();
        int n = s.n();
        int zx = s.xs()[n - 1], zz = s.zs()[n - 1];
        if (Math.hypot(px - zx, pz - zz) <= ANGEKOMMEN) {
            pl.displayClientMessage(Component.literal("§aZiel erreicht: §f" + s.ziel()), true);
            CcNetwork.CHANNEL.sendToServer(new CcNetwork.NaviAktion(CcNetwork.NaviAktion.ANGEKOMMEN, 0, 0));
            clear();
            return;
        }
        // naechstes Stueck der Route
        int seg = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < n; i++) {
            double d = abstand2(px, pz, s.xs()[i], s.zs()[i], s.xs()[i + 1], s.zs()[i + 1]);
            if (d <= best) { // bei Gleichstand das spaetere Stueck
                best = d;
                seg = i;
            }
        }
        double ab = Math.sqrt(best);
        long jetzt = System.currentTimeMillis();
        if (ab > ABWEICHUNG && jetzt - letzteNeu > 15_000) {
            letzteNeu = jetzt;
            pl.displayClientMessage(Component.literal("§eVom Kurs abgekommen, neue Route wird berechnet ..."), true);
            CcNetwork.CHANNEL.sendToServer(new CcNetwork.NaviAktion(CcNetwork.NaviAktion.NEU, 0, 0));
            return;
        }
        int nx = seg + 1;
        double bisNaechster = Math.hypot(s.xs()[nx] - px, s.zs()[nx] - pz);
        double rest = bisNaechster + s.rest()[nx];
        pl.displayClientMessage(Component.literal("§bNavi §8| §f" + hinweis(pl, s, nx, bisNaechster)
                + " §8| §7noch §f" + zahl(rest) + "§7 Bloecke bis §f" + s.ziel()), true);
    }

    /** Fahrtrichtung: Bewegung des Schiffs, im Stand die Blickrichtung. Als Einheitsvektor (x, z). */
    private static double[] richtung(Player pl) {
        Entity e = pl.getVehicle() != null ? pl.getVehicle() : pl;
        Vec3 v = e.getDeltaMovement();
        double sp = Math.hypot(v.x, v.z);
        if (sp > 0.05) return new double[]{v.x / sp, v.z / sp};
        double yaw = Math.toRadians(e.getYRot());
        return new double[]{-Math.sin(yaw), Math.cos(yaw)};
    }

    /** Winkel von a nach b in Grad, positiv = rechts herum (Norden ist -z). */
    private static double winkel(double ax, double az, double bx, double bz) {
        double kreuz = ax * bz - az * bx, punkt = ax * bx + az * bz;
        return Math.toDegrees(Math.atan2(kreuz, punkt));
    }

    private static String hinweis(Player pl, Stand s, int nx, double bisNaechster) {
        double[] r = richtung(pl);
        double tx = s.xs()[nx] - pl.getX(), tz = s.zs()[nx] - pl.getZ(), tl = Math.hypot(tx, tz);
        double a = tl < 1 ? 0 : winkel(r[0], r[1], tx / tl, tz / tl);
        String seite = a > 0 ? "rechts" : "links";
        if (Math.abs(a) > 120) return "§ewenden";
        if (Math.abs(a) > 35) return "§enach " + seite + " drehen";
        if (Math.abs(a) > 12) return "etwas nach " + seite;
        // Kommt am naechsten Punkt eine Kurve?
        if (nx + 1 < s.n() && bisNaechster < 300) {
            double ax = s.xs()[nx] - s.xs()[nx - 1], az = s.zs()[nx] - s.zs()[nx - 1];
            double bx = s.xs()[nx + 1] - s.xs()[nx], bz = s.zs()[nx + 1] - s.zs()[nx];
            double la = Math.hypot(ax, az), lb = Math.hypot(bx, bz);
            if (la > 0 && lb > 0) {
                double k = winkel(ax / la, az / la, bx / lb, bz / lb);
                if (Math.abs(k) > 20) {
                    return "in " + zahl(Math.round(bisNaechster / 10.0) * 10.0) + " Bloecken " + (k > 0 ? "rechts" : "links")
                            + (Math.abs(k) > 60 ? " abbiegen" : " halten");
                }
            }
        }
        return "geradeaus";
    }

    private static String zahl(double v) {
        return String.format(Locale.GERMAN, "%,d", Math.round(v));
    }
}
