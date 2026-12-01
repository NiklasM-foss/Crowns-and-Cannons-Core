package de.niklasmetzger.crownscore.startpaket;

import de.niklasmetzger.crownscore.util.NbtUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Das Startpaket: Gegenstaende nach Inventarplatz (0-35 Inventar, 36-39 Ruestung ab Fuessen, 40 Zweithand), ein
 * Geldbetrag und wer es schon bekommen hat.
 */
public class StartpaketData extends SavedData {
    public static final int PLAETZE = 41;

    public final ItemStack[] items = new ItemStack[PLAETZE];
    public double geld;
    public boolean aktiv = true;
    public final Set<UUID> erhalten = new LinkedHashSet<>();
    /** Geld, das beim Ausgeben nicht gutgeschrieben werden konnte (Konto noch nicht bereit). */
    public final Map<UUID, Double> geldOffen = new HashMap<>();

    public StartpaketData() {
        java.util.Arrays.fill(items, ItemStack.EMPTY);
    }

    public static StartpaketData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(StartpaketData::load, StartpaketData::new, "crownscore_startpaket");
    }

    public boolean leer() {
        for (ItemStack s : items) if (!s.isEmpty()) return false;
        return geld <= 0;
    }

    public int anzahl() {
        int n = 0;
        for (ItemStack s : items) if (!s.isEmpty()) n++;
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (int i = 0; i < PLAETZE; i++) {
            if (items[i].isEmpty()) continue;
            CompoundTag s = items[i].save(new CompoundTag());
            s.putInt("platz", i);
            l.add(s);
        }
        t.put("items", l);
        t.putDouble("geld", geld);
        t.putBoolean("aktiv", aktiv);
        t.put("erhalten", NbtUtil.uuids(erhalten));
        CompoundTag offen = new CompoundTag();
        geldOffen.forEach((u, b) -> offen.putDouble(u.toString(), b));
        t.put("geldOffen", offen);
        return t;
    }

    public static StartpaketData load(CompoundTag t) {
        StartpaketData d = new StartpaketData();
        for (Tag x : t.getList("items", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) x;
            int i = s.getInt("platz");
            if (i >= 0 && i < PLAETZE) d.items[i] = ItemStack.of(s);
        }
        d.geld = t.getDouble("geld");
        d.aktiv = !t.contains("aktiv") || t.getBoolean("aktiv");
        d.erhalten.addAll(NbtUtil.uuidSet(t, "erhalten"));
        CompoundTag offen = t.getCompound("geldOffen");
        for (String k : offen.getAllKeys()) {
            try {
                d.geldOffen.put(UUID.fromString(k), offen.getDouble(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return d;
    }
}
