package de.niklasmetzger.crownscore.zeitung;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stand der Zeitung: Meldungen seit der letzten Ausgabe (alles, was im Chat oder im Discord gemeldet wurde, dazu Tode,
 * Fortschritte, neue Spieler), wo sich die Spieler aufgehalten haben, die Fotos und die bisherigen Ausgaben. Die
 * Fotos (JPEG) und die Ausgaben (JSON) liegen als Dateien im Weltordner unter crownscore/zeitung.
 */
public class ZeitungData extends SavedData {
    /** Eine Meldung: rubrik ist ein Vorschlag fuer die Redaktion. */
    public record Meldung(long zeit, String rubrik, String text) {}

    /** Ein Foto. kamera = mit der Reporter-Kamera eingereicht, sonst automatisch. */
    public record Foto(String id, long zeit, String fotograf, String anlass, String unterschrift, boolean kamera, String ort) {}

    /** Eine erschienene Ausgabe. */
    public record Ausgabe(int nr, long zeit, String datum, String schlagzeile) {}

    public final List<Meldung> meldungen = new ArrayList<>();
    public final List<Foto> fotos = new ArrayList<>();
    public final List<Ausgabe> ausgaben = new ArrayList<>();
    /** Spielerminuten je Ort seit der letzten Ausgabe. */
    public final Map<String, Integer> orte = new LinkedHashMap<>();
    /** Stand von Statistiken, Nationen usw. zur letzten Ausgabe (JSON), Grundlage fuer "was hat sich geaendert". */
    public String schnappschuss = "";
    public long letzteAusgabe;
    /** Tag (yyyy-MM-dd) der letzten planmaessigen Ausgabe. */
    public String letzterTag = "";
    public int naechsteFotoId = 1;

    public static ZeitungData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ZeitungData::load, ZeitungData::new, "crownscore_zeitung");
    }

    public int naechsteNr() {
        return ausgaben.isEmpty() ? 1 : ausgaben.get(ausgaben.size() - 1).nr() + 1;
    }

    public Foto foto(String id) {
        for (Foto f : fotos) if (f.id().equals(id)) return f;
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag m = new ListTag();
        for (Meldung x : meldungen) {
            CompoundTag c = new CompoundTag();
            c.putLong("zeit", x.zeit());
            c.putString("rubrik", x.rubrik());
            c.putString("text", x.text());
            m.add(c);
        }
        t.put("meldungen", m);
        ListTag f = new ListTag();
        for (Foto x : fotos) {
            CompoundTag c = new CompoundTag();
            c.putString("id", x.id());
            c.putLong("zeit", x.zeit());
            c.putString("fotograf", x.fotograf());
            c.putString("anlass", x.anlass());
            c.putString("unterschrift", x.unterschrift());
            c.putBoolean("kamera", x.kamera());
            c.putString("ort", x.ort());
            f.add(c);
        }
        t.put("fotos", f);
        ListTag a = new ListTag();
        for (Ausgabe x : ausgaben) {
            CompoundTag c = new CompoundTag();
            c.putInt("nr", x.nr());
            c.putLong("zeit", x.zeit());
            c.putString("datum", x.datum());
            c.putString("schlagzeile", x.schlagzeile());
            a.add(c);
        }
        t.put("ausgaben", a);
        CompoundTag o = new CompoundTag();
        orte.forEach(o::putInt);
        t.put("orte", o);
        t.putString("schnappschuss", schnappschuss);
        t.putLong("letzteAusgabe", letzteAusgabe);
        t.putString("letzterTag", letzterTag);
        t.putInt("naechsteFotoId", naechsteFotoId);
        return t;
    }

    public static ZeitungData load(CompoundTag t) {
        ZeitungData d = new ZeitungData();
        for (Tag x : t.getList("meldungen", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            d.meldungen.add(new Meldung(c.getLong("zeit"), c.getString("rubrik"), c.getString("text")));
        }
        for (Tag x : t.getList("fotos", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            d.fotos.add(new Foto(c.getString("id"), c.getLong("zeit"), c.getString("fotograf"), c.getString("anlass"), c.getString("unterschrift"),
                    c.getBoolean("kamera"), c.getString("ort")));
        }
        for (Tag x : t.getList("ausgaben", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            d.ausgaben.add(new Ausgabe(c.getInt("nr"), c.getLong("zeit"), c.getString("datum"), c.getString("schlagzeile")));
        }
        CompoundTag o = t.getCompound("orte");
        for (String k : o.getAllKeys()) d.orte.put(k, o.getInt(k));
        d.schnappschuss = t.getString("schnappschuss");
        d.letzteAusgabe = t.getLong("letzteAusgabe");
        d.letzterTag = t.getString("letzterTag");
        d.naechsteFotoId = Math.max(1, t.getInt("naechsteFotoId"));
        return d;
    }
}
