package de.niklasmetzger.crownscore.gericht;

import de.niklasmetzger.crownscore.util.NbtUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Dauerhafte Daten des Gerichts: die ernannten Richter. Die laufende Verhandlung lebt nur im Speicher. */
public class GerichtData extends SavedData {
    public final Set<UUID> richter = new LinkedHashSet<>();

    public static GerichtData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(GerichtData::load, GerichtData::new, "crownscore_gericht");
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("richter", NbtUtil.uuids(richter));
        return t;
    }

    public static GerichtData load(CompoundTag t) {
        GerichtData d = new GerichtData();
        d.richter.addAll(NbtUtil.uuidSet(t, "richter"));
        return d;
    }
}
