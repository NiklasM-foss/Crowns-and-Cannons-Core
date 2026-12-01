package de.niklasmetzger.crownscore.startpaket;

import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Startpaket bearbeiten wie das eigene Inventar: oben drei Reihen Inventar, darunter die Schnellleiste, unten
 * Helm, Brustpanzer, Hose, Schuhe und Zweithand. Beim Schliessen wird gespeichert.
 */
public final class StartpaketMenu extends ChestMenu {
    /** Truhenplatz 36-40 -> Inventarplatz (Helm 39, Brust 38, Hose 37, Schuhe 36, Zweithand 40). */
    private static final int[] UNTEN = {39, 38, 37, 36, 40};
    private static final int FREI_AB = 41, PLAETZE = 45;

    private final SimpleContainer box;

    private StartpaketMenu(int id, Inventory inv, SimpleContainer box) {
        super(MenuType.GENERIC_9x5, id, inv, box, 5);
        this.box = box;
    }

    public static int inventarPlatz(int truhe) {
        if (truhe < 27) return truhe + 9;
        if (truhe < 36) return truhe - 27;
        return UNTEN[truhe - 36];
    }

    public static void oeffnen(ServerPlayer p) {
        StartpaketData d = StartpaketData.get(p.server);
        SimpleContainer box = new SimpleContainer(PLAETZE);
        for (int i = 0; i < FREI_AB; i++) box.setItem(i, d.items[inventarPlatz(i)].copy());
        box.setItem(41, schild(Items.IRON_HELMET, "Unten links: Rüstung", List.of("Helm, Brustpanzer, Hose, Schuhe,", "danach die Zweithand")));
        box.setItem(42, schild(Items.CHEST, "Oben: Inventar", List.of("Die vierte Reihe ist die Schnellleiste.")));
        box.setItem(43, schild(Items.GOLD_INGOT, "Startgeld: " + Msg.money(d.geld), List.of("Ändern mit /startpaket geld <Betrag>")));
        box.setItem(44, schild(d.aktiv ? Items.LIME_DYE : Items.GRAY_DYE, d.aktiv ? "Ausgabe ist an" : "Ausgabe ist aus",
                List.of("Neue Spieler bekommen das Paket", "beim allerersten Login.", "/startpaket an | aus")));
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new StartpaketMenu(id, inv, box), Component.literal("Startpaket")));
    }

    private static ItemStack schild(Item icon, String titel, List<String> lore) {
        ItemStack s = new ItemStack(icon);
        s.setHoverName(Component.literal(titel).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GOLD)));
        CompoundTag display = s.getOrCreateTagElement("display");
        ListTag l = new ListTag();
        for (String line : lore) l.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(line).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)))));
        display.put("Lore", l);
        s.getOrCreateTag().putBoolean("crownscoreSchild", true);
        return s;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot >= FREI_AB && slot < PLAETZE) {
            sendAllDataToRemote();
            return;
        }
        // Zahlentasten und Doppelklick koennten sonst Schilder bewegen
        if (type == ClickType.PICKUP_ALL) {
            ItemStack c = getCarried();
            if (!c.isEmpty() && c.hasTag() && c.getTag().getBoolean("crownscoreSchild")) return;
        }
        super.clicked(slot, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem() || (index >= FREI_AB && index < PLAETZE)) return ItemStack.EMPTY;
        ItemStack s = slot.getItem();
        ItemStack vorher = s.copy();
        boolean ok = index < PLAETZE ? moveItemStackTo(s, PLAETZE, slots.size(), true) : moveItemStackTo(s, 0, FREI_AB, false);
        if (!ok) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return vorher;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!(player instanceof ServerPlayer p)) return;
        StartpaketData d = StartpaketData.get(p.server);
        for (int i = 0; i < FREI_AB; i++) d.items[inventarPlatz(i)] = box.getItem(i).copy();
        d.setDirty();
        Msg.player(p, "§aStartpaket gespeichert: §f" + d.anzahl() + " Plätze belegt§7, Startgeld " + Msg.money(d.geld) + (d.aktiv ? "" : " §c(Ausgabe ist aus)"));
    }
}
