package com.covalent.ifn.api.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface NetworkTransmitter {
    boolean connects(BlockState state, Direction side);
    default boolean enabled(Level level, BlockPos pos, BlockState state) { return true; }
}
