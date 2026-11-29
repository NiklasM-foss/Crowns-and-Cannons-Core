package de.niklasmetzger.crownscore.log;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.util.function.BooleanSupplier;

/**
 * Anbindung an Curios und Sophisticated Backpacks fuer InvSee. Die Klassen der Mods werden nur in den inneren Klassen
 * angefasst, die erst geladen werden, wenn die Mod da ist.
 */
final class InvSeeMods {
    private InvSeeMods() {}

    static boolean istRucksack(ItemStack s) {
        return !s.isEmpty() && ModList.get().isLoaded("sophisticatedbackpacks") && Sb.istRucksack(s);
    }

    static int slots(ItemStack s) {
        IItemHandlerModifiable h = Sb.inhalt(s);
        return h == null ? 0 : h.getSlots();
    }

    static InvSee.Quelle curios(ServerPlayer p) {
        IItemHandlerModifiable h = Curios.slots(p);
        return h == null ? null : handler(h, () -> !p.hasDisconnected());
    }

    static InvSee.Quelle rucksack(ItemStack s, BooleanSupplier gueltig) {
        IItemHandlerModifiable h = Sb.inhalt(s);
        return h == null ? null : handler(h, gueltig);
    }

    private static InvSee.Quelle handler(IItemHandlerModifiable h, BooleanSupplier gueltig) {
        return new InvSee.Quelle() {
            public int groesse() {
                return h.getSlots();
            }

            public ItemStack get(int i) {
                return h.getStackInSlot(i);
            }

            public void set(int i, ItemStack s) {
                h.setStackInSlot(i, s);
            }

            public boolean darf(int i, ItemStack s) {
                return h.isItemValid(i, s);
            }

            public boolean gueltig() {
                return gueltig.getAsBoolean();
            }
        };
    }

    private static final class Sb {
        static boolean istRucksack(ItemStack s) {
            return s.getItem() instanceof net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
        }

        /** Inhalt eines Backpacks; liegt in den Weltdaten von Sophisticated Backpacks, gilt also auch offline. */
        static IItemHandlerModifiable inhalt(ItemStack s) {
            if (!ModList.get().isLoaded("sophisticatedbackpacks") || !istRucksack(s)) return null;
            return s.getCapability(net.p3pp3rf1y.sophisticatedbackpacks.api.CapabilityBackpackWrapper.getCapabilityInstance())
                    .map(w -> (IItemHandlerModifiable) w.getInventoryHandler()).orElse(null);
        }
    }

    private static final class Curios {
        static IItemHandlerModifiable slots(ServerPlayer p) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p)
                    .map(top.theillusivec4.curios.api.type.capability.ICuriosItemHandler::getEquippedCurios).orElse(null);
        }
    }
}
