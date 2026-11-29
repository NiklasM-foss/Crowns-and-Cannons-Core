package de.niklasmetzger.crownscore.boerse.create;

import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity;
import de.niklasmetzger.crownscore.boerse.BoerseCreate;
import de.niklasmetzger.crownscore.boerse.InventarLager;
import de.niklasmetzger.crownscore.boerse.Lager;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Create-Boersenanschluss: neben einem Stock Link nutzt er dessen Lagernetz. Gehandelt wird mit den Inventaren, an
 * denen die Packager des Netzes haengen, und zwar nur mit denen, deren Stock Link der Besitzer selbst gesetzt hat
 * (bei einem Nationsanschluss: ein Mitglied der Nation). Die Ware wird direkt umgebucht, ohne Pakete.
 */
public class CreateAnschlussBlockEntity extends AnschlussBlockEntity {
    public CreateAnschlussBlockEntity(BlockPos pos, BlockState state) {
        super(BoerseCreate.BE.get(), pos, state);
    }

    /** Frequenz des Lagernetzes vom Stock Link daneben, oder null. */
    UUID netz() {
        if (level == null) return null;
        for (Direction d : Direction.values()) {
            BlockPos n = worldPosition.relative(d);
            if (!level.isLoaded(n) || !(level.getBlockEntity(n) instanceof PackagerLinkBlockEntity link) || !erlaubt(link.placedBy)) continue;
            LogisticallyLinkedBehaviour b = BlockEntityBehaviour.get(link, LogisticallyLinkedBehaviour.TYPE);
            if (b != null && b.freqId != null) return b.freqId;
        }
        return null;
    }

    boolean erlaubt(UUID wer) {
        if (wer == null) return false;
        if (!nation.isEmpty() && level instanceof ServerLevel sl) {
            Nation n = CrownsData.get(sl.getServer()).nations.get(nation);
            return n != null && n.mitglieder.containsKey(wer);
        }
        return wer.equals(besitzer);
    }

    @Override
    public Lager lager() {
        return level instanceof ServerLevel sl ? new CreateLager(sl) : null;
    }

    final class CreateLager extends InventarLager {
        CreateLager(ServerLevel level) {
            super(level, worldPosition);
        }

        @Override
        protected List<IItemHandler> handler() {
            List<IItemHandler> l = new ArrayList<>();
            UUID f = netz();
            if (f == null) return l;
            for (LogisticallyLinkedBehaviour b : LogisticallyLinkedBehaviour.getAllPresent(f, false)) {
                if (!(b.blockEntity instanceof PackagerLinkBlockEntity link) || !erlaubt(link.placedBy)) continue;
                PackagerBlockEntity p = link.getPackager();
                if (p == null || p.targetInventory == null || !p.targetInventory.hasInventory()) continue;
                IItemHandler h = p.targetInventory.getInventory();
                if (h != null && !l.contains(h)) l.add(h);
            }
            return l;
        }

        @Override
        public String beschreibung() {
            if (netz() == null) return "kein eigener Stock Link daneben";
            int n = handler().size();
            return "Create-Lagernetz, " + (n == 1 ? "1 Lager" : n + " Lager");
        }
    }
}
