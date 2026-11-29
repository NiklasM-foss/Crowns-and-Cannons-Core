package de.niklasmetzger.crownscore.boerse.me;

import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.util.AECableType;
import de.niklasmetzger.crownscore.boerse.AnschlussBlockEntity;
import de.niklasmetzger.crownscore.boerse.BoerseData;
import de.niklasmetzger.crownscore.boerse.BoerseMe;
import de.niklasmetzger.crownscore.boerse.Lager;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * ME-Boersenanschluss: ein Knoten im AE2-Netz (braucht Strom und einen Kanal wie ein Interface). Die Boerse nimmt aus
 * dem gesamten Netzspeicher und lagert dorthin ein.
 */
public class MeAnschlussBlockEntity extends AnschlussBlockEntity implements IInWorldGridNodeHost, IActionHost {
    private final IManagedGridNode knoten = GridHelper.createManagedNode(this, new IGridNodeListener<MeAnschlussBlockEntity>() {
        @Override
        public void onSaveChanges(MeAnschlussBlockEntity be, IGridNode node) {
            be.setChanged();
        }
    }).setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(2).setInWorldNode(true).setExposedOnSides(EnumSet.allOf(Direction.class))
            .setTagName("me");

    public MeAnschlussBlockEntity(BlockPos pos, BlockState state) {
        super(BoerseMe.BE.get(), pos, state);
        knoten.setVisualRepresentation(BoerseMe.BLOCK.get());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) GridHelper.onFirstTick(this, be -> be.knoten.create(be.level, be.worldPosition));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        knoten.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        knoten.destroy();
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        knoten.saveToNBT(t);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        knoten.loadFromNBT(t);
    }

    @Override
    public IGridNode getGridNode(Direction dir) {
        return knoten.getNode();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    @Override
    public IGridNode getActionableNode() {
        return knoten.getNode();
    }

    @Override
    public Lager lager() {
        return new MeLager();
    }

    /** Lager ueber den Netzspeicher. */
    final class MeLager implements Lager {
        private IGrid netz() {
            IGridNode n = knoten.getNode();
            return n != null && n.isActive() ? n.getGrid() : null;
        }

        @Override
        public List<BoerseData.Posten> bestand() {
            List<BoerseData.Posten> l = new ArrayList<>();
            IGrid g = netz();
            if (g == null) return l;
            // der Zwischenspeicher von AE2 zieht erst im naechsten Tick nach, deshalb den aktuellen Bestand lesen
            for (Object2LongMap.Entry<AEKey> e : g.getStorageService().getInventory().getAvailableStacks()) {
                if (e.getKey() instanceof AEItemKey ik && e.getLongValue() > 0) l.add(new BoerseData.Posten(ik.toStack(), e.getLongValue()));
            }
            return l;
        }

        @Override
        public long menge(ItemStack proto) {
            IGrid g = netz();
            AEItemKey k = AEItemKey.of(proto);
            return g == null || k == null ? 0 : g.getStorageService().getInventory().getAvailableStacks().get(k);
        }

        @Override
        public long entnehmen(ItemStack proto, long anzahl, boolean simulieren) {
            IGrid g = netz();
            AEItemKey k = AEItemKey.of(proto);
            if (g == null || k == null || anzahl <= 0) return 0;
            return g.getStorageService().getInventory().extract(k, anzahl, simulieren ? Actionable.SIMULATE : Actionable.MODULATE,
                    IActionSource.ofMachine(MeAnschlussBlockEntity.this));
        }

        @Override
        public long einlagern(ItemStack proto, long anzahl, boolean simulieren) {
            IGrid g = netz();
            AEItemKey k = AEItemKey.of(proto);
            if (g == null || k == null || anzahl <= 0) return anzahl;
            long rein = g.getStorageService().getInventory().insert(k, anzahl, simulieren ? Actionable.SIMULATE : Actionable.MODULATE,
                    IActionSource.ofMachine(MeAnschlussBlockEntity.this));
            return anzahl - rein;
        }

        @Override
        public boolean bereit() {
            return netz() != null;
        }

        @Override
        public String beschreibung() {
            IGridNode n = knoten.getNode();
            if (n == null) return "ME-Netz nicht verbunden";
            if (!n.isPowered()) return "ME-Netz ohne Strom";
            if (!n.isActive()) return "ME-Netz: kein Kanal frei";
            return "ME-Netz";
        }
    }
}
