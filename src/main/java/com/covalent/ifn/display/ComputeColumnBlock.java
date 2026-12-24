package com.covalent.ifn.display;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

public final class ComputeColumnBlock extends Block {
    public ComputeColumnBlock() {
        super(Properties.of().strength(4, 12).sound(SoundType.METAL).lightLevel(s -> 8));
        registerDefaultState(defaultBlockState().setValue(UP,false).setValue(DOWN,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(UP,DOWN);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var p = context.getClickedPos();
        return defaultBlockState().setValue(UP,context.getLevel().getBlockState(p.above()).is(this))
                .setValue(DOWN,context.getLevel().getBlockState(p.below()).is(this));
    }
    @Override public BlockState updateShape(BlockState state, Direction d, BlockState neighbor,
                                             LevelAccessor level, BlockPos pos, BlockPos other) {
        if (d.getAxis() != Direction.Axis.Y) return state;
        return state.setValue(d == Direction.UP ? UP : DOWN, neighbor.is(this));
    }
}
