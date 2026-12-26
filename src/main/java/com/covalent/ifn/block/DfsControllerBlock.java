package com.covalent.ifn.block;

import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.net.DeviceAddress;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

public final class DfsControllerBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final MapCodec<DfsControllerBlock> CODEC = simpleCodec(DfsControllerBlock::new);

    public DfsControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<DfsControllerBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public DfsControllerBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DfsControllerBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DfsControllerBlockEntity node) {
            var bus = FactoryBus.atDevice(level, pos);
            var member = bus == null ? null : bus.memberAt(pos);
            var address = member != null && bus.locallyAddressable(member)
                    ? Component.literal(DeviceAddress.text(member.address()))
                    : Component.translatable("message.ifn.dfs.offline");
            player.displayClientMessage(Component.translatable("message.ifn.dfs.summary",
                    address, node.used(), DfsControllerBlockEntity.CAPACITY, node.fileCount()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
