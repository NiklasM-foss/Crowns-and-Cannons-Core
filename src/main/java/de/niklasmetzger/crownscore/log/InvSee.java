package de.niklasmetzger.crownscore.log;

import com.mojang.authlib.GameProfile;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * /cccore admin invsee, endersee, curiossee, backpacksee: fremde Inventare ansehen und bearbeiten. Online wirkt jede
 * Aenderung sofort, offline wird die Spielerdatei geladen und beim Schliessen zurueckgeschrieben (nur, solange der
 * Spieler noch offline ist). Kommt er waehrend einer Offline-Ansicht online, wird die Ansicht geschlossen.
 */
public final class InvSee {
    private InvSee() {}

    /** Inhalt einer Ansicht: Felder ueber Index, dazu Pruefungen und Abschluss. */
    public interface Quelle {
        int groesse();

        ItemStack get(int i);

        void set(int i, ItemStack s);

        default boolean darf(int i, ItemStack s) {
            return true;
        }

        /** Noch gueltig (Spieler online bzw. weiter offline)? */
        boolean gueltig();

        /** Beim Schliessen, z.B. Offline-Datei speichern. */
        default void fertig() {}
    }

    /** Ziel einer Ansicht: online der Spieler, offline seine Daten. */
    public record Ziel(UUID id, String name, ServerPlayer online) {}

    // ---- Spieler finden und offline laden -----------------------------------

    static Ziel finden(MinecraftServer server, String name) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(name);
        if (p != null) return new Ziel(p.getUUID(), p.getGameProfile().getName(), p);
        // Erst die eigenen Aufzeichnungen (wer schon auf diesem Server war), der Profil-Cache kann fremde Konten liefern
        var d = de.niklasmetzger.crownscore.data.CrownsData.get(server);
        for (var e : d.activity.entrySet()) {
            if (e.getValue().name != null && e.getValue().name.equalsIgnoreCase(name)) return new Ziel(e.getKey(), e.getValue().name, null);
        }
        Optional<GameProfile> gp = server.getProfileCache() == null ? Optional.empty() : server.getProfileCache().get(name);
        return gp.map(g -> new Ziel(g.getId(), g.getName(), null)).orElse(null);
    }

    static File datei(MinecraftServer server, UUID id) {
        return server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat").toFile();
    }

    /** Spielerdatei eines Offline-Spielers, oder null. */
    static CompoundTag laden(MinecraftServer server, UUID id) {
        File f = datei(server, id);
        if (!f.isFile()) return null;
        try {
            return NbtIo.readCompressed(f);
        } catch (Exception e) {
            CrownsCore.LOGGER.error("InvSee: Spielerdatei {} nicht lesbar", f, e);
            return null;
        }
    }

    static boolean speichern(MinecraftServer server, UUID id, CompoundTag tag) {
        if (server.getPlayerList().getPlayer(id) != null) return false; // inzwischen online: nichts ueberschreiben
        File f = datei(server, id);
        try {
            File tmp = new File(f.getParentFile(), id + "-crownscore.dat");
            NbtIo.writeCompressed(tag, tmp);
            java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (Exception e) {
            CrownsCore.LOGGER.error("InvSee: Spielerdatei {} nicht gespeichert", f, e);
            return false;
        }
    }

    /** Offline-Inventar im Index-Schema von Inventory: 0-35 Haupt, 36-39 Ruestung (Fuesse bis Kopf), 40 Nebenhand. */
    static ItemStack[] inventarAus(CompoundTag tag) {
        ItemStack[] out = new ItemStack[41];
        java.util.Arrays.fill(out, ItemStack.EMPTY);
        for (Tag t : tag.getList("Inventory", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            int slot = c.getByte("Slot") & 255, idx = slot < 36 ? slot : slot >= 100 && slot < 104 ? 36 + slot - 100 : slot == 150 ? 40 : -1;
            if (idx >= 0) out[idx] = ItemStack.of(c);
        }
        return out;
    }

    static void inventarIn(CompoundTag tag, ItemStack[] inv) {
        ListTag l = new ListTag();
        for (int i = 0; i < inv.length; i++) {
            if (inv[i].isEmpty()) continue;
            CompoundTag c = new CompoundTag();
            c.putByte("Slot", (byte) (i < 36 ? i : i < 40 ? 100 + i - 36 : 150));
            inv[i].save(c);
            l.add(c);
        }
        tag.put("Inventory", l);
    }

    static ItemStack[] enderAus(CompoundTag tag) {
        ItemStack[] out = new ItemStack[27];
        java.util.Arrays.fill(out, ItemStack.EMPTY);
        for (Tag t : tag.getList("EnderItems", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            int slot = c.getByte("Slot") & 255;
            if (slot < 27) out[slot] = ItemStack.of(c);
        }
        return out;
    }

    static void enderIn(CompoundTag tag, ItemStack[] ender) {
        ListTag l = new ListTag();
        for (int i = 0; i < ender.length; i++) {
            if (ender[i].isEmpty()) continue;
            CompoundTag c = new CompoundTag();
            c.putByte("Slot", (byte) i);
            ender[i].save(c);
            l.add(c);
        }
        tag.put("EnderItems", l);
    }

    /** Offline-Ansicht auf ein Array aus der Spielerdatei; schreibt beim Schliessen zurueck. */
    static Quelle offline(MinecraftServer server, Ziel z, CompoundTag tag, ItemStack[] arr, java.util.function.BiConsumer<CompoundTag, ItemStack[]> zurueck) {
        return new Quelle() {
            boolean geaendert;

            public int groesse() {
                return arr.length;
            }

            public ItemStack get(int i) {
                return arr[i];
            }

            public void set(int i, ItemStack s) {
                arr[i] = s;
                geaendert = true;
            }

            public boolean gueltig() {
                return server.getPlayerList().getPlayer(z.id()) == null;
            }

            public void fertig() {
                if (!geaendert) return;
                zurueck.accept(tag, arr);
                if (speichern(server, z.id(), tag)) CrownsCore.LOGGER.info("InvSee: Offline-Daten von {} geaendert", z.name());
            }
        };
    }

    // ---- Befehle ---------------------------------------------------------------

    public static int invsee(CommandSourceStack src, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer admin = src.getPlayerOrException();
        Ziel z = finden(src.getServer(), name);
        if (z == null) return fehler(src, "Spieler " + name + " ist unbekannt.");
        Quelle q;
        if (z.online() != null) {
            Inventory inv = z.online().getInventory();
            q = new Quelle() {
                public int groesse() {
                    return 41;
                }

                public ItemStack get(int i) {
                    return inv.getItem(i);
                }

                public void set(int i, ItemStack s) {
                    inv.setItem(i, s);
                    inv.setChanged();
                }

                public boolean darf(int i, ItemStack s) {
                    return i < 36 || i == 40 || s.canEquip(net.minecraft.world.entity.EquipmentSlot.byTypeAndIndex(
                            net.minecraft.world.entity.EquipmentSlot.Type.ARMOR, i - 36), z.online());
                }

                public boolean gueltig() {
                    return !z.online().isRemoved() && !z.online().hasDisconnected();
                }
            };
        } else {
            CompoundTag tag = laden(src.getServer(), z.id());
            if (tag == null) return fehler(src, "Fuer " + z.name() + " gibt es keine Spielerdatei.");
            q = offline(src.getServer(), z, tag, inventarAus(tag), InvSee::inventarIn);
        }
        // Reihe 1-3 Hauptinventar, Reihe 4 Schnellleiste, Reihe 5 Ruestung und Nebenhand
        int[] map = new int[54];
        java.util.Arrays.fill(map, -1);
        for (int i = 0; i < 27; i++) map[i] = 9 + i;
        for (int i = 0; i < 9; i++) map[27 + i] = i;
        map[36] = 39;
        map[37] = 38;
        map[38] = 37;
        map[39] = 36;
        map[41] = 40;
        oeffnen(admin, z, q, map, 6, "Inventar");
        return 1;
    }

    public static int endersee(CommandSourceStack src, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer admin = src.getPlayerOrException();
        Ziel z = finden(src.getServer(), name);
        if (z == null) return fehler(src, "Spieler " + name + " ist unbekannt.");
        Quelle q;
        if (z.online() != null) {
            Container c = z.online().getEnderChestInventory();
            q = new Quelle() {
                public int groesse() {
                    return c.getContainerSize();
                }

                public ItemStack get(int i) {
                    return c.getItem(i);
                }

                public void set(int i, ItemStack s) {
                    c.setItem(i, s);
                    c.setChanged();
                }

                public boolean gueltig() {
                    return !z.online().hasDisconnected();
                }
            };
        } else {
            CompoundTag tag = laden(src.getServer(), z.id());
            if (tag == null) return fehler(src, "Fuer " + z.name() + " gibt es keine Spielerdatei.");
            q = offline(src.getServer(), z, tag, enderAus(tag), InvSee::enderIn);
        }
        int[] map = new int[27];
        for (int i = 0; i < 27; i++) map[i] = i;
        oeffnen(admin, z, q, map, 3, "Endertruhe");
        return 1;
    }

    public static int curiossee(CommandSourceStack src, String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer admin = src.getPlayerOrException();
        if (!ModList.get().isLoaded("curios")) return fehler(src, "Curios ist nicht installiert.");
        Ziel z = finden(src.getServer(), name);
        if (z == null) return fehler(src, "Spieler " + name + " ist unbekannt.");
        if (z.online() == null) return fehler(src, "Curios-Slots gehen nur, solange " + z.name() + " online ist.");
        Quelle q = InvSeeMods.curios(z.online());
        if (q == null || q.groesse() == 0) return fehler(src, z.name() + " hat keine Curios-Slots.");
        seiten(admin, z, q, "Curios");
        return 1;
    }

    /** Backpacks des Spielers: ohne Nummer die Liste, mit Nummer der Inhalt. */
    public static int backpacksee(CommandSourceStack src, String name, int nr) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer admin = src.getPlayerOrException();
        if (!ModList.get().isLoaded("sophisticatedbackpacks")) return fehler(src, "Sophisticated Backpacks ist nicht installiert.");
        Ziel z = finden(src.getServer(), name);
        if (z == null) return fehler(src, "Spieler " + name + " ist unbekannt.");
        List<Fund> funde = backpacks(src.getServer(), z);
        if (funde == null) return fehler(src, "Fuer " + z.name() + " gibt es keine Spielerdatei.");
        if (funde.isEmpty()) {
            Msg.info(src, z.name() + " hat keine Backpacks dabei (Inventar, Endertruhe" + (z.online() != null ? ", Curios" : "") + ").");
            return 1;
        }
        if (nr <= 0) {
            Msg.info(src, "Backpacks von §f" + z.name() + "§r" + (z.online() == null ? " (offline)" : "") + ":");
            for (int i = 0; i < funde.size(); i++) {
                Fund f = funde.get(i);
                String befehl = "/cccore admin backpacksee " + z.name() + " " + (i + 1);
                MutableComponent zeile = Component.literal(" §e[" + (i + 1) + "] §f" + f.stack().getHoverName().getString() + " §7" + f.ort()
                        + ", " + InvSeeMods.slots(f.stack()) + " Slots");
                zeile.setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, befehl))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Inhalt oeffnen"))));
                src.sendSuccess(() -> zeile, false);
            }
            return 1;
        }
        if (nr > funde.size()) return fehler(src, z.name() + " hat nur " + funde.size() + " Backpacks.");
        Fund f = funde.get(nr - 1);
        Quelle q = InvSeeMods.rucksack(f.stack(), () -> z.online() == null || !z.online().hasDisconnected());
        if (q == null) return fehler(src, "Der Inhalt dieses Backpacks ist nicht lesbar.");
        seiten(admin, z, q, f.stack().getHoverName().getString());
        return 1;
    }

    record Fund(ItemStack stack, String ort) {}

    /** Backpacks in Inventar, Endertruhe und (online) Curios. null = keine Spielerdatei. */
    static List<Fund> backpacks(MinecraftServer server, Ziel z) {
        List<Fund> l = new ArrayList<>();
        ItemStack[] inv, ender;
        if (z.online() != null) {
            inv = new ItemStack[41];
            for (int i = 0; i < 41; i++) inv[i] = z.online().getInventory().getItem(i);
            ender = new ItemStack[27];
            for (int i = 0; i < 27; i++) ender[i] = z.online().getEnderChestInventory().getItem(i);
        } else {
            CompoundTag tag = laden(server, z.id());
            if (tag == null) return null;
            inv = inventarAus(tag);
            ender = enderAus(tag);
        }
        for (int i = 0; i < inv.length; i++) {
            if (InvSeeMods.istRucksack(inv[i])) l.add(new Fund(inv[i], i < 9 ? "Schnellleiste " + (i + 1) : i < 36 ? "Inventar" : i < 40 ? "Ruestung" : "Nebenhand"));
        }
        if (z.online() != null && ModList.get().isLoaded("curios")) {
            Quelle c = InvSeeMods.curios(z.online());
            if (c != null) for (int i = 0; i < c.groesse(); i++) if (InvSeeMods.istRucksack(c.get(i))) l.add(new Fund(c.get(i), "Curios"));
        }
        for (ItemStack s : ender) if (InvSeeMods.istRucksack(s)) l.add(new Fund(s, "Endertruhe"));
        return l;
    }

    private static int fehler(CommandSourceStack src, String s) {
        Msg.err(src, s);
        return 0;
    }

    // ---- Menue -------------------------------------------------------------------

    /** Feste Ansicht: map[Feld] = Index in der Quelle, -1 = gesperrt (Deko). */
    static void oeffnen(ServerPlayer admin, Ziel z, Quelle q, int[] map, int reihen, String was) {
        Ansicht a = new Ansicht(q, map, z, was);
        String titel = was + " von " + z.name() + (z.online() == null ? " (offline)" : "");
        admin.openMenu(new SimpleMenuProvider((id, inv, pl) -> new AnsichtMenu(id, inv, a, reihen), Component.literal(titel)));
        CrownsCore.LOGGER.info("InvSee: {} oeffnet {} von {}", admin.getGameProfile().getName(), was, z.name());
    }

    /** Ansicht mit Seiten: 45 Felder Inhalt, unten zurueck, Info und weiter. */
    public static void seiten(ServerPlayer admin, Ziel z, Quelle q, String was) {
        int[] map = new int[54];
        Ansicht a = new Ansicht(q, map, z, was);
        a.seite(0);
        String titel = was + " von " + z.name() + (z.online() == null ? " (offline)" : "");
        admin.openMenu(new SimpleMenuProvider((id, inv, pl) -> new AnsichtMenu(id, inv, a, 6), Component.literal(titel)));
        CrownsCore.LOGGER.info("InvSee: {} oeffnet {} von {}", admin.getGameProfile().getName(), was, z.name());
    }

    static ItemStack deko(net.minecraft.world.item.Item item, String text) {
        ItemStack s = new ItemStack(item);
        s.setHoverName(Component.literal(text).withStyle(s2 -> s2.withItalic(false).withColor(ChatFormatting.GRAY)));
        s.getOrCreateTag().putBoolean("crownscoreDeko", true);
        return s;
    }

    /** Container zwischen Menue und Quelle. Gesperrte Felder zeigen Deko und lassen sich nicht bedienen. */
    static final class Ansicht implements Container {
        final Quelle q;
        final int[] map;
        final Ziel ziel;
        final String was;
        final ItemStack[] deko;
        int seite = -1, seiten = 1;

        Ansicht(Quelle q, int[] map, Ziel ziel, String was) {
            this.q = q;
            this.map = map;
            this.ziel = ziel;
            this.was = was;
            this.deko = new ItemStack[map.length];
            ItemStack glas = deko(Items.GRAY_STAINED_GLASS_PANE, " ");
            for (int i = 0; i < map.length; i++) deko[i] = glas;
        }

        boolean blaettert() {
            return seite >= 0;
        }

        void seite(int s) {
            seiten = Math.max(1, (q.groesse() + 44) / 45);
            seite = Math.max(0, Math.min(seiten - 1, s));
            for (int i = 0; i < 45; i++) {
                int idx = seite * 45 + i;
                map[i] = idx < q.groesse() ? idx : -1;
            }
            for (int i = 45; i < 54; i++) map[i] = -1;
            deko[45] = seite > 0 ? deko(Items.ARROW, "Seite " + seite + " (zurueck)") : deko(Items.GRAY_STAINED_GLASS_PANE, " ");
            deko[53] = seite < seiten - 1 ? deko(Items.ARROW, "Seite " + (seite + 2) + " (weiter)") : deko(Items.GRAY_STAINED_GLASS_PANE, " ");
            deko[49] = deko(Items.PAPER, was + ": Seite " + (seite + 1) + " von " + seiten + ", " + q.groesse() + " Felder");
        }

        @Override
        public int getContainerSize() {
            return map.length;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public ItemStack getItem(int i) {
            return map[i] >= 0 ? q.get(map[i]) : deko[i];
        }

        @Override
        public ItemStack removeItem(int i, int n) {
            if (map[i] < 0) return ItemStack.EMPTY;
            ItemStack s = q.get(map[i]);
            if (s.isEmpty() || n <= 0) return ItemStack.EMPTY;
            // Backpacks mit Stapel-Upgrade halten mehr als einen Stapel: nie mehr als einen Stapel herausgeben
            int k = Math.min(n, Math.min(s.getCount(), s.getMaxStackSize()));
            ItemStack rest = s.copy();
            rest.shrink(k);
            ItemStack raus = s.copy();
            raus.setCount(k);
            q.set(map[i], rest.isEmpty() ? ItemStack.EMPTY : rest);
            return raus;
        }

        @Override
        public ItemStack removeItemNoUpdate(int i) {
            return removeItem(i, Integer.MAX_VALUE);
        }

        @Override
        public void setItem(int i, ItemStack s) {
            if (map[i] >= 0) q.set(map[i], s);
        }

        @Override
        public boolean canPlaceItem(int i, ItemStack s) {
            return map[i] >= 0 && q.darf(map[i], s);
        }

        @Override
        public void setChanged() {}

        @Override
        public boolean stillValid(Player p) {
            return q.gueltig();
        }

        @Override
        public void clearContent() {}
    }

    /** Truhenmenue, das gesperrte Felder ignoriert und Seitenknoepfe auswertet. */
    static final class AnsichtMenu extends ChestMenu {
        final Ansicht a;

        AnsichtMenu(int id, Inventory inv, Ansicht a, int reihen) {
            super(reihen == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6, id, inv, a, reihen);
            this.a = a;
        }

        private boolean gesperrt(int slot) {
            return slot >= 0 && slot < a.map.length && a.map[slot] < 0;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player p) {
            if (gesperrt(slot)) {
                if (a.blaettert() && type == ClickType.PICKUP && (slot == 45 || slot == 53)) {
                    a.seite(a.seite + (slot == 45 ? -1 : 1));
                    broadcastChanges();
                }
                return;
            }
            // Uebergrosser Stapel (Backpack mit Stapel-Upgrade): nur herausnehmen, sonst tauscht Minecraft die Stapel
            if (slot >= 0 && slot < a.map.length) {
                ItemStack cur = a.q.get(a.map[slot]);
                if (cur.getCount() > cur.getMaxStackSize()
                        && !((type == ClickType.PICKUP && getCarried().isEmpty()) || type == ClickType.QUICK_MOVE)) return;
            }
            super.clicked(slot, button, type, p);
        }

        @Override
        public ItemStack quickMoveStack(Player p, int index) {
            if (gesperrt(index)) return ItemStack.EMPTY;
            return super.quickMoveStack(p, index);
        }

        @Override
        public boolean canTakeItemForPickAll(ItemStack s, net.minecraft.world.inventory.Slot slot) {
            return slot.container != a || a.map[slot.getContainerSlot()] >= 0;
        }

        @Override
        public void removed(Player p) {
            super.removed(p);
            a.q.fertig();
            CrownsCore.LOGGER.info("InvSee: {} schliesst {} von {}", p.getGameProfile().getName(), a.was, a.ziel.name());
        }
    }

    /** Offline-Ansichten schliessen, sobald der Spieler online kommt (sonst wuerde das Speichern seine Daten ueberschreiben). */
    public static final class InvSeeEvents {
        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (!(e.getEntity() instanceof ServerPlayer neu)) return;
            for (ServerPlayer p : neu.server.getPlayerList().getPlayers()) {
                if (p.containerMenu instanceof AnsichtMenu m && m.a.ziel.online() == null && m.a.ziel.id().equals(neu.getUUID())) {
                    p.closeContainer();
                    Msg.player(p, "§e" + neu.getGameProfile().getName() + " ist online gekommen, die Offline-Ansicht wurde ohne Speichern geschlossen.");
                }
            }
        }
    }
}
