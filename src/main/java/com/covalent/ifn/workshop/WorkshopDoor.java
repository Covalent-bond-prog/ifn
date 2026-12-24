package com.covalent.ifn.workshop;

import com.covalent.ifn.api.workshop.WorkshopMaterials;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class WorkshopDoor extends DoorBlock implements EntityBlock {
    public WorkshopDoor() {
        super(BlockSetType.COPPER, Properties.of().strength(5, 18).noOcclusion().pushReaction(
                net.minecraft.world.level.material.PushReaction.DESTROY));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new DoorMotion(pos, state) : null;
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

    public boolean accepts(WorkshopMaterials.Wall material) {
        if (this == IfnBlocks.GLASS_DOOR.get()) return true;
        if (this == IfnBlocks.SHIELDED_DOOR.get()) return material.equals(WorkshopMaterials.SHIELDED);
        return material.equals(WorkshopMaterials.PRESSURE) || material.equals(WorkshopMaterials.SEALED_PRESSURE)
                || material.equals(WorkshopMaterials.CLEANROOM);
    }

    private BlockPos partner(Level level, BlockPos pos, BlockState state) {
        var facing = state.getValue(FACING);
        var hinge = state.getValue(HINGE);
        var other = pos.relative(hinge == DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
        if (!level.isLoaded(other)) return null;
        var next = level.getBlockState(other);
        return next.is(this) && next.getValue(FACING) == facing && next.getValue(HALF) == state.getValue(HALF)
                && next.getValue(HINGE) != hinge ? other : null;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var other = partner(level, pos, state);
        var result = super.useWithoutItem(state, level, pos, player, hit);
        if (other != null) level.setBlock(other, level.getBlockState(other).setValue(OPEN, !state.getValue(OPEN)), 10);
        return result;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        syncPower(level, pos);
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        syncPower(level, state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below());
    }

    private void syncPower(Level level, BlockPos base) {
        if (level.isClientSide) return;
        var lower = level.getBlockState(base);
        if (!lower.is(this) || lower.getValue(HALF) != DoubleBlockHalf.LOWER || !level.getBlockState(base.above()).is(this)) return;
        var other = partner(level, base, lower);
        boolean signal = level.hasNeighborSignal(base) || level.hasNeighborSignal(base.above())
                || other != null && (level.hasNeighborSignal(other) || level.hasNeighborSignal(other.above()));
        if (signal == lower.getValue(POWERED) && (other == null || signal == level.getBlockState(other).getValue(POWERED))) return;
        setOpen(null, level, lower, base, signal);
        level.setBlock(base, lower.setValue(POWERED, signal).setValue(OPEN, signal), UPDATE_CLIENTS);
        if (other != null) level.setBlock(other, level.getBlockState(other).setValue(POWERED, signal).setValue(OPEN, signal), UPDATE_CLIENTS);
    }

    private static final VoxelShape[] FOLDED = {
        box(0,0,7,3,16,16), box(13,0,7,16,16,16),
        box(0,0,0,9,16,3), box(0,0,13,9,16,16),
        box(13,0,0,16,16,9), box(0,0,0,3,16,9),
        box(7,0,13,16,16,16), box(7,0,0,16,16,3)
    };
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!state.getValue(OPEN)) return super.getShape(state, level, pos, context);
        int index = switch (state.getValue(FACING)) {
            case NORTH -> 0;
            case EAST -> 2;
            case SOUTH -> 4;
            default -> 6;
        };
        return FOLDED[index + (state.getValue(HINGE) == DoorHingeSide.RIGHT ? 1 : 0)];
    }
}
