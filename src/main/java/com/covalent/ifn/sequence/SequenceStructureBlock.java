package com.covalent.ifn.sequence;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class SequenceStructureBlock extends SequenceBlock {
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    public SequenceStructureBlock(Kind kind) {
        super(kind);
        BlockState state = defaultBlockState().setValue(FORMED, false);
        for (var side : Direction.values()) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FORMED);
        for (var side : Direction.values()) {
            builder.add(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
        }
    }
}
