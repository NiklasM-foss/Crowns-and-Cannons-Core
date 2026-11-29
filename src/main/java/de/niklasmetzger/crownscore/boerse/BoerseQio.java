package de.niklasmetzger.crownscore.boerse;

import de.niklasmetzger.crownscore.boerse.qio.QioAnschlussBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.RegistryObject;

/** Registrierung des QIO-Boersenanschlusses. Wird nur geladen, wenn Mekanism da ist. */
public final class BoerseQio {
    public static RegistryObject<Block> BLOCK;
    public static RegistryObject<BlockEntityType<QioAnschlussBlockEntity>> BE;

    private BoerseQio() {}

    @SuppressWarnings("ConstantConditions")
    static void register() {
        BLOCK = BoerseRegistry.block("boersenanschluss_qio", () -> new AnschlussBlock(BoerseRegistry.eigenschaften(MapColor.COLOR_CYAN, SoundType.METAL),
                QioAnschlussBlockEntity::new, "Neben einen QIO-Block setzen (Dashboard, Drive Array ...), handelt mit der ganzen QIO-Frequenz"));
        BE = BoerseRegistry.BLOCK_ENTITIES.register("boersenanschluss_qio",
                () -> BlockEntityType.Builder.of(QioAnschlussBlockEntity::new, BLOCK.get()).build(null));
    }
}
