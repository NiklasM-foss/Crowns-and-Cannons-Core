package de.niklasmetzger.crownscore.rueckruf;

import de.niklasmetzger.crownscore.util.NbtUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Zurueckgerufene Items (gesperrt, werden eingezogen und erstattet) und ein Protokoll, wem was eingezogen wurde. */
public class RueckrufData extends SavedData {
    public record Eintrag(long zeit, String spieler, String item, int anzahl) {}

    public final Set<String> items = new LinkedHashSet<>();
    public final List<Eintrag> protokoll = new ArrayList<>();

    public static RueckrufData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RueckrufData::load, RueckrufData::new, "crownscore_rueckruf");
    }

    public void protokollieren(Eintrag e) {
        protokoll.add(e);
        while (protokoll.size() > 2000) protokoll.remove(0);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("items", NbtUtil.strings(items));
        ListTag l = new ListTag();
        for (Eintrag e : protokoll) {
            CompoundTag c = new CompoundTag();
            c.putLong("zeit", e.zeit());
            c.putString("spieler", e.spieler());
            c.putString("item", e.item());
            c.putInt("anzahl", e.anzahl());
            l.add(c);
        }
        t.put("protokoll", l);
        return t;
    }

    public static RueckrufData load(CompoundTag t) {
        RueckrufData d = new RueckrufData();
        d.items.addAll(NbtUtil.stringList(t, "items"));
        for (Tag x : t.getList("protokoll", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            d.protokoll.add(new Eintrag(c.getLong("zeit"), c.getString("spieler"), c.getString("item"), c.getInt("anzahl")));
        }
        return d;
    }
}
