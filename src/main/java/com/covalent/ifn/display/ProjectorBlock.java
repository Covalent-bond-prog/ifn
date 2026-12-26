package com.covalent.ifn.display;

import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ProjectorBlock extends Block implements EntityBlock {
    public ProjectorBlock() {
        super(Properties.of().strength(4,12).sound(SoundType.METAL).lightLevel(s -> 12));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Projector(pos, state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != IfnBlockEntities.PROJECTOR.get()) return null;
        return (world,pos,s,be) -> {
            if ((world.getGameTime()+pos.asLong()) % 5 == 0) ((Projector)be).refresh();
        };
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Projector p)
            player.displayClientMessage(Component.translatable("gui.ifn.projector." + p.refresh(), p.item()), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
