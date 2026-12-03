package com.covalent.ifn.pool;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PoolIp {

    public static boolean sharesPoolAddress(BlockEntity be) {
        return be instanceof PoolConnectorBlockEntity || findPoolController(be) != null;
    }

    public static PoolControllerBlockEntity findPoolController(BlockEntity be) {
        if (be instanceof PoolControllerBlockEntity || be == null || be.getLevel() == null) return null;
        if (be instanceof PoolConnectorBlockEntity connector) {
            return connector.onlineInPool() ? connector.controller() : null;
        }
        if (!(be instanceof appeng.api.networking.IInWorldGridNodeHost host)) return null;
        for (Direction side : Direction.values()) {
            var node = host.getGridNode(side);
            if (node == null) continue;
            var grid = node.getGrid();
            for (var connector : grid.getMachines(PoolConnectorBlockEntity.class)) {
                if (connector.admits(node)) return connector.controller();
            }
        }
        return null;
    }

    public static PoolControllerBlockEntity controllerOf(Level level, PoolConnectorBlockEntity connector) {
        return connector.controller();
    }

    private PoolIp() {
    }
}
