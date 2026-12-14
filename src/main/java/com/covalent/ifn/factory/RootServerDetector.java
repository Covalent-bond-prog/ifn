package com.covalent.ifn.factory;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class RootServerDetector {

    public static boolean isRootServer(IGrid grid) {
        return findRoot(grid) != null;
    }

    public static RootControllerUnitBlockEntity findRoot(IGrid grid) {
        if (grid == null) return null;
        RootControllerUnitBlockEntity regular = null;
        for (IGridNode node : grid.getMachineNodes(RootControllerUnitBlockEntity.class)) {
            if (node.getOwner() instanceof RootControllerUnitBlockEntity root) {
                if (root.hasController()) return root;
                if (!root.overloaded() && regular == null) regular = root;
            }
        }
        return regular;
    }

    public static boolean isRootServerAround(Level level, BlockPos pos) {
        return findRootAround(level, pos) != null;
    }

    public static RootControllerUnitBlockEntity findRootAround(Level level, BlockPos pos) {
        BlockEntity self = level.getBlockEntity(pos);
        if (self instanceof IInWorldGridNodeHost host) {
            for (Direction direction : Direction.values()) {
                IGridNode node = host.getGridNode(direction);
                if (node != null && node.getGrid() != null) {
                    RootControllerUnitBlockEntity root = findRoot(node.getGrid());
                    if (root != null) {
                        return root;
                    }
                }
            }
        }
        for (Direction direction : Direction.values()) {
            if (level.getBlockEntity(pos.relative(direction)) instanceof IInWorldGridNodeHost host) {
                IGridNode node = host.getGridNode(direction.getOpposite());
                if (node != null && node.getGrid() != null) {
                    RootControllerUnitBlockEntity root = findRoot(node.getGrid());
                    if (root != null) {
                        return root;
                    }
                }
            }
        }
        return null;
    }

    private RootServerDetector() {
    }
}
