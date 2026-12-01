package de.niklasmetzger.crownscore.zeitung;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.List;

/** Reporter-Kamera: Rechtsklick macht ein Foto ohne Bedienelemente, danach Bildunterschrift eingeben und einreichen. */
public class KameraItem extends Item {
    public KameraItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> de.niklasmetzger.crownscore.client.ClientZeitung::kamera);
        }
        player.getCooldowns().addCooldown(this, 60);
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, Level level, List<Component> l, TooltipFlag flag) {
        l.add(Component.literal("Rechtsklick: Foto für die Zeitung").withStyle(ChatFormatting.GRAY));
        l.add(Component.literal("Gute Bilder erscheinen in der nächsten Ausgabe").withStyle(ChatFormatting.DARK_GRAY));
    }
}
