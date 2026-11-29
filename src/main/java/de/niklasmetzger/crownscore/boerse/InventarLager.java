package de.niklasmetzger.crownscore.boerse;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Allgemeiner Anschluss: alle Nachbarn mit Inventar (Truhen, Iron Chests, Faesser, Storage-Drawers-Controller,
 * Mekanism-Behaelter, aufgestellte Backpacks). Eine Doppeltruhe zaehlt nur einmal, andere Anschluesse gar nicht.
 */
public class InventarLager implements Lager {
    protected final ServerLevel level;
    protected final BlockPos pos;

    public InventarLager(ServerLevel level, BlockPos pos) {
        this.level = level;
        this.pos = pos;
    }

    protected List<IItemHandler> handler() {
        List<IItemHandler> l = new ArrayList<>();
        Set<BlockPos> gesehen = new HashSet<>();
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (gesehen.contains(n) || !level.isLoaded(n)) continue;
            BlockEntity be = level.getBlockEntity(n);
            if (be == null || be instanceof AnschlussBlockEntity) continue;
            BlockState st = level.getBlockState(n);
            // Doppeltruhe: die andere Haelfte nicht noch einmal zaehlen
            if (st.getBlock() instanceof ChestBlock && st.hasProperty(ChestBlock.TYPE) && st.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                gesehen.add(n.relative(ChestBlock.getConnectedDirection(st)));
            }
            gesehen.add(n);
            be.getCapability(ForgeCapabilities.ITEM_HANDLER, d.getOpposite()).ifPresent(l::add);
        }
        return l;
    }

    @Override
    public List<BoerseData.Posten> bestand() {
        List<BoerseData.Posten> out = new ArrayList<>();
        for (IItemHandler h : handler()) {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                if (s.isEmpty()) continue;
                boolean dazu = false;
                for (BoerseData.Posten p : out) {
                    if (ItemStack.isSameItemSameTags(p.proto, s)) {
                        p.anzahl += s.getCount();
                        dazu = true;
                        break;
                    }
                }
                if (!dazu) out.add(new BoerseData.Posten(s, s.getCount()));
            }
        }
        return out;
    }

    @Override
    public long entnehmen(ItemStack proto, long anzahl, boolean simulieren) {
        long raus = 0;
        for (IItemHandler h : handler()) {
            for (int i = 0; i < h.getSlots() && raus < anzahl; i++) {
                ItemStack s = h.getStackInSlot(i);
                if (s.isEmpty() || !ItemStack.isSameItemSameTags(s, proto)) continue;
                if (simulieren) {
                    // Simulieren gibt pro Aufruf hoechstens einen Stapel zurueck, Drawers halten mehr: nach Anzeige zaehlen
                    raus += Math.min(anzahl - raus, s.getCount());
                    continue;
                }
                int will = (int) Math.min(anzahl - raus, Math.max(s.getCount(), s.getMaxStackSize()));
                // Faecher mit mehr als einem Stapel (Drawers) geben pro Aufruf oft nur einen Stapel heraus
                while (will > 0) {
                    ItemStack x = h.extractItem(i, Math.min(will, proto.getMaxStackSize()), simulieren);
                    if (x.isEmpty()) break;
                    raus += x.getCount();
                    will -= x.getCount();
                    if (simulieren) break;
                }
            }
        }
        return raus;
    }

    @Override
    public long einlagern(ItemStack proto, long anzahl, boolean simulieren) {
        long rest = anzahl;
        List<IItemHandler> hs = handler();
        // erst auf vorhandene Stapel, dann in leere Felder
        for (int runde = 0; runde < 2 && rest > 0; runde++) {
            for (IItemHandler h : hs) {
                for (int i = 0; i < h.getSlots() && rest > 0; i++) {
                    ItemStack s = h.getStackInSlot(i);
                    if (runde == 0 ? s.isEmpty() || !ItemStack.isSameItemSameTags(s, proto) : !s.isEmpty()) continue;
                    while (rest > 0) {
                        int n = (int) Math.min(rest, proto.getMaxStackSize());
                        ItemStack ueber = h.insertItem(i, proto.copyWithCount(n), simulieren);
                        int rein = n - ueber.getCount();
                        if (rein <= 0) break;
                        rest -= rein;
                        if (simulieren) break;
                    }
                }
            }
        }
        return rest;
    }

    @Override
    public boolean bereit() {
        return !handler().isEmpty();
    }

    @Override
    public String beschreibung() {
        int n = handler().size();
        return n == 0 ? "kein Lager angeschlossen" : n == 1 ? "1 Lager" : n + " Lager";
    }
}
