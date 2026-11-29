package de.niklasmetzger.crownscore.boerse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Gespeicherter Stand der Warenboerse: offene Auftraege, Abholfaecher und noch nicht ausgezahlte Erloese. */
public class BoerseData extends SavedData {
    /** Gegenstand mit Anzahl (die Anzahl kann groesser als ein Stapel sein). */
    public static final class Posten {
        public final ItemStack proto;
        public long anzahl;

        public Posten(ItemStack proto, long anzahl) {
            this.proto = proto.copyWithCount(1);
            this.anzahl = anzahl;
        }
    }

    public final Map<Long, Auftrag> auftraege = new LinkedHashMap<>();
    /** Konto -> Gegenstaende, die nicht ins Lager passten oder kein Lager hatten. */
    public final Map<String, List<Posten>> abholfach = new HashMap<>();
    /** Erloese fuer Spieler, die beim Abschluss offline waren, werden beim Login ausgezahlt. */
    public final Map<UUID, Double> guthaben = new HashMap<>();
    public long nextId = 1;

    public static BoerseData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(BoerseData::load, BoerseData::new, "crownscore_boerse");
    }

    public void abholfach(String konto, ItemStack proto, long anzahl) {
        if (anzahl <= 0 || proto.isEmpty()) return;
        List<Posten> l = abholfach.computeIfAbsent(konto, k -> new ArrayList<>());
        for (Posten p : l) {
            if (ItemStack.isSameItemSameTags(p.proto, proto)) {
                p.anzahl += anzahl;
                setDirty();
                return;
            }
        }
        l.add(new Posten(proto, anzahl));
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag a = new ListTag();
        for (Auftrag x : auftraege.values()) a.add(x.toNbt());
        t.put("auftraege", a);
        CompoundTag fach = new CompoundTag();
        abholfach.forEach((konto, l) -> {
            ListTag lt = new ListTag();
            for (Posten p : l) {
                CompoundTag c = new CompoundTag();
                c.put("item", p.proto.save(new CompoundTag()));
                c.putLong("anzahl", p.anzahl);
                lt.add(c);
            }
            if (!lt.isEmpty()) fach.put(konto, lt);
        });
        t.put("abholfach", fach);
        CompoundTag g = new CompoundTag();
        guthaben.forEach((id, v) -> g.putDouble(id.toString(), v));
        t.put("guthaben", g);
        t.putLong("nextId", nextId);
        return t;
    }

    public static BoerseData load(CompoundTag t) {
        BoerseData d = new BoerseData();
        for (Tag x : t.getList("auftraege", Tag.TAG_COMPOUND)) {
            Auftrag a = Auftrag.fromNbt((CompoundTag) x);
            if (!a.ware.isEmpty() && a.lose > 0) d.auftraege.put(a.id, a);
        }
        CompoundTag fach = t.getCompound("abholfach");
        for (String konto : fach.getAllKeys()) {
            List<Posten> l = new ArrayList<>();
            for (Tag x : fach.getList(konto, Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) x;
                ItemStack s = ItemStack.of(c.getCompound("item"));
                if (!s.isEmpty() && c.getLong("anzahl") > 0) l.add(new Posten(s, c.getLong("anzahl")));
            }
            if (!l.isEmpty()) d.abholfach.put(konto, l);
        }
        CompoundTag g = t.getCompound("guthaben");
        for (String k : g.getAllKeys()) {
            try {
                d.guthaben.put(UUID.fromString(k), g.getDouble(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
        d.nextId = Math.max(1, t.getLong("nextId"));
        return d;
    }
}
