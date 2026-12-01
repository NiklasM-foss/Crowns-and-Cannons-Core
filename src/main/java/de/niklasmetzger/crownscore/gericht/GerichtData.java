package de.niklasmetzger.crownscore.gericht;

import de.niklasmetzger.crownscore.util.NbtUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Dauerhafte Daten des Gerichts: Richter, Klagen (Faelle), Geschworenen-Pool, Haft, offene Geldstrafen und das
 * Gefaengnis. Die laufende Verhandlung (Buehne, Wortmeldungen) lebt nur im Speicher.
 */
public class GerichtData extends SavedData {
    public enum Status { OFFEN, VERHANDLUNG, ENTSCHIEDEN, ABGEWIESEN }

    /** Eine Klage. */
    public static final class Fall {
        public int id;
        public UUID klaeger, beklagter;
        public String klaegerName = "", beklagterName = "", grund = "";
        public long erstellt;
        public Status status = Status.OFFEN;
        public final Set<UUID> geschworene = new LinkedHashSet<>();
        /** Abstimmung der Geschworenen (Election-ID), 0 = keine. */
        public int wahl;
        public String geschworenenErgebnis = "";
        /** Urteil(e) als Text, mehrere Strafen untereinander. */
        public String urteil = "";
        public long entschieden;

        CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            NbtUtil.putUuid(t, "klaeger", klaeger);
            NbtUtil.putUuid(t, "beklagter", beklagter);
            t.putString("klaegerName", klaegerName);
            t.putString("beklagterName", beklagterName);
            t.putString("grund", grund);
            t.putLong("erstellt", erstellt);
            t.putString("status", status.name());
            t.put("geschworene", NbtUtil.uuids(geschworene));
            t.putInt("wahl", wahl);
            t.putString("geschworenenErgebnis", geschworenenErgebnis);
            t.putString("urteil", urteil);
            t.putLong("entschieden", entschieden);
            return t;
        }

        static Fall fromNbt(CompoundTag t) {
            Fall f = new Fall();
            f.id = t.getInt("id");
            f.klaeger = NbtUtil.uuid(t, "klaeger");
            f.beklagter = NbtUtil.uuid(t, "beklagter");
            f.klaegerName = t.getString("klaegerName");
            f.beklagterName = t.getString("beklagterName");
            f.grund = t.getString("grund");
            f.erstellt = t.getLong("erstellt");
            try {
                f.status = Status.valueOf(t.getString("status"));
            } catch (IllegalArgumentException e) {
                f.status = Status.OFFEN;
            }
            f.geschworene.addAll(NbtUtil.uuidSet(t, "geschworene"));
            f.wahl = t.getInt("wahl");
            f.geschworenenErgebnis = t.getString("geschworenenErgebnis");
            f.urteil = t.getString("urteil");
            f.entschieden = t.getLong("entschieden");
            return f;
        }

        public String kurz() {
            return "Fall " + id + ": " + klaegerName + " gegen " + beklagterName;
        }
    }

    /** Offene Geldstrafe: wird beim naechsten Login eingezogen. an = Klaeger, null = verfaellt an den Staat. */
    public static final class Forderung {
        public UUID schuldner, an;
        public double betrag;
        public int fall;
    }

    public final Set<UUID> richter = new LinkedHashSet<>();
    public final List<Fall> faelle = new ArrayList<>();
    public int naechsterFall = 1;
    /** Freiwillig gemeldete Geschworene. */
    public final Set<UUID> pool = new LinkedHashSet<>();
    /** Haft: verbleibende Zeit in ms (zaehlt nur, solange der Spieler online ist). */
    public final Map<UUID, Long> haft = new HashMap<>();
    public final List<Forderung> forderungen = new ArrayList<>();
    /** Auszahlungen an Klaeger, die offline waren. */
    public final Map<UUID, Double> guthaben = new HashMap<>();
    /** Gefaengnis "dim|x|y|z", leer = keins gesetzt. */
    public String gefaengnis = "";

    public static GerichtData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(GerichtData::load, GerichtData::new, "crownscore_gericht");
    }

    public Fall fall(int id) {
        for (Fall f : faelle) if (f.id == id) return f;
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("richter", NbtUtil.uuids(richter));
        ListTag fl = new ListTag();
        for (Fall f : faelle) fl.add(f.toNbt());
        t.put("faelle", fl);
        t.putInt("naechsterFall", naechsterFall);
        t.put("pool", NbtUtil.uuids(pool));
        CompoundTag h = new CompoundTag();
        haft.forEach((u, ms) -> h.putLong(u.toString(), ms));
        t.put("haft", h);
        ListTag fo = new ListTag();
        for (Forderung f : forderungen) {
            CompoundTag c = new CompoundTag();
            NbtUtil.putUuid(c, "schuldner", f.schuldner);
            NbtUtil.putUuid(c, "an", f.an);
            c.putDouble("betrag", f.betrag);
            c.putInt("fall", f.fall);
            fo.add(c);
        }
        t.put("forderungen", fo);
        CompoundTag g = new CompoundTag();
        guthaben.forEach((u, v) -> g.putDouble(u.toString(), v));
        t.put("guthaben", g);
        t.putString("gefaengnis", gefaengnis);
        return t;
    }

    public static GerichtData load(CompoundTag t) {
        GerichtData d = new GerichtData();
        d.richter.addAll(NbtUtil.uuidSet(t, "richter"));
        for (Tag x : t.getList("faelle", Tag.TAG_COMPOUND)) d.faelle.add(Fall.fromNbt((CompoundTag) x));
        d.naechsterFall = Math.max(1, t.getInt("naechsterFall"));
        d.pool.addAll(NbtUtil.uuidSet(t, "pool"));
        CompoundTag h = t.getCompound("haft");
        for (String k : h.getAllKeys()) {
            try {
                d.haft.put(UUID.fromString(k), h.getLong(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (Tag x : t.getList("forderungen", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Forderung f = new Forderung();
            f.schuldner = NbtUtil.uuid(c, "schuldner");
            f.an = NbtUtil.uuid(c, "an");
            f.betrag = c.getDouble("betrag");
            f.fall = c.getInt("fall");
            if (f.schuldner != null && f.betrag > 0) d.forderungen.add(f);
        }
        CompoundTag g = t.getCompound("guthaben");
        for (String k : g.getAllKeys()) {
            try {
                d.guthaben.put(UUID.fromString(k), g.getDouble(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
        d.gefaengnis = t.getString("gefaengnis");
        return d;
    }
}
