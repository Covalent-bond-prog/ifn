package com.covalent.ifn.factory;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public class FactoryCoverBlock extends FactoryPartBlock {
    public static final IntegerProperty COVER_TILE = IntegerProperty.create("cover_tile", 0, 8);

    public FactoryCoverBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(COVER_TILE, 0)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(COVER_TILE, BlockStateProperties.HORIZONTAL_FACING);
    }
}
