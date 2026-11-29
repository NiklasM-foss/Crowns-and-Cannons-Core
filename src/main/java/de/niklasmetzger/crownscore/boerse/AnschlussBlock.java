package de.niklasmetzger.crownscore.boerse;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.function.BiFunction;

/** Block eines Boersen-Anschlusses. Rechtsklick oeffnet die Warenboerse, abbauen darf nur der Besitzer oder ein Admin. */
public class AnschlussBlock extends BaseEntityBlock {
    private final BiFunction<BlockPos, BlockState, BlockEntity> fabrik;
    private final String hinweis;

    public AnschlussBlock(Properties p, BiFunction<BlockPos, BlockState, BlockEntity> fabrik, String hinweis) {
        super(p);
        this.fabrik = fabrik;
        this.hinweis = hinweis;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return fabrik.apply(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (!level.isClientSide && by instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof AnschlussBlockEntity be) {
            be.besitzer = p.getUUID();
            be.besitzerName = p.getGameProfile().getName();
            be.setChanged();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof AnschlussBlockEntity be) BoerseService.oeffnen(p, be);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AnschlussBlockEntity be && be.besitzer != null
                && !be.besitzer.equals(player.getUUID()) && !(player instanceof ServerPlayer sp && de.niklasmetzger.crownscore.util.Perms.isAdmin(sp))) {
            player.displayClientMessage(Component.literal("Dieser Anschluss gehoert " + be.besitzerName + ".").withStyle(ChatFormatting.RED), true);
            return false;
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    /** Laesst sich selbst fallen (ohne Beute-Tabelle, die bei fehlender Mod einen Ladefehler gaebe). */
    @Override
    @SuppressWarnings("deprecation")
    public List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        return List.of(new ItemStack(this));
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(hinweis).withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("Rechtsklick: Warenboerse").withStyle(ChatFormatting.DARK_GRAY));
    }
}
