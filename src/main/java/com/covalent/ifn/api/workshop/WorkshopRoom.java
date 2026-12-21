package com.covalent.ifn.api.workshop;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public record WorkshopRoom(WorkshopType type, BlockPos min, BlockPos max, List<BlockPos> controllers, List<BlockPos> devices) {
    public WorkshopRoom {
        min = min.immutable(); max = max.immutable();
        controllers = List.copyOf(controllers); devices = List.copyOf(devices);
    }
    public int width() { return max.getX()-min.getX()-1; }
    public int depth() { return max.getZ()-min.getZ()-1; }
    public int height() { return max.getY()-min.getY()+1; }
    public boolean contains(BlockPos p) {
        return p.getX() > min.getX() && p.getX() < max.getX() && p.getZ() > min.getZ()
                && p.getZ() < max.getZ() && p.getY() >= min.getY() && p.getY() <= max.getY();
    }
    public boolean encloses(WorkshopRoom other) {
        int margin = other.type.walls().size()-1;
        return contains(other.min.offset(-margin,0,-margin))
                && contains(other.max.offset(margin,other.type.ceiling()==null ? 0 : 1,margin));
    }
    public boolean loaded(Level level) {
        int margin = type.walls().size()-1;
        for (int x = (min.getX()-margin) >> 4; x <= (max.getX()+margin) >> 4; x++)
            for (int z = (min.getZ()-margin) >> 4; z <= (max.getZ()+margin) >> 4; z++)
                if (!level.hasChunk(x,z)) return false;
        return true;
    }
}
