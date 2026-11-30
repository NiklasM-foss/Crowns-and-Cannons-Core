package de.niklasmetzger.crownscore.gericht;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Richterpult (Rechtsklick: Oberflaeche des Gerichts fuer Richter) und Rednerpult (Rechtsklick: zu Wort melden,
 * schleichen + Rechtsklick: Meldung zurueckziehen oder das Wort abgeben).
 */
public class PultBlock extends HorizontalDirectionalBlock {
    private static final VoxelShape RICHTER = Block.box(0, 0, 0, 16, 15, 16);
    private static final VoxelShape REDNER = Block.box(3, 0, 3, 13, 15, 13);
    private final boolean richter;

    public PultBlock(Properties p, boolean richter) {
        super(p);
        this.richter = richter;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        // Die Vorderseite zeigt zum Spieler, der Richter steht dahinter
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return richter ? RICHTER : REDNER;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer p) {
            if (richter) GerichtService.pult(p);
            else de.niklasmetzger.crownscore.util.Msg.player(p, p.isShiftKeyDown() ? GerichtService.zurueckziehen(p) : GerichtService.melden(p));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(richter ? "Richter: Verhandlung leiten und das Wort vergeben (Discord-Bühne)"
                : "Rechtsklick: zu Wort melden, Schleichen + Rechtsklick: zurückziehen").withStyle(ChatFormatting.GRAY));
    }
}
