package com.covalent.ifn.api.workshop;

import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.block.FactoryFloorBlock;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModLoader;

public final class WorkshopRegistry {
    public static final ResourceLocation EQUIPMENT = ResourceLocation.parse("ifn:equipment");
    public static final ResourceLocation NETWORK = ResourceLocation.parse("ifn:network_room");
    public static final ResourceLocation CRAFTING = ResourceLocation.parse("ifn:crafting_workshop");
    public static final ResourceLocation SIMULATION = ResourceLocation.parse("ifn:simulated_crafting");
    public static final ResourceLocation PROCESSING = ResourceLocation.parse("ifn:simulated_processing");
    public static final ResourceLocation LIGHTNING_PROCESSING = ResourceLocation.parse("ifn:lightning_processing");
    public static final ResourceLocation PETROCHEMICAL = ResourceLocation.parse("ifn:petrochemical");
    public static final ResourceLocation PANDORA = ResourceLocation.parse("ifn:pandora");
    private static volatile WorkshopRegistry active = new WorkshopRegistry(new RegisterWorkshopsEvent());
    private final Map<ResourceLocation,WorkshopType> types;
    private final Map<Block,WorkshopType> controllers;
    private final Map<Block,WorkshopMaterials.Wall> walls;
    private final Map<Block,WorkshopMaterials.Floor> floors;
    private final Map<Block,WorkshopMaterials.Fixture> fixtures;
    private WorkshopRegistry(RegisterWorkshopsEvent event) {
        types=Map.copyOf(event.types); controllers=Map.copyOf(event.controllers);
        walls=Map.copyOf(event.walls); floors=Map.copyOf(event.floors);
        fixtures=Map.copyOf(event.fixtures);
    }
    public static synchronized void initialize(RegisterWorkshopsEvent event) {
        if (!active.types.isEmpty()) throw new IllegalStateException("Workshops already registered");
        ModLoader.postEvent(event);
        active = new WorkshopRegistry(event);
    }
    public static Map<ResourceLocation,WorkshopType> types() { return active.types; }
    public static WorkshopType controller(Block block) { return active.controllers.get(block); }
    public static WorkshopMaterials.Wall wall(Block block) {
        return block instanceof WorkshopWallBlock w ? w.material() : active.walls.get(block);
    }
    public static WorkshopMaterials.Floor floor(Block block) {
        return block instanceof WorkshopFloorBlock f ? f.material() : active.floors.get(block);
    }
    public static WorkshopMaterials.Fixture fixture(Block block) { return active.fixtures.get(block); }
    public static boolean factoryFloor(Block block) { return block instanceof FactoryFloorBlock || floor(block)!=null; }
    public static Optional<WorkshopRoom> at(Level level, BlockPos panelPos, BlockPos controller) {
        if (panelPos == null || !level.isLoaded(panelPos) || !level.isLoaded(controller)
                || !(level.getBlockEntity(panelPos) instanceof FactoryControllerPanelBlockEntity panel)
                || !panel.master() || panel.shape()==null) return Optional.empty();
        var room = panel.shape().layout().at(controller);
        return room != null && room.loaded(level) && controller(level.getBlockState(controller).getBlock())==room.type()
                ? Optional.of(room) : Optional.empty();
    }
}
