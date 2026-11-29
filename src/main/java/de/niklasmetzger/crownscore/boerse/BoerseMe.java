package de.niklasmetzger.crownscore.boerse;

import de.niklasmetzger.crownscore.boerse.me.MeAnschlussBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.RegistryObject;

/** Registrierung des ME-Boersenanschlusses. Wird nur geladen, wenn AE2 da ist. */
public final class BoerseMe {
    public static RegistryObject<Block> BLOCK;
    public static RegistryObject<BlockEntityType<MeAnschlussBlockEntity>> BE;

    private BoerseMe() {}

    @SuppressWarnings("ConstantConditions")
    static void register() {
        BLOCK = BoerseRegistry.block("boersenanschluss_me", () -> new AnschlussBlock(BoerseRegistry.eigenschaften(MapColor.COLOR_GRAY, SoundType.METAL),
                MeAnschlussBlockEntity::new, "Haengt am ME-Netz (Kabel), handelt mit dem ganzen Netzspeicher"));
        BE = BoerseRegistry.BLOCK_ENTITIES.register("boersenanschluss_me",
                () -> BlockEntityType.Builder.of(MeAnschlussBlockEntity::new, BLOCK.get()).build(null));
    }
}
