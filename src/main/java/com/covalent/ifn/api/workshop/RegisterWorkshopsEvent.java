package com.covalent.ifn.api.workshop;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.Event;

public final class RegisterWorkshopsEvent extends Event implements net.neoforged.fml.event.IModBusEvent {
    final Map<ResourceLocation,WorkshopType> types = new LinkedHashMap<>();
    final Map<Block,WorkshopType> controllers = new IdentityHashMap<>();
    final Map<Block,WorkshopMaterials.Floor> floors = new IdentityHashMap<>();
    final Map<Block,WorkshopMaterials.Wall> walls = new IdentityHashMap<>();
    final Map<Block,WorkshopMaterials.Fixture> fixtures = new IdentityHashMap<>();
    public void register(WorkshopType type) {
        if (type.controller().getStateDefinition().getPossibleStates().stream().noneMatch(s -> s.hasBlockEntity()))
            throw new IllegalArgumentException("Workshop controller requires a block entity: " + type.id());
        if (types.containsKey(type.id()) || controllers.containsKey(type.controller()))
            throw new IllegalArgumentException("Duplicate workshop ID or controller " + type.id());
        types.put(type.id(),type);
        controllers.put(type.controller(),type);
    }
    public void floor(Block block, WorkshopMaterials.Floor material) {
        check(block); floors.put(block,Objects.requireNonNull(material));
    }
    public void wall(Block block, WorkshopMaterials.Wall material) {
        check(block); walls.put(block,Objects.requireNonNull(material));
    }
    public void fixture(Block block, WorkshopMaterials.Fixture material) {
        check(block);
        if (block.defaultBlockState().isAir())
            throw new IllegalArgumentException("An empty ceiling position cannot be a fixture");
        fixtures.put(block,Objects.requireNonNull(material));
    }
    private void check(Block block) {
        Objects.requireNonNull(block);
        if (block instanceof WorkshopFloorBlock || block instanceof WorkshopWallBlock
                || floors.containsKey(block) || walls.containsKey(block) || fixtures.containsKey(block))
            throw new IllegalArgumentException("Duplicate workshop material " + block);
    }
}
