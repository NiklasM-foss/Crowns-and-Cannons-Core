package de.niklasmetzger.crownscore.boerse;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Boersen-Anschluss: gehoert einem Spieler (oder seiner Nation) und liefert das Lager, aus dem Ware genommen und in
 * das sie geliefert wird. Unterklassen fuer die einzelnen Lager-Mods ueberschreiben {@link #lager()}.
 */
public class AnschlussBlockEntity extends BlockEntity {
    public UUID besitzer;
    public String besitzerName = "";
    /** Gehoert der Anschluss der Nation (Handel aus der Staatskasse)? Dann steht hier ihr Schluessel. */
    public String nation = "";

    public AnschlussBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public AnschlussBlockEntity(BlockPos pos, BlockState state) {
        this(BoerseRegistry.INVENTAR_BE.get(), pos, state);
    }

    /** Das angeschlossene Lager. Standard: alle Nachbarn mit Inventar. */
    public Lager lager() {
        return level instanceof ServerLevel sl ? new InventarLager(sl, worldPosition) : null;
    }

    /** Konto, auf das dieser Anschluss handelt. */
    public String konto() {
        return !nation.isEmpty() ? "n:" + nation : besitzer == null ? "" : "p:" + besitzer;
    }

    /** "dim|x|y|z" fuer die Lieferung. */
    public String adresse() {
        return level == null ? "" : level.dimension().location() + "|" + worldPosition.getX() + "|" + worldPosition.getY() + "|" + worldPosition.getZ();
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        if (besitzer != null) t.putUUID("besitzer", besitzer);
        t.putString("besitzerName", besitzerName);
        t.putString("nation", nation);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        besitzer = t.hasUUID("besitzer") ? t.getUUID("besitzer") : null;
        besitzerName = t.getString("besitzerName");
        nation = t.getString("nation");
    }
}
