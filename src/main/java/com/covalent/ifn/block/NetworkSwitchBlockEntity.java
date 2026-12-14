package com.covalent.ifn.block;

import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class NetworkSwitchBlockEntity extends NetworkRouterBlockEntity {
    public NetworkSwitchBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.NETWORK_SWITCH.get(), pos, state);
    }

    @Override public int capacity() { return 128; }
    @Override public String authorityName() { return "switch"; }
    @Override public int subnet() { return 0; }
    @Override public int subnetRaw() { return 0; }
}
