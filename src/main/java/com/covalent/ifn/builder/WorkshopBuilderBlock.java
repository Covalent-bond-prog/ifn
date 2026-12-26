package com.covalent.ifn.builder;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class WorkshopBuilderBlock extends AEBaseEntityBlock<WorkshopBuilder> {
    public WorkshopBuilderBlock() { super(Properties.of().strength(4, 12).sound(SoundType.METAL)); }
    @Override public IOrientationStrategy getOrientationStrategy() { return OrientationStrategies.horizontalFacing(); }
    public void bind() {
        setBlockEntity(WorkshopBuilder.class, IfnBlockEntities.WORKSHOP_BUILDER.get(), null,
                (level, pos, state, builder) -> builder.tick());
    }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
                                              boolean moving) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WorkshopBuilder builder) builder.refreshPort();
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                         BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof WorkshopBuilder builder)
            builder.interact(serverPlayer, player.isShiftKeyDown());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
