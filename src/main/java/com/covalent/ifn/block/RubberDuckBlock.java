package com.covalent.ifn.block;

import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.registry.IfnSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class RubberDuckBlock extends Block {
    private static final VoxelShape NORTH_SOUTH = box(3, 0, 1, 13, 12, 15);
    private static final VoxelShape EAST_WEST = box(1, 0, 3, 15, 12, 13);

    public RubberDuckBlock() {
        super(Properties.of().strength(0.35F).sound(SoundType.WOOL).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            String line;
            if (stack.is(IfnItems.STRANGE_ASSEMBLY.get())) {
                line = "works_here";
            } else if (stack.is(Items.BREAD)) {
                line = "bread";
            } else {
                line = Integer.toString(level.random.nextInt(7));
            }
            level.playSound(null, pos, IfnSounds.QUACK.get(), SoundSource.BLOCKS, 0.65F,
                    0.95F + level.random.nextFloat() * 0.12F);
            player.sendSystemMessage(Component.translatable("chat.ifn.duck.says", Component.translatable("chat.ifn.duck." + line)));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
