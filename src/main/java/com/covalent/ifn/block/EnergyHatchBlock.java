package com.covalent.ifn.block;

import com.covalent.ifn.factory.FactoryPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;

public class EnergyHatchBlock extends FactoryPartBlock implements EntityBlock {

    private final int limit;
    private final boolean input;

    public EnergyHatchBlock(int limit, boolean input, Properties properties) {
        super(properties);
        this.limit = limit;
        this.input = input;
        registerDefaultState(defaultBlockState().setValue(SERVICE_FRONT, net.minecraft.core.Direction.NORTH));
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(SERVICE_FRONT, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<
            net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SERVICE_FRONT);
    }

    public int limit() {
        return limit;
    }

    public boolean input() {
        return input;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnergyHatchBlockEntity(pos, state);
    }

    public static Properties hatchProperties() {
        return Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL);
    }
}
