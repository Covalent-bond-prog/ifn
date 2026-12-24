package com.covalent.ifn.workshop;

import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class DoorMotion extends BlockEntity {
    private static final int DURATION = 9;
    private long start;
    private float from, to;

    public DoorMotion(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.WORKSHOP_DOOR.get(), pos, state);
        from = to = state.getValue(DoorBlock.OPEN) ? 1 : 0;
    }

    @Override public void setBlockState(BlockState state) {
        super.setBlockState(state);
        if (level == null || !level.isClientSide || !state.hasProperty(DoorBlock.OPEN)) return;
        float target = state.getValue(DoorBlock.OPEN) ? 1 : 0;
        if (target == to) return;
        long now = level.getGameTime();
        from = progress(now, 0);
        start = now;
        to = target;
    }
    public float progress(long time, float partial) {
        float t = Math.clamp((time - start + partial) / DURATION, 0, 1);
        return from + (to - from) * t * t * (3 - 2 * t);
    }
}
