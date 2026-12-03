package com.covalent.ifn.factory;

import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public class FactoryPartBlock extends Block {

    public static final net.minecraft.world.level.block.state.properties.DirectionProperty SERVICE_FRONT =
            net.minecraft.world.level.block.state.properties.DirectionProperty.create("service_front", net.minecraft.core.Direction.Plane.HORIZONTAL);
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    public FactoryPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FORMED);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!level.isClientSide && state.getValue(FORMED)) {
            FactoryMultiblock.dissolveAround(level, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    public static boolean isControllerPart(BlockState state) {
        return state.getBlock() == IfnBlocks.FACTORY_CASING.get()
                || state.getBlock() == IfnBlocks.FACTORY_CONTROLLER_PANEL.get()
                || state.getBlock() == IfnBlocks.FACTORY_DRIVE.get()
                || state.getBlock() == IfnBlocks.MEMORY_SLOT.get()
                || state.getBlock() instanceof com.covalent.ifn.block.EnergyHatchBlock
                || state.getBlock() == IfnBlocks.FACTORY_DHCP.get()
                || state.getBlock() == IfnBlocks.FACTORY_ROUTER_L3.get()
                || state.getBlock() == IfnBlocks.FACTORY_ROUTER_L6.get()
                || state.getBlock() == IfnBlocks.FACTORY_ROUTER_L9.get()
                || state.getBlock() == IfnBlocks.FACTORY_ROUTER_MAX.get();
    }
}
