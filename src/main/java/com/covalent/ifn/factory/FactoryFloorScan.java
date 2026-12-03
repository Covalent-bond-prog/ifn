package com.covalent.ifn.factory;

import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

public final class FactoryFloorScan {
    public static final int MAX_SIDE = 32;
    private static final int MAX_CELLS = MAX_SIDE * MAX_SIDE + 1;

    public record Result(boolean ok, int side, BlockPos min, String problem) {
    }

    public static Result scan(Level level, BlockPos start) {
        if (level.getBlockState(start).getBlock() != IfnBlocks.FACTORY_FLOOR.get()) {
            return new Result(false, 0, null, "not a factory floor block");
        }

        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);

        int minX = start.getX();
        int maxX = start.getX();
        int minZ = start.getZ();
        int maxZ = start.getZ();

        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());

            if (seen.size() > MAX_CELLS) {
                return new Result(false, 0, null, "too large (limit " + MAX_SIDE + "x" + MAX_SIDE + ")");
            }

            for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos next = p.relative(direction);
                if (seen.contains(next)) {
                    continue;
                }
                if (level.getBlockState(next).getBlock() == IfnBlocks.FACTORY_FLOOR.get()) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }

        int dx = maxX - minX + 1;
        int dz = maxZ - minZ + 1;
        if (dx != dz) {
            return new Result(false, 0, null, "not square (" + dx + "x" + dz + ")");
        }
        if ((long) dx * dz != seen.size()) {
            return new Result(false, 0, null,
                    "not a solid square (" + seen.size() + " blocks in " + dx + "x" + dz + " box)");
        }
        if (dx > MAX_SIDE) {
            return new Result(false, 0, null, "too large (" + dx + "x" + dz + ", limit " + MAX_SIDE + ")");
        }
        return new Result(true, dx, new BlockPos(minX, start.getY(), minZ), "");
    }

    private FactoryFloorScan() {
    }
}
