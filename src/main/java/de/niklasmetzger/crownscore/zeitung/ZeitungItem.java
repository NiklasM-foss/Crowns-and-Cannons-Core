package de.niklasmetzger.crownscore.zeitung;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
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

/** Eine Ausgabe der Zeitung. Rechtsklick liest sie (Inhalt und Fotos kommen vom Server). */
public class ZeitungItem extends Item {
    public ZeitungItem(Properties p) {
        super(p);
    }

    public static int nr(ItemStack s) {
        CompoundTag t = s.getTag();
        return t == null ? 0 : t.getInt("nr");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide) {
            int nr = nr(s);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> de.niklasmetzger.crownscore.client.ClientZeitung.lesen(nr));
        }
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack s) {
        CompoundTag t = s.getTag();
        if (t != null && t.contains("nr")) return Component.literal(t.getString("name") + " Nr. " + t.getInt("nr"));
        return super.getName(s);
    }

    @Override
    public void appendHoverText(ItemStack s, Level level, List<Component> l, TooltipFlag flag) {
        CompoundTag t = s.getTag();
        if (t == null || !t.contains("nr")) {
            l.add(Component.literal("Leeres Exemplar").withStyle(ChatFormatting.GRAY));
            return;
        }
        l.add(Component.literal(t.getString("datum")).withStyle(ChatFormatting.GRAY));
        l.add(Component.literal(t.getString("schlagzeile")).withStyle(ChatFormatting.WHITE));
        l.add(Component.literal("Rechtsklick zum Lesen").withStyle(ChatFormatting.DARK_GRAY));
    }
}
