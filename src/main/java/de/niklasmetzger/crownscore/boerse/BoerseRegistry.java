package de.niklasmetzger.crownscore.boerse;

import de.niklasmetzger.crownscore.CrownsCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Bloecke der Warenboerse. Der allgemeine Anschluss gibt es immer, die Anschluesse fuer AE2, Mekanism QIO und Create
 * nur, wenn die Mod geladen ist (Server und Client haben dasselbe Modpack, die Register stimmen also ueberein).
 */
public final class BoerseRegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, CrownsCore.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, CrownsCore.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CrownsCore.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CrownsCore.MODID);

    /** Alle Boersen-Items fuer den Kreativ-Reiter. */
    static final List<RegistryObject<Item>> ALLE = new ArrayList<>();

    public static final RegistryObject<Block> INVENTAR = block("boersenanschluss",
            () -> new AnschlussBlock(eigenschaften(MapColor.WOOD, SoundType.WOOD), AnschlussBlockEntity::new,
                    "Schliesst Truhen, Faesser, Iron Chests, Storage Drawers und andere Inventare an der Seite an"));
    @SuppressWarnings("ConstantConditions")
    public static final RegistryObject<BlockEntityType<AnschlussBlockEntity>> INVENTAR_BE = BLOCK_ENTITIES.register("boersenanschluss",
            () -> BlockEntityType.Builder.of(AnschlussBlockEntity::new, INVENTAR.get()).build(null));

    /** Gericht: Richterpult und Rednerpult (keine Block-Entity, Zustand liegt im GerichtService). */
    public static final RegistryObject<Block> RICHTERPULT = block("richterpult",
            () -> new de.niklasmetzger.crownscore.gericht.PultBlock(eigenschaften(MapColor.COLOR_BROWN, SoundType.WOOD).noOcclusion(), true));
    public static final RegistryObject<Block> REDNERPULT = block("rednerpult",
            () -> new de.niklasmetzger.crownscore.gericht.PultBlock(eigenschaften(MapColor.COLOR_BROWN, SoundType.WOOD).noOcclusion(), false));

    /** Zeitung: Ausgabe (nur aus dem Postfach oder per /zeitung) und Reporter-Kamera. */
    public static final RegistryObject<Item> ZEITUNG = ITEMS.register("zeitung",
            () -> new de.niklasmetzger.crownscore.zeitung.ZeitungItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KAMERA = item("reporterkamera",
            () -> new de.niklasmetzger.crownscore.zeitung.KameraItem(new Item.Properties().stacksTo(1)));

    // Reiter-ID bleibt "warenboerse", damit bestehende Welten und Einstellungen passen
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("warenboerse", () -> CreativeModeTab.builder()
            .title(Component.literal("Crowns Core"))
            .icon(() -> new ItemStack(INVENTAR.get()))
            .displayItems((p, out) -> ALLE.forEach(i -> out.accept(i.get())))
            .build());

    private BoerseRegistry() {}

    static BlockBehaviour.Properties eigenschaften(MapColor farbe, SoundType klang) {
        return BlockBehaviour.Properties.of().mapColor(farbe).strength(2.5f, 6.0f).sound(klang);
    }

    static RegistryObject<Block> block(String name, Supplier<Block> b) {
        RegistryObject<Block> ro = BLOCKS.register(name, b);
        ALLE.add(ITEMS.register(name, () -> new BlockItem(ro.get(), new Item.Properties())));
        return ro;
    }

    static RegistryObject<Item> item(String name, Supplier<Item> i) {
        RegistryObject<Item> ro = ITEMS.register(name, i);
        ALLE.add(ro);
        return ro;
    }

    public static void register(IEventBus bus) {
        if (ModList.get().isLoaded("ae2")) BoerseMe.register();
        if (ModList.get().isLoaded("mekanism")) BoerseQio.register();
        if (ModList.get().isLoaded("create")) BoerseCreate.register();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        TABS.register(bus);
    }
}
