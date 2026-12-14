package com.covalent.ifn.block;

import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.client.ClientUi;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public class NetworkRouterBlock extends AEBaseEntityBlock<NetworkRouterBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private final int capacity;

    public NetworkRouterBlock(int capacity) {
        super(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
        this.capacity = capacity;
    }

    public int capacity() {
        return capacity;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    public void bindBlockEntity() {
        setBlockEntity(NetworkRouterBlockEntity.class, IfnBlockEntities.NETWORK_ROUTER.get(), null, null);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard)
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (com.covalent.ifn.Wrench.is(stack)) {
            if (!level.isClientSide && hand == InteractionHand.MAIN_HAND) {
                net.minecraft.core.Direction next = state.getValue(FACING).getClockWise();
                level.setBlockAndUpdate(pos, state.setValue(FACING, next));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.getBlockEntity(pos) instanceof NetworkRouterBlockEntity router) {
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                appeng.menu.MenuOpener.open(com.covalent.ifn.menu.RouterMenu.TYPE, serverPlayer,
                        appeng.menu.locator.MenuLocators.forBlockEntity(router));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
}
