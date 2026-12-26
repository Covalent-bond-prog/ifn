package com.covalent.ifn.display;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

record DisplayLayout(BlockPos topLeft, int width, int height, int panels) {
    private static final int MAX_PANELS = 1024;
    static final DisplayLayout EMPTY = new DisplayLayout(BlockPos.ZERO, 0, 0, 0);

    boolean rectangular() {
        return panels > 0 && width * height == panels;
    }

    static DisplayLayout scan(DisplayHub hub) {
        var level = hub.getLevel();
        var origin = hub.getBlockPos();
        var front = hub.facing();
        var right = front.getCounterClockWise();
        var sides = new Direction[] {right, right.getOpposite(), Direction.UP, Direction.DOWN};
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        var panels = new ArrayList<DisplayPanel>();
        int left = Integer.MAX_VALUE, last = Integer.MIN_VALUE;
        int top = Integer.MIN_VALUE, bottom = Integer.MAX_VALUE;
        queue.add(origin);
        seen.add(origin);
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            for (var side : sides) {
                var next = pos.relative(side);
                if (seen.contains(next) || !level.isLoaded(next)) continue;
                var block = level.getBlockState(next).getBlock();
                if (block instanceof DisplayHubBlock) {
                    if (!pos.equals(origin) && next.compareTo(origin) < 0
                            && level.getBlockEntity(next) instanceof DisplayHub other && other.facing() == front)
                        return EMPTY;
                    continue;
                }
                seen.add(next);
                if (!(block instanceof DisplayPanelBlock) || !(level.getBlockEntity(next) instanceof DisplayPanel panel)
                        || panel.getFront() != front || panel.isRemoved()) continue;
                if (panels.size() == MAX_PANELS) return EMPTY;
                panels.add(panel);
                queue.addLast(next);
                int x = (next.getX() - origin.getX()) * right.getStepX()
                        + (next.getZ() - origin.getZ()) * right.getStepZ();
                left = Math.min(left, x);
                last = Math.max(last, x);
                top = Math.max(top, next.getY());
                bottom = Math.min(bottom, next.getY());
            }
        }
        if (panels.isEmpty()) return EMPTY;
        for (var panel : panels) panel.attach(hub);
        var corner = origin.relative(right, left).atY(top);
        return new DisplayLayout(corner, last - left + 1, top - bottom + 1, panels.size());
    }
}
