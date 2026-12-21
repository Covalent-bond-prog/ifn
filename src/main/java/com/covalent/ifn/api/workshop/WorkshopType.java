package com.covalent.ifn.api.workshop;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.covalent.ifn.api.workshop.WorkshopMaterials.*;

public record WorkshopType(ResourceLocation id, Block controller, List<Wall> walls, Set<Floor> floors,
        Wall ceiling, Placement placement, int maxControllers, Size min, Size max,
        Set<ResourceLocation> requires, ResourceLocation inside, boolean allowsChildren,
        Predicate<BlockEntity> device, BiPredicate<Level,WorkshopRoom> validator) {
    public enum Placement { WALL, FLOOR_OR_WALL, ANY }
    public record Size(int width,int depth,int height) {
        public Size { if (width < 1 || depth < 1 || height < 1) throw new IllegalArgumentException("Invalid interior size"); }
    }
    public WorkshopType {
        Objects.requireNonNull(id); Objects.requireNonNull(controller); Objects.requireNonNull(placement);
        Objects.requireNonNull(device); Objects.requireNonNull(validator);
        walls = List.copyOf(walls); floors = Set.copyOf(floors); requires = Set.copyOf(requires);
        if (walls.isEmpty() || floors.isEmpty() || maxControllers < 1 || min.width > max.width || min.depth > max.depth
                || min.height > max.height || requires.contains(id) || id.equals(inside))
            throw new IllegalArgumentException("Invalid workshop " + id);
    }
    public static Builder builder(ResourceLocation id, Block controller, Wall... insideToOutside) {
        return new Builder(id,controller,List.of(insideToOutside));
    }
    public static final class Builder {
        private final ResourceLocation id;
        private final Block controller;
        private final List<Wall> walls;
        private Set<Floor> floors = Set.of(WorkshopMaterials.STANDARD);
        private Wall ceiling;
        private Placement placement = Placement.WALL;
        private int limit = 1;
        private Size min = new Size(1,1,2), max = new Size(96,96,16);
        private final Set<ResourceLocation> requires = new LinkedHashSet<>();
        private ResourceLocation inside;
        private boolean children;
        private Predicate<BlockEntity> device = be -> false;
        private BiPredicate<Level,WorkshopRoom> validator = (level,room) -> true;
        private Builder(ResourceLocation id,Block controller,List<Wall> walls) { this.id=id; this.controller=controller; this.walls=walls; }
        public Builder floors(Floor... values) { floors=Set.of(values); return this; }
        public Builder ceiling(Wall value) { ceiling=Objects.requireNonNull(value); return this; }
        public Builder placement(Placement value) { placement=value; return this; }
        public Builder controllers(int value) { limit=value; return this; }
        public Builder minimum(int x,int z,int y) { min=new Size(x,z,y); return this; }
        public Builder maximum(int x,int z,int y) { max=new Size(x,z,y); return this; }
        public Builder requires(ResourceLocation... ids) { requires.addAll(List.of(ids)); return this; }
        public Builder inside(ResourceLocation parent) { inside=Objects.requireNonNull(parent); return this; }
        public Builder allowChildren() { children=true; return this; }
        public Builder devices(Predicate<BlockEntity> test) { device=test; return this; }
        public Builder validate(BiPredicate<Level,WorkshopRoom> test) { validator=validator.and(test); return this; }
        public WorkshopType build() { return new WorkshopType(id,controller,walls,floors,ceiling,placement,limit,min,max,
                requires,inside,children,device,validator); }
    }
}
