package de.niklasmetzger.crownscore.rueckruf;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.handel.Postfach;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Rueckruf gesperrter Items: Wer ein zurueckgerufenes Item hat (Inventar, Rüstung, Endertruhe, Rucksaecke und
 * Shulkerkisten darin, geoeffnete Truhen), dem wird es abgenommen. Dafuer gibt es die Zutaten des Rezepts zurueck, bei
 * Mekanism-Ausruestung auch die eingebauten Module, gepackt in einen Rucksack (Sophisticated Backpacks, sonst eine
 * Shulkerkiste). Das Rezept wird auch gefunden, wenn KubeJS es entfernt hat: dann aus den Rezeptdateien der Mods.
 */
public final class RueckrufService {
    private RueckrufService() {}

    /** Zutaten fuer ein Stueck plus wie viele Stueck das Rezept ergibt. */
    public record Erstattung(List<ItemStack> zutaten, int ergibt, String quelle) {}

    private static final Map<Item, Optional<Erstattung>> CACHE = new HashMap<>();
    private static final String[][] RUCKSAECKE = {
            {"sophisticatedbackpacks:backpack", "27"}, {"sophisticatedbackpacks:copper_backpack", "45"},
            {"sophisticatedbackpacks:iron_backpack", "54"}, {"sophisticatedbackpacks:gold_backpack", "81"},
            {"sophisticatedbackpacks:diamond_backpack", "108"}, {"sophisticatedbackpacks:netherite_backpack", "120"}};

    public static void cacheLeeren() {
        CACHE.clear();
    }

    public static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !ForgeRegistries.ITEMS.containsKey(rl)) return null;
        return ForgeRegistries.ITEMS.getValue(rl);
    }

    public static boolean gesperrt(MinecraftServer server, ItemStack s) {
        return !s.isEmpty() && sperre(server).contains(s.getItem());
    }

    private static java.util.Set<Item> sperre = java.util.Set.of();
    private static java.util.Set<String> sperreStand = java.util.Set.of();

    /** Gesperrte Items als Item-Menge, neu gebaut nur wenn sich die Liste aendert (wird jeden Tick gebraucht). */
    static java.util.Set<Item> sperre(MinecraftServer server) {
        java.util.Set<String> ids = RueckrufData.get(server).items;
        if (!ids.equals(sperreStand)) {
            java.util.Set<Item> m = new java.util.HashSet<>();
            for (String id : ids) {
                Item i = item(id);
                if (i != null) m.add(i);
            }
            sperre = m;
            sperreStand = java.util.Set.copyOf(ids);
        }
        return sperre;
    }

    /** Schneller Blick: liegt im Inventar oder am Mauszeiger etwas Gesperrtes? */
    static boolean schnell(ServerPlayer p) {
        java.util.Set<Item> s = sperre(p.server);
        if (s.isEmpty()) return false;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack x = inv.getItem(i);
            if (!x.isEmpty() && s.contains(x.getItem())) return true;
        }
        ItemStack maus = p.containerMenu.getCarried();
        return !maus.isEmpty() && s.contains(maus.getItem());
    }

    // ------------------------------------------------------------------ Rezept finden

    public static Optional<Erstattung> erstattung(MinecraftServer server, Item item) {
        return CACHE.computeIfAbsent(item, i -> Optional.ofNullable(suchen(server, i)));
    }

    private static Erstattung suchen(MinecraftServer server, Item item) {
        RecipeManager rm = server.getRecipeManager();
        // Erst die geladenen Rezepte (Werkbank bevorzugt), dann die Dateien der Mods, falls KubeJS es entfernt hat
        Erstattung beste = null;
        for (Recipe<?> r : rm.getRecipes()) {
            ItemStack aus;
            try {
                aus = r.getResultItem(server.registryAccess());
            } catch (Exception e) {
                continue;
            }
            if (aus.isEmpty() || aus.getItem() != item) continue;
            Erstattung e = aus(r, aus.getCount(), "Rezept " + r.getId());
            if (e == null) continue;
            if (r.getType() == net.minecraft.world.item.crafting.RecipeType.CRAFTING) return e;
            if (beste == null) beste = e;
        }
        if (beste != null) return beste;
        return ausDateien(server, item);
    }

    /** Rezept aus den Rezeptdateien der Mods, auch wenn der Server (KubeJS) es entfernt hat. */
    public static Erstattung ausDateien(MinecraftServer server, Item item) {
        ResourceLocation ziel = ForgeRegistries.ITEMS.getKey(item);
        if (ziel == null) return null;
        String zielId = ziel.toString();
        Map<ResourceLocation, Resource> dateien = server.getResourceManager().listResources("recipes", rl -> rl.getPath().endsWith(".json"));
        // Rezepte aus dem Namensraum des Items zuerst
        List<Map.Entry<ResourceLocation, Resource>> sortiert = new ArrayList<>(dateien.entrySet());
        sortiert.sort((a, b) -> Boolean.compare(!a.getKey().getNamespace().equals(ziel.getNamespace()), !b.getKey().getNamespace().equals(ziel.getNamespace())));
        for (Map.Entry<ResourceLocation, Resource> en : sortiert) {
            JsonObject json;
            try (Reader rd = en.getValue().openAsReader()) {
                JsonElement el = JsonParser.parseReader(rd);
                if (!el.isJsonObject()) continue;
                json = el.getAsJsonObject();
            } catch (Exception e) {
                continue;
            }
            if (!liefert(json, zielId)) continue;
            String pfad = en.getKey().getPath();
            ResourceLocation id = new ResourceLocation(en.getKey().getNamespace(), pfad.substring("recipes/".length(), pfad.length() - 5));
            try {
                Recipe<?> r = RecipeManager.fromJson(id, json, ICondition.IContext.EMPTY);
                ItemStack aus = r.getResultItem(server.registryAccess());
                Erstattung e = aus(r, Math.max(1, aus.getCount()), "Datei " + id + " (vom Server entfernt)");
                if (e != null) return e;
            } catch (Exception e) {
                CrownsCore.LOGGER.debug("Rueckruf: Rezept {} nicht lesbar: {}", id, e.toString());
            }
        }
        return null;
    }

    /** Schneller Vorfilter: steht das Item als Ergebnis in der Rezeptdatei? */
    private static boolean liefert(JsonObject json, String item) {
        JsonElement r = json.get("result");
        if (r == null) r = json.get("output");
        if (r == null) return false;
        if (r.isJsonPrimitive()) return item.equals(r.getAsString());
        if (r.isJsonObject()) {
            JsonObject o = r.getAsJsonObject();
            for (String k : new String[]{"item", "id"}) {
                if (o.has(k) && o.get(k).isJsonPrimitive() && item.equals(o.get(k).getAsString())) return true;
            }
        }
        return false;
    }

    private static Erstattung aus(Recipe<?> r, int ergibt, String quelle) {
        Map<Item, Integer> menge = new LinkedHashMap<>();
        for (Ingredient ing : r.getIngredients()) {
            if (ing.isEmpty()) continue;
            ItemStack[] m = ing.getItems();
            if (m.length == 0 || m[0].isEmpty()) continue;
            menge.merge(m[0].getItem(), m[0].getCount(), Integer::sum);
        }
        if (menge.isEmpty()) return null;
        List<ItemStack> z = new ArrayList<>();
        menge.forEach((i, n) -> z.add(new ItemStack(i, n)));
        return new Erstattung(z, Math.max(1, ergibt), quelle);
    }

    /** Was es fuer einen eingezogenen Stapel zurueckgibt: Zutaten plus eingebaute Mekanism-Module. */
    public static List<ItemStack> erstattungFuer(MinecraftServer server, ItemStack s) {
        List<ItemStack> out = new ArrayList<>();
        erstattung(server, s.getItem()).ifPresent(e -> {
            for (ItemStack z : e.zutaten()) {
                int n = z.getCount() * s.getCount() / e.ergibt();
                if (n > 0) out.add(new ItemStack(z.getItem(), n));
            }
        });
        out.addAll(module(s));
        return out;
    }

    /** Mekanism legt eingebaute Module unter mekData.modules ab: "mekanism:energy_unit" -> {amount: 8}. */
    static List<ItemStack> module(ItemStack s) {
        List<ItemStack> out = new ArrayList<>();
        CompoundTag tag = s.getTag();
        if (tag == null || !tag.contains("mekData", Tag.TAG_COMPOUND)) return out;
        CompoundTag mods = tag.getCompound("mekData").getCompound("modules");
        for (String k : mods.getAllKeys()) {
            ResourceLocation rl = ResourceLocation.tryParse(k);
            if (rl == null) continue;
            Item modul = item(rl.getNamespace() + ":module_" + rl.getPath());
            if (modul == null) continue;
            int n = Math.max(1, mods.getCompound(k).getInt("amount")) * s.getCount();
            out.add(new ItemStack(modul, n));
        }
        return out;
    }

    // ------------------------------------------------------------------ Einziehen

    /** Durchsucht den Spieler und zieht alles Gesperrte ein. Gibt die eingezogenen Stapel zurueck. */
    public static List<ItemStack> einziehen(ServerPlayer p) {
        MinecraftServer server = p.server;
        List<ItemStack> weg = new ArrayList<>();
        if (RueckrufData.get(server).items.isEmpty() || p.isCreative() || p.isSpectator()) return weg;
        Inventory inv = p.getInventory();
        container(server, inv, weg, 0);
        container(server, p.getEnderChestInventory(), weg, 0);
        if (p.containerMenu != p.inventoryMenu) menue(server, p.containerMenu, inv, weg);
        ItemStack maus = p.containerMenu.getCarried();
        if (gesperrt(server, maus)) {
            weg.add(maus.copy());
            p.containerMenu.setCarried(ItemStack.EMPTY);
        }
        if (!weg.isEmpty()) {
            inv.setChanged();
            p.inventoryMenu.broadcastChanges();
            p.containerMenu.broadcastChanges();
            erstatten(p, weg);
        }
        return weg;
    }

    private static void container(MinecraftServer server, Container c, List<ItemStack> weg, int tiefe) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty()) continue;
            if (gesperrt(server, s)) {
                weg.add(s.copy());
                c.setItem(i, ItemStack.EMPTY);
                continue;
            }
            innen(server, s, weg, tiefe);
        }
    }

    /** In Rucksaecken (Item-Handler) und Shulkerkisten (BlockEntityTag) nachsehen. */
    private static void innen(MinecraftServer server, ItemStack s, List<ItemStack> weg, int tiefe) {
        if (tiefe >= 3) return;
        CompoundTag bet = s.getTagElement("BlockEntityTag");
        if (bet != null && bet.contains("Items", Tag.TAG_LIST)) {
            ListTag items = bet.getList("Items", Tag.TAG_COMPOUND);
            boolean geaendert = false;
            for (int i = items.size() - 1; i >= 0; i--) {
                ItemStack x = ItemStack.of(items.getCompound(i));
                if (gesperrt(server, x)) {
                    weg.add(x);
                    items.remove(i);
                    geaendert = true;
                }
            }
            if (geaendert) bet.put("Items", items);
            return;
        }
        IItemHandler h;
        try {
            h = s.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
        } catch (Exception e) {
            return;
        }
        if (h == null) return;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack x = h.getStackInSlot(i);
            if (x.isEmpty()) continue;
            if (gesperrt(server, x)) {
                ItemStack raus;
                if (h instanceof IItemHandlerModifiable m) {
                    raus = x.copy();
                    m.setStackInSlot(i, ItemStack.EMPTY);
                } else {
                    raus = h.extractItem(i, x.getCount(), false);
                }
                if (!raus.isEmpty()) weg.add(raus);
                continue;
            }
            innen(server, x, weg, tiefe + 1);
        }
    }

    /** Offene Truhe oder Maschine: was nicht zum Spielerinventar gehoert. */
    private static void menue(MinecraftServer server, AbstractContainerMenu m, Inventory inv, List<ItemStack> weg) {
        for (Slot sl : m.slots) {
            if (sl.container == inv || !sl.hasItem()) continue;
            ItemStack s = sl.getItem();
            if (gesperrt(server, s)) {
                weg.add(s.copy());
                sl.set(ItemStack.EMPTY);
                continue;
            }
            innen(server, s, weg, 0);
        }
    }

    // ------------------------------------------------------------------ Erstatten

    private static void erstatten(ServerPlayer p, List<ItemStack> weg) {
        MinecraftServer server = p.server;
        RueckrufData d = RueckrufData.get(server);
        List<ItemStack> zurueck = new ArrayList<>();
        Map<String, Integer> zusammen = new LinkedHashMap<>();
        for (ItemStack s : weg) {
            zurueck.addAll(erstattungFuer(server, s));
            zusammen.merge(s.getHoverName().getString(), s.getCount(), Integer::sum);
            ResourceLocation rl = ForgeRegistries.ITEMS.getKey(s.getItem());
            d.protokollieren(new RueckrufData.Eintrag(TimeUtil.now(), p.getGameProfile().getName(), rl == null ? "?" : rl.toString(), s.getCount()));
        }
        StringBuilder was = new StringBuilder();
        zusammen.forEach((n, c) -> was.append(was.length() == 0 ? "" : ", ").append(c).append("x ").append(n));
        List<ItemStack> pakete = packen(stapeln(zurueck), "Rückruf: Erstattung");
        int ins = 0, post = 0;
        for (ItemStack pk : pakete) {
            ItemStack k = pk.copy();
            if (p.getInventory().add(k) && k.isEmpty()) {
                ins++;
            } else {
                Postfach.an(server, p.getUUID(), "Rückruf: Erstattung", "Eingezogen: " + was + ". Die Zutaten liegen im Rucksack.", null, pk);
                post++;
            }
        }
        String wohin = pakete.isEmpty() ? "§7Für diese Items gibt es kein Rezept, also keine Erstattung."
                : (ins > 0 ? "§fDie Zutaten liegen im Rucksack in deinem Inventar." : "")
                + (post > 0 ? " §fInventar voll: der Rucksack liegt in deinem §e/postfach§f." : "");
        Msg.player(p, "§cRückruf: §f" + was + " §cwurde eingezogen, weil es auf dem Server gesperrt ist. " + wohin.trim());
        CrownsCore.LOGGER.info("Rueckruf: {} eingezogen bei {}, {} Pakete", was, p.getGameProfile().getName(), pakete.size());
    }

    private static List<ItemStack> stapeln(List<ItemStack> roh) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : roh) {
            int rest = s.getCount();
            for (ItemStack o : out) {
                if (rest <= 0) break;
                if (!ItemStack.isSameItemSameTags(o, s)) continue;
                int platz = o.getMaxStackSize() - o.getCount();
                int n = Math.min(platz, rest);
                o.grow(n);
                rest -= n;
            }
            while (rest > 0) {
                int n = Math.min(rest, s.getMaxStackSize());
                out.add(s.copyWithCount(n));
                rest -= n;
            }
        }
        return out;
    }

    /** Packt Stapel in Rucksaecke (kleinster, der passt), ohne Sophisticated Backpacks in Shulkerkisten. */
    static List<ItemStack> packen(List<ItemStack> stapel, String name) {
        List<ItemStack> out = new ArrayList<>();
        List<ItemStack> rest = new ArrayList<>(stapel);
        while (!rest.isEmpty()) {
            ItemStack beutel = rucksack(rest.size());
            if (beutel != null) {
                IItemHandler h = beutel.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
                if (h != null) {
                    List<ItemStack> uebrig = new ArrayList<>();
                    for (ItemStack s : rest) {
                        ItemStack r = s.copy();
                        for (int i = 0; i < h.getSlots() && !r.isEmpty(); i++) r = h.insertItem(i, r, false);
                        if (!r.isEmpty()) uebrig.add(r);
                    }
                    if (uebrig.size() < rest.size() || uebrig.isEmpty()) {
                        beutel.setHoverName(Component.literal(name));
                        out.add(beutel);
                        rest = uebrig;
                        continue;
                    }
                }
            }
            // Ersatz: Shulkerkiste mit 27 Plaetzen
            ItemStack kiste = new ItemStack(Items.SHULKER_BOX);
            ListTag l = new ListTag();
            int n = Math.min(27, rest.size());
            for (int i = 0; i < n; i++) {
                CompoundTag t = rest.get(i).save(new CompoundTag());
                t.putByte("Slot", (byte) i);
                l.add(t);
            }
            kiste.getOrCreateTagElement("BlockEntityTag").put("Items", l);
            kiste.setHoverName(Component.literal(name));
            out.add(kiste);
            rest = new ArrayList<>(rest.subList(n, rest.size()));
        }
        return out;
    }

    private static ItemStack rucksack(int plaetze) {
        String[] gross = null;
        for (String[] r : RUCKSAECKE) {
            if (item(r[0]) == null) continue;
            gross = r;
            if (Integer.parseInt(r[1]) >= plaetze) break;
        }
        return gross == null ? null : new ItemStack(item(gross[0]));
    }

    // ------------------------------------------------------------------ Ausloeser

    public static int alleOnline(MinecraftServer server) {
        int n = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!einziehen(p).isEmpty()) n++;
        return n;
    }

    public static void everyMinute(MinecraftServer server) {
        if (RueckrufData.get(server).items.isEmpty()) return;
        alleOnline(server);
    }

    public static final class Events {
        /** Sobald ein gesperrtes Item ins Inventar kommt (aufheben, aus der Truhe, /give, herstellen), sofort einziehen. */
        @SubscribeEvent
        public void onTick(net.minecraftforge.event.TickEvent.PlayerTickEvent e) {
            if (e.phase != net.minecraftforge.event.TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
            if (p.isCreative() || p.isSpectator() || !schnell(p)) return;
            einziehen(p);
        }

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            MinecraftServer server = p.server;
            if (RueckrufData.get(server).items.isEmpty()) return;
            server.tell(new TickTask(server.getTickCount() + 60, () -> {
                if (!p.isRemoved()) einziehen(p);
            }));
        }

        @SubscribeEvent
        public void onOpen(PlayerContainerEvent.Open e) {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            if (RueckrufData.get(p.server).items.isEmpty()) return;
            // Erst im naechsten Tick, wenn der Inhalt der Truhe geladen ist
            p.server.tell(new TickTask(p.server.getTickCount() + 1, () -> {
                if (!p.isRemoved()) einziehen(p);
            }));
        }
    }
}
