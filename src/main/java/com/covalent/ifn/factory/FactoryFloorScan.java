package com.covalent.ifn.factory;

import com.covalent.ifn.workshop.WorkshopLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

public final class FactoryFloorScan {
    public static final int MAX_SIDE = 96;
    public record Result(boolean ok, int side, BlockPos min, String problem, WorkshopLayout layout) {}
    private static Result invalid(String reason) { return new Result(false, 0, null, reason, WorkshopLayout.EMPTY); }
    public static boolean floor(Level level, BlockPos p) {
        return level.isLoaded(p) && com.covalent.ifn.api.workshop.WorkshopRegistry.factoryFloor(level.getBlockState(p).getBlock());
    }
    public static Result scan(Level level, BlockPos start) {
        if (!floor(level,start)) return invalid("not a factory floor block");
        var p = start.mutable();
        int x = start.getX(), z = start.getZ(), y = start.getY();
        while (floor(level,p.move(Direction.WEST))) if (start.getX() - --x >= MAX_SIDE) return invalid("width > 96");
        p.set(start);
        while (floor(level,p.move(Direction.NORTH))) if (start.getZ() - --z >= MAX_SIDE) return invalid("depth > 96");
        int n = 0;
        while (floor(level,p.set(x+n,y,z))) if (++n > MAX_SIDE) return invalid("width > 96");
        if (x+n <= start.getX() || z+n <= start.getZ()) return invalid("not square");
        for (int i=0; i<n; i++) {
            if (!level.isLoaded(p.set(x+i,y,z-1)) || !level.isLoaded(p.set(x+i,y,z+n))
                    || !level.isLoaded(p.set(x-1,y,z+i)) || !level.isLoaded(p.set(x+n,y,z+i))) return invalid("unloaded perimeter");
            if (floor(level,p.set(x+i,y,z-1)) || floor(level,p.set(x+i,y,z+n))
                    || floor(level,p.set(x-1,y,z+i)) || floor(level,p.set(x+n,y,z+i))) return invalid("not square");
            for (int j=0; j<n; j++) if (!floor(level,p.set(x+i,y,z+j))) return invalid("missing floor at " + p.toShortString());
        }
        var min = new BlockPos(x,y,z);
        var layout = WorkshopLayout.scan(level,min,n);
        if (n > layout.sideLimit()) return invalid(n + "x" + n + " > " + layout.sideLimit() + " (range cards: " + layout.cards() + ")");
        return new Result(true, n, min, "", layout);
    }
    private FactoryFloorScan() {}
}
