package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.DfsControllerBlockEntity;
import com.covalent.ifn.block.FactoryCableBlockEntity;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.block.NetworkSwitchBlockEntity;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class IfnBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, IfnMod.MODID);

    public static final Supplier<BlockEntityType<FactoryControllerPanelBlockEntity>> FACTORY_CONTROLLER_PANEL =
            BLOCK_ENTITIES.register("factory_controller_panel", () -> BlockEntityType.Builder
                    .of(FactoryControllerPanelBlockEntity::new, IfnBlocks.FACTORY_CONTROLLER_PANEL.get())
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.block.DomainTerminalBlockEntity>> DOMAIN_TERMINAL =
            IfnBlocks.LIGHTNING ? BLOCK_ENTITIES.register("overload_terminal", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.block.DomainTerminalBlockEntity::new, IfnBlocks.DOMAIN_TERMINAL.get()).build(null)) : null;

    public static final Supplier<BlockEntityType<RootControllerUnitBlockEntity>> ROOT_CONTROLLER_UNIT =
            BLOCK_ENTITIES.register("root_controller_unit", () -> BlockEntityType.Builder
                    .of(RootControllerUnitBlockEntity::new, IfnBlocks.LIGHTNING
                            ? new Block[]{IfnBlocks.ROOT_CONTROLLER_UNIT.get(), IfnBlocks.OVERLOAD_ROOT.get()}
                            : new Block[]{IfnBlocks.ROOT_CONTROLLER_UNIT.get()})
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.block.DnsServerBlockEntity>> NETWORK_DNS =
            BLOCK_ENTITIES.register("network_dns", () -> BlockEntityType.Builder.of(com.covalent.ifn.block.DnsServerBlockEntity::new,IfnBlocks.NETWORK_DNS.get()).build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.builder.WorkshopBuilder>> WORKSHOP_BUILDER =
            BLOCK_ENTITIES.register("workshop_builder", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.builder.WorkshopBuilder::new, IfnBlocks.WORKSHOP_BUILDER.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.display.DisplayPanel>> DISPLAY_PANEL =
            BLOCK_ENTITIES.register("display_panel", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.display.DisplayPanel::new, IfnBlocks.DISPLAY_PANEL.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.display.DisplayHub>> DISPLAY_HUB =
            BLOCK_ENTITIES.register("display_hub", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.display.DisplayHub::new, IfnBlocks.DISPLAY_HUB.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.display.Projector>> PROJECTOR =
            BLOCK_ENTITIES.register("projector", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.display.Projector::new, IfnBlocks.PROJECTOR.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.workshop.CollectorBlock.Device>> COLLECTOR =
            BLOCK_ENTITIES.register("data_collector", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.workshop.CollectorBlock.Device::new, IfnBlocks.DATA_COLLECTOR.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.workshop.RackBlockEntity>> RACK =
            BLOCK_ENTITIES.register("rack", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.workshop.RackBlockEntity::new, IfnBlocks.RACK.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.workshop.WorkshopRayLight.Emitter>> WORKSHOP_RAY_LIGHT =
            BLOCK_ENTITIES.register("workshop_ray_light", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.workshop.WorkshopRayLight.Emitter::new, IfnBlocks.WORKSHOP_RAY_LIGHT.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.workshop.DoorMotion>> WORKSHOP_DOOR =
            BLOCK_ENTITIES.register("workshop_door", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.workshop.DoorMotion::new, IfnBlocks.SHIELDED_DOOR.get(),
                    IfnBlocks.GLASS_DOOR.get(), IfnBlocks.SEALED_DOOR.get()).build(null));
    public static final Supplier<BlockEntityType<com.covalent.ifn.workshop.WorkshopController>> WORKSHOP =
            BLOCK_ENTITIES.register("workshop", () -> BlockEntityType.Builder.of(
                    com.covalent.ifn.workshop.WorkshopController::new,
                    IfnBlocks.WORKSHOPS.stream().map(Supplier::get).toArray(Block[]::new)).build(null));

    public static final Supplier<BlockEntityType<DfsControllerBlockEntity>> DFS_CONTROLLER =
            BLOCK_ENTITIES.register("dfs_controller", () -> BlockEntityType.Builder
                    .of(DfsControllerBlockEntity::new, IfnBlocks.DFS_CONTROLLER.get()).build(null));

    public static final Supplier<BlockEntityType<DhcpBlockEntity>> NETWORK_DHCP =
            BLOCK_ENTITIES.register("network_dhcp", () -> BlockEntityType.Builder
                    .of(DhcpBlockEntity::new, IfnBlocks.NETWORK_DHCP.get(), IfnBlocks.FACTORY_DHCP.get())
                    .build(null));

    public static final Supplier<BlockEntityType<NetworkRouterBlockEntity>> NETWORK_ROUTER =
            BLOCK_ENTITIES.register("network_router", () -> BlockEntityType.Builder
                    .of(NetworkRouterBlockEntity::new,
                            java.util.stream.Stream.concat(java.util.stream.Stream.of(IfnBlocks.NETWORK_ROUTER_L3,
                                    IfnBlocks.NETWORK_ROUTER_L6, IfnBlocks.NETWORK_ROUTER_L9, IfnBlocks.NETWORK_ROUTER_MAX),
                                    IfnBlocks.WIRELESS_ROUTERS.values().stream()).map(Supplier::get).toArray(Block[]::new))
                    .build(null));

    public static final Supplier<BlockEntityType<NetworkSwitchBlockEntity>> NETWORK_SWITCH =
            BLOCK_ENTITIES.register("network_switch", () -> BlockEntityType.Builder
                    .of(NetworkSwitchBlockEntity::new, IfnBlocks.NETWORK_SWITCH.get())
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.block.FactoryDriveBlockEntity>> FACTORY_DRIVE =
            BLOCK_ENTITIES.register("factory_drive", () -> BlockEntityType.Builder
                    .of(com.covalent.ifn.block.FactoryDriveBlockEntity::new, IfnBlocks.FACTORY_DRIVE.get())
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.block.MemorySlotBlockEntity>> MEMORY_SLOT =
            BLOCK_ENTITIES.register("memory_slot", () -> BlockEntityType.Builder
                    .of(com.covalent.ifn.block.MemorySlotBlockEntity::new, IfnBlocks.MEMORY_SLOT.get())
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.block.EnergyHatchBlockEntity>> ENERGY_HATCH =
            BLOCK_ENTITIES.register("energy_hatch", () -> BlockEntityType.Builder
                    .of(com.covalent.ifn.block.EnergyHatchBlockEntity::new,
                            IfnBlocks.ENERGY_INPUT_HATCH.get(),
                            IfnBlocks.ENERGY_INPUT_HATCH_L4.get(),
                            IfnBlocks.ENERGY_INPUT_HATCH_L6.get(),
                            IfnBlocks.ENERGY_INPUT_HATCH_L8.get(),
                            IfnBlocks.ENERGY_INPUT_HATCH_L10.get(),
                            IfnBlocks.ENERGY_INPUT_HATCH_MAX.get(),
                            IfnBlocks.ENERGY_OUTPUT_HATCH.get(),
                            IfnBlocks.ENERGY_OUTPUT_HATCH_L4.get(),
                            IfnBlocks.ENERGY_OUTPUT_HATCH_L6.get(),
                            IfnBlocks.ENERGY_OUTPUT_HATCH_L8.get(),
                            IfnBlocks.ENERGY_OUTPUT_HATCH_L10.get(),
                            IfnBlocks.ENERGY_OUTPUT_HATCH_MAX.get())
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.block.FactoryRouterBlockEntity>> FACTORY_ROUTER =
            BLOCK_ENTITIES.register("factory_router", () -> BlockEntityType.Builder
                    .of(com.covalent.ifn.block.FactoryRouterBlockEntity::new,
                            IfnBlocks.FACTORY_ROUTER_L3.get(),
                            IfnBlocks.FACTORY_ROUTER_L6.get(),
                            IfnBlocks.FACTORY_ROUTER_L9.get(),
                            IfnBlocks.FACTORY_ROUTER_MAX.get())
                    .build(null));

    public static final Supplier<BlockEntityType<FactoryCableBlockEntity>> FACTORY_CABLE =
            BLOCK_ENTITIES.register("factory_cable", () -> BlockEntityType.Builder
                    .of(FactoryCableBlockEntity::new,
                            IfnBlocks.FACTORY_CABLES.stream()
                                    .map(Supplier::get)
                                    .toArray(Block[]::new))
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.pool.PoolControllerBlockEntity>> POOL_CONTROLLER =
            BLOCK_ENTITIES.register("pool_controller", () -> BlockEntityType.Builder
                    .of(com.covalent.ifn.pool.PoolControllerBlockEntity::new, IfnBlocks.POOL_CONTROLLER.get())
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.pool.PoolConnectorBlockEntity>> POOL_CONNECTOR =
            BLOCK_ENTITIES.register("pool_connector", () -> BlockEntityType.Builder
                    .of(com.covalent.ifn.pool.PoolConnectorBlockEntity::new,
                            IfnBlocks.POOL_CONNECTORS.stream().map(Supplier::get).toArray(Block[]::new))
                    .build(null));

    public static final Supplier<BlockEntityType<com.covalent.ifn.sequence.SequenceMachine>> SEQUENCE=BLOCK_ENTITIES.register("sequence",
            ()->BlockEntityType.Builder.of(com.covalent.ifn.sequence.SequenceMachine::new,IfnBlocks.SEQUENCE.values().stream().map(Supplier::get).toArray(Block[]::new)).build(null));
    private IfnBlockEntities() {
    }
}
