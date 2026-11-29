package de.niklasmetzger.crownscore.boerse.qio;

import de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity;
import de.niklasmetzger.crownscore.boerse.BoerseData;
import de.niklasmetzger.crownscore.boerse.BoerseQio;
import de.niklasmetzger.crownscore.boerse.Lager;
import de.niklasmetzger.crownscore.data.CrownsData;
import de.niklasmetzger.crownscore.data.Nation;
import mekanism.api.Action;
import mekanism.common.content.qio.IQIOFrequencyHolder;
import mekanism.common.content.qio.QIOFrequency;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * QIO-Boersenanschluss: neben einem QIO-Block (Dashboard, Drive Array, Importer, Exporter, Redstone Adapter) nutzt er
 * dessen Frequenz. Erlaubt sind oeffentliche Frequenzen und solche, die dem Besitzer des Anschlusses gehoeren
 * (bei einem Nationsanschluss: einem Mitglied der Nation).
 */
public class QioAnschlussBlockEntity extends AnschlussBlockEntity {
    public QioAnschlussBlockEntity(BlockPos pos, BlockState state) {
        super(BoerseQio.BE.get(), pos, state);
    }

    QIOFrequency frequenz() {
        if (level == null) return null;
        for (Direction d : Direction.values()) {
            BlockPos n = worldPosition.relative(d);
            if (!level.isLoaded(n) || !(level.getBlockEntity(n) instanceof IQIOFrequencyHolder h)) continue;
            QIOFrequency f = h.getQIOFrequency();
            if (f != null && f.isValid() && !f.isRemoved()) return f;
        }
        return null;
    }

    boolean erlaubt(QIOFrequency f) {
        if (f.isPublic()) return true;
        UUID o = f.getOwner();
        if (o == null) return false;
        if (!nation.isEmpty() && level instanceof ServerLevel sl) {
            Nation n = CrownsData.get(sl.getServer()).nations.get(nation);
            return n != null && n.mitglieder.containsKey(o);
        }
        return o.equals(besitzer);
    }

    @Override
    public Lager lager() {
        return new QioLager();
    }

    final class QioLager implements Lager {
        private QIOFrequency f() {
            QIOFrequency f = frequenz();
            return f != null && erlaubt(f) ? f : null;
        }

        @Override
        public List<BoerseData.Posten> bestand() {
            List<BoerseData.Posten> l = new ArrayList<>();
            QIOFrequency f = f();
            if (f != null) f.forAllStored((stack, anzahl) -> {
                if (anzahl > 0) l.add(new BoerseData.Posten(stack, anzahl));
            });
            return l;
        }

        @Override
        public long menge(ItemStack proto) {
            QIOFrequency f = f();
            return f == null ? 0 : f.getStored(proto);
        }

        @Override
        public long entnehmen(ItemStack proto, long anzahl, boolean simulieren) {
            QIOFrequency f = f();
            if (f == null || anzahl <= 0) return 0;
            return f.massExtract(proto.copyWithCount(1), anzahl, simulieren ? Action.SIMULATE : Action.EXECUTE);
        }

        @Override
        public long einlagern(ItemStack proto, long anzahl, boolean simulieren) {
            QIOFrequency f = f();
            if (f == null || anzahl <= 0) return anzahl;
            // massInsert gibt die eingelagerte Menge zurueck (im Selbsttest geprueft)
            long rein = f.massInsert(proto.copyWithCount(1), anzahl, simulieren ? Action.SIMULATE : Action.EXECUTE);
            return anzahl - rein;
        }

        @Override
        public boolean bereit() {
            return f() != null;
        }

        @Override
        public String beschreibung() {
            QIOFrequency f = frequenz();
            if (f == null) return "kein QIO-Block mit Frequenz daneben";
            if (!erlaubt(f)) return "QIO-Frequenz " + f.getName() + " gehoert jemand anderem";
            return "QIO-Frequenz " + f.getName();
        }
    }
}
