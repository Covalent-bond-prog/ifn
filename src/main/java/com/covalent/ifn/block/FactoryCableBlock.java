package com.covalent.ifn.block;

import appeng.api.networking.IInWorldGridNodeHost;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.factory.FactoryPartBlock;
import com.covalent.ifn.factory.IFactoryDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class FactoryCableBlock extends AEBaseEntityBlock<FactoryCableBlockEntity> {

    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty UP = BooleanProperty.create("up");
    public static final BooleanProperty DOWN = BooleanProperty.create("down");

    public FactoryCableBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            state = state.setValue(property(direction), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FactoryCableBlockEntity(pos, state);
    }

    public static BooleanProperty property(Direction direction) {
        return switch (direction) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    public static boolean connected(BlockState state, Direction direction) {
        return state.getValue(property(direction));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return refresh(context.getLevel(), context.getClickedPos(), defaultBlockState());
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        BlockState refreshed = refresh(level, pos, state);
        if (refreshed != state) {
            level.setBlock(pos, refreshed, 3);
        }
        if (level.getBlockEntity(pos) instanceof FactoryCableBlockEntity cable) {
            cable.refreshExposure();
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                BlockPos neighborPos, boolean movedByPiston) {
        BlockState refreshed = refresh(level, pos, state);
        if (refreshed != state) {
            level.setBlock(pos, refreshed, 3);
        }
        if (level.getBlockEntity(pos) instanceof FactoryCableBlockEntity cable) {
            cable.refreshExposure();
        }
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                  LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(property(direction), canConnect(level, pos, direction));
    }

    private static BlockState refresh(LevelAccessor level, BlockPos pos, BlockState state) {
        BlockState result = state;
        for (Direction direction : Direction.values()) {
            result = result.setValue(property(direction), canConnect(level, pos, direction));
        }
        return result;
    }

    private static boolean canConnect(LevelAccessor level, BlockPos pos, Direction direction) {
        BlockPos neighborPos = pos.relative(direction);
        BlockState neighbor = level.getBlockState(neighborPos);
        if (!com.covalent.ifn.display.DisplayHubBlock.acceptsCable(neighbor, direction.getOpposite())) return false;
        if (neighbor.getBlock() instanceof FactoryCableBlock) {
            return true;
        }
        if (com.covalent.ifn.api.network.NetworkRegistry.registered(neighbor.getBlock()))
            return com.covalent.ifn.api.network.NetworkRegistry.accepts(neighbor, direction.getOpposite());

        if (neighbor.hasProperty(FactoryPartBlock.FORMED)) return true;

        if (FactoryCableBlockEntity.isForbiddenNeighbor(neighbor)) {
            return false;
        }
        if (neighbor.getBlock() instanceof FactoryPartBlock) {
            return true;
        }

        if (com.covalent.ifn.api.workshop.WorkshopRegistry.factoryFloor(neighbor.getBlock())) {
            return true;
        }

        if (level.getBlockEntity(neighborPos) instanceof IInWorldGridNodeHost) {
            return true;
        }

        if (level.getBlockEntity(neighborPos) instanceof appeng.me.helpers.IGridConnectedBlockEntity) {
            return true;
        }
        return level.getBlockEntity(neighborPos) instanceof IFactoryDevice
                || level instanceof Level world && hasResourcePort(world, neighborPos, direction.getOpposite());
    }

    public static boolean hasResourcePort(Level world, BlockPos pos, Direction side) {
        return world.getBlockEntity(pos) instanceof com.covalent.ifn.api.workshop.IndustrialDevice
                || com.covalent.ifn.loom.MpmRegistry.current().device(world.getBlockState(pos).getBlock())
                || world.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, side) != null
                || world.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pos, side) != null
                || world.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, pos, side) != null;
    }

    private static final VoxelShape[] SHAPES = buildShapes();

    private static VoxelShape[] buildShapes() {
        VoxelShape[] shapes = new VoxelShape[64];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = Block.box(3, 3, 3, 13, 13, 13);
            for (Direction side : Direction.values()) {
                if ((mask & (1 << side.ordinal())) == 0) continue;
                boolean straight = mask == ((1 << side.ordinal()) | (1 << side.getOpposite().ordinal()));
                int min = straight ? 3 : 4;
                int max = 16 - min;
                VoxelShape arm = Block.box(side == Direction.WEST ? 0 : min, side == Direction.DOWN ? 0 : min,
                        side == Direction.NORTH ? 0 : min, side == Direction.EAST ? 16 : max,
                        side == Direction.UP ? 16 : max, side == Direction.SOUTH ? 16 : max);
                shape = Shapes.or(shape, arm);
            }
            shapes[mask] = shape.optimize();
        }
        return shapes;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction direction : Direction.values()) {
            if (connected(state, direction)) mask |= 1 << direction.ordinal();
        }
        return SHAPES[mask];
    }
}
