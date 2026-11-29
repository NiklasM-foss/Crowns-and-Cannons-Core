package de.niklasmetzger.crownscore.boerse;

import de.niklasmetzger.crownscore.boerse.create.CreateAnschlussBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.RegistryObject;

/** Registrierung des Create-Boersenanschlusses. Wird nur geladen, wenn Create da ist. */
public final class BoerseCreate {
    public static RegistryObject<Block> BLOCK;
    public static RegistryObject<BlockEntityType<CreateAnschlussBlockEntity>> BE;

    private BoerseCreate() {}

    @SuppressWarnings("ConstantConditions")
    static void register() {
        BLOCK = BoerseRegistry.block("boersenanschluss_create", () -> new AnschlussBlock(BoerseRegistry.eigenschaften(MapColor.COLOR_ORANGE, SoundType.METAL),
                CreateAnschlussBlockEntity::new, "Neben einen Stock Link setzen, handelt mit den Lagern aller Packager im Netz"));
        BE = BoerseRegistry.BLOCK_ENTITIES.register("boersenanschluss_create",
                () -> BlockEntityType.Builder.of(CreateAnschlussBlockEntity::new, BLOCK.get()).build(null));
    }
}
