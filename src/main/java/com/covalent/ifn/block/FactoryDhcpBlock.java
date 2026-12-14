package com.covalent.ifn.block;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.covalent.ifn.Wrench;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.factory.FactoryPartBlock;
import com.covalent.ifn.menu.DhcpMenu;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

public class FactoryDhcpBlock extends AEBaseEntityBlock<DhcpBlockEntity> {

    public static final BlockEntityTicker<DhcpBlockEntity> TICKER =
            (level, pos, state, be) -> be.serverTick(level, pos);

    public FactoryDhcpBlock() {
        super(Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
        registerDefaultState(defaultBlockState().setValue(FactoryPartBlock.SERVICE_FRONT, net.minecraft.core.Direction.NORTH));
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FactoryPartBlock.SERVICE_FRONT, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FactoryPartBlock.FORMED, FactoryPartBlock.SERVICE_FRONT);
    }

    public void bindBlockEntity() {
        setBlockEntity(DhcpBlockEntity.class, IfnBlockEntities.NETWORK_DHCP.get(), null, TICKER);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (Wrench.is(stack) || stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        open(level, pos, player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private void open(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof DhcpBlockEntity dhcp) {
            MenuOpener.open(DhcpMenu.TYPE, serverPlayer, MenuLocators.forBlockEntity(dhcp));
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            FactoryMultiblock.dissolveAround(level, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
