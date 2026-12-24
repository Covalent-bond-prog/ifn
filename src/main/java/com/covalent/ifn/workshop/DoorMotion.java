package com.covalent.ifn.workshop;

import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class DoorMotion extends BlockEntity {
    private static final int DURATION = 9;
    private long start;
    private long closeAt;
    private static final int CLEAR_TICKS = 12;
    private float from, to;

    public DoorMotion(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.WORKSHOP_DOOR.get(), pos, state);
        from = to = state.getValue(DoorBlock.OPEN) ? 1 : 0;
    }

    boolean passage(ServerLevel server) {
        long next = server.getGameTime() + CLEAR_TICKS;
        if (closeAt == next) return false;
        if (closeAt == 0) {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), CLEAR_TICKS);
            setChanged();
        }
        closeAt = next;
        return true;
    }

    boolean readyToClose(ServerLevel server) {
        if (closeAt == 0) return false;
        long wait = closeAt - server.getGameTime();
        if (wait <= 0) return true;
        server.scheduleTick(worldPosition, getBlockState().getBlock(), (int)Math.min(wait, CLEAR_TICKS));
        return false;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (closeAt != 0) tag.putLong("closeAt", closeAt);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        closeAt = tag.getLong("closeAt");
    }

    @Override public void setBlockState(BlockState state) {
        super.setBlockState(state);
        if (!state.hasProperty(DoorBlock.OPEN)) return;
        if (!state.getValue(DoorBlock.OPEN) || state.getValue(DoorBlock.POWERED)) closeAt = 0;
        if (level == null || !level.isClientSide) return;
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
