package com.covalent.ifn.registry;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseBlock;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.api.workshop.*;
import com.covalent.ifn.block.DhcpBlock;
import com.covalent.ifn.block.FactoryControllerPanelBlock;
import com.covalent.ifn.block.FactoryFloorBlock;
import com.covalent.ifn.block.NetworkRouterBlock;
import com.covalent.ifn.block.NetworkSwitchBlock;
import com.covalent.ifn.block.RootControllerUnitBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class IfnBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, IfnMod.MODID);

    public static final Supplier<Block> FACTORY_CASING = part("factory_casing");
    public static final Supplier<Block> RUBBER_DUCK = BLOCKS.register("rubber_duck",
            com.covalent.ifn.block.RubberDuckBlock::new);

    public static final Supplier<Block> FACTORY_ROUTER_L3 = BLOCKS.register("factory_router_l3",
            () -> new com.covalent.ifn.block.FactoryRouterBlock(8));
    public static final Supplier<Block> FACTORY_ROUTER_L6 = BLOCKS.register("factory_router_l6",
            () -> new com.covalent.ifn.block.FactoryRouterBlock(16));
    public static final Supplier<Block> FACTORY_ROUTER_L9 = BLOCKS.register("factory_router_l9",
            () -> new com.covalent.ifn.block.FactoryRouterBlock(32));
    public static final Supplier<Block> FACTORY_ROUTER_MAX = BLOCKS.register("factory_router_max",
            () -> new com.covalent.ifn.block.FactoryRouterBlock(128));

    public static final Supplier<Block> FACTORY_DHCP = BLOCKS.register("factory_dhcp",
            com.covalent.ifn.block.FactoryDhcpBlock::new);
    public static final Supplier<Block> DFS_CONTROLLER = BLOCKS.register("dfs_controller",
            () -> new com.covalent.ifn.block.DfsControllerBlock(BlockBehaviour.Properties.of()
                    .strength(3.5F, 8.0F).sound(SoundType.METAL)));

    public static final Supplier<Block> ENERGY_INPUT_HATCH = energyHatch("energy_input_hatch", 1_024, true);
    public static final Supplier<Block> ENERGY_INPUT_HATCH_L4 = energyHatch("energy_input_hatch_l4", 10_240, true);
    public static final Supplier<Block> ENERGY_INPUT_HATCH_L6 = energyHatch("energy_input_hatch_l6", 102_400, true);
    public static final Supplier<Block> ENERGY_INPUT_HATCH_L8 = energyHatch("energy_input_hatch_l8", 1_024_000, true);
    public static final Supplier<Block> ENERGY_INPUT_HATCH_L10 = energyHatch("energy_input_hatch_l10", 10_240_000, true);
    public static final Supplier<Block> ENERGY_INPUT_HATCH_MAX = energyHatch("energy_input_hatch_max", 102_400_000, true);
    public static final Supplier<Block> ENERGY_OUTPUT_HATCH = energyHatch("energy_output_hatch", 1_024, false);
    public static final Supplier<Block> ENERGY_OUTPUT_HATCH_L4 = energyHatch("energy_output_hatch_l4", 10_240, false);
    public static final Supplier<Block> ENERGY_OUTPUT_HATCH_L6 = energyHatch("energy_output_hatch_l6", 102_400, false);
    public static final Supplier<Block> ENERGY_OUTPUT_HATCH_L8 = energyHatch("energy_output_hatch_l8", 1_024_000, false);
    public static final Supplier<Block> ENERGY_OUTPUT_HATCH_L10 = energyHatch("energy_output_hatch_l10", 10_240_000, false);
    public static final Supplier<Block> ENERGY_OUTPUT_HATCH_MAX = energyHatch("energy_output_hatch_max", 102_400_000, false);

    public static final java.util.List<Supplier<Block>> ENERGY_HATCHES = java.util.List.of(
            ENERGY_INPUT_HATCH, ENERGY_INPUT_HATCH_L4, ENERGY_INPUT_HATCH_L6,
            ENERGY_INPUT_HATCH_L8, ENERGY_INPUT_HATCH_L10, ENERGY_INPUT_HATCH_MAX,
            ENERGY_OUTPUT_HATCH, ENERGY_OUTPUT_HATCH_L4, ENERGY_OUTPUT_HATCH_L6,
            ENERGY_OUTPUT_HATCH_L8, ENERGY_OUTPUT_HATCH_L10, ENERGY_OUTPUT_HATCH_MAX);

    public static final Supplier<Block> FACTORY_DRIVE = BLOCKS.register("factory_drive",
            com.covalent.ifn.block.FactoryDriveBlock::new);

    public static final Supplier<Block> MEMORY_SLOT = BLOCKS.register("memory_slot",
            com.covalent.ifn.block.MemorySlotBlock::new);
    public static final Supplier<Block> FACTORY_CONTROLLER_PANEL = BLOCKS.register("factory_controller_panel",
            () -> new FactoryControllerPanelBlock(BlockBehaviour.Properties.of()
                    .strength(3.5F, 8.0F)
                    .sound(SoundType.METAL)));

    public static final Supplier<Block> FACTORY_FLOOR = BLOCKS.register("factory_floor",
            () -> new FactoryFloorBlock(BlockBehaviour.Properties.of()
                    .strength(3.0F, 6.0F)
                    .sound(SoundType.STONE)));
    public static final Supplier<Block> WORKSHOP_FLOOR = BLOCKS.register("workshop_floor",
            () -> new WorkshopFloorBlock(BlockBehaviour.Properties.of().strength(4, 12).sound(SoundType.METAL),WorkshopMaterials.STANDARD));
    private static Supplier<Block> wall(String name, WorkshopMaterials.Wall type) {
        return BLOCKS.register(name, () -> new WorkshopWallBlock(BlockBehaviour.Properties.of().strength(5, 18).sound(SoundType.METAL),type));
    }
    public static final Supplier<Block> SOUNDPROOF_WALL = wall("soundproof_wall",WorkshopMaterials.SOUNDPROOF);
    public static final Supplier<Block> REINFORCED_WALL = wall("reinforced_wall",WorkshopMaterials.REINFORCED);
    public static final Supplier<Block> CLEANROOM_WALL = wall("cleanroom_wall",WorkshopMaterials.CLEANROOM);
    public static final Supplier<Block> PRESSURE_WALL = wall("pressure_wall",WorkshopMaterials.PRESSURE);
    public static final Supplier<Block> SEALED_PRESSURE_WALL = wall("sealed_pressure_wall",WorkshopMaterials.SEALED_PRESSURE);
    public static final Supplier<Block> HEATPROOF_WALL = wall("heatproof_wall",WorkshopMaterials.HEATPROOF);
    public static final Supplier<Block> SHIELDED_WALL = wall("shielded_wall",WorkshopMaterials.SHIELDED);
    public static final Supplier<Block> WORKSHOP_BUILDER = BLOCKS.register("workshop_builder",
            com.covalent.ifn.builder.WorkshopBuilderBlock::new);
    public static final Supplier<Block> DISPLAY_PANEL = BLOCKS.register("display_panel", com.covalent.ifn.display.DisplayPanelBlock::new);
    public static final Supplier<Block> DISPLAY_HUB = BLOCKS.register("display_hub", com.covalent.ifn.display.DisplayHubBlock::new);
    public static final Supplier<Block> PROJECTOR = BLOCKS.register("projector", com.covalent.ifn.display.ProjectorBlock::new);
    public static final Supplier<Block> COMPUTE_COLUMN = BLOCKS.register("compute_column", com.covalent.ifn.display.ComputeColumnBlock::new);
    public static final Supplier<Block> PROJECTOR_FRAME = simple("projector_frame", 3.0F);
    public static final Supplier<Block> EQUIPMENT_CONTROLLER = BLOCKS.register("equipment_controller",
            () -> new com.covalent.ifn.workshop.WorkshopBlock(com.covalent.ifn.workshop.WorkshopBlock.Kind.EQUIPMENT));
    public static final Supplier<Block> DATA_COLLECTOR = BLOCKS.register("data_collector", com.covalent.ifn.workshop.CollectorBlock::new);
    public static final Supplier<Block> SERVICE_LIFT = BLOCKS.register("service_lift", com.covalent.ifn.workshop.ServiceLift::new);
    public static final Supplier<Block> PARALLEL_MODULE = simple("parallel_module", 4);
    public static final Supplier<Block> RACK = BLOCKS.register("rack", com.covalent.ifn.workshop.RackBlock::new);
    private static Supplier<Block> ceilingLight(String name) {
        return BLOCKS.register(name,
                () -> new Block(BlockBehaviour.Properties.of().strength(3, 8).sound(SoundType.GLASS).lightLevel(state -> 15)));
    }
    public static final Supplier<Block> WORKSHOP_LIGHT = ceilingLight("workshop_light");
    public static final Supplier<Block> WORKSHOP_STRIP_LIGHT = ceilingLight("workshop_strip_light");
    public static final Supplier<Block> WORKSHOP_GRID_LIGHT = ceilingLight("workshop_grid_light");
    public static final Supplier<Block> WORKSHOP_RING_LIGHT = ceilingLight("workshop_ring_light");
    public static final Supplier<Block> WORKSHOP_RAY_LIGHT = BLOCKS.register("workshop_ray_light",
            com.covalent.ifn.workshop.WorkshopRayLight::new);
    public static final Supplier<Block> RADIATOR = simple("radiator", 4);
    public static final Supplier<Block> SHIELDED_DOOR = BLOCKS.register("shielded_door", com.covalent.ifn.workshop.WorkshopDoor::new);
    public static final Supplier<Block> GLASS_DOOR = BLOCKS.register("glass_door", com.covalent.ifn.workshop.WorkshopDoor::new);
    public static final Supplier<Block> SEALED_DOOR = BLOCKS.register("sealed_door", com.covalent.ifn.workshop.WorkshopDoor::new);
    public static final boolean LIGHTNING = net.neoforged.fml.ModList.get().isLoaded("ae2lt");
    public static final Supplier<Block> NETWORK_ROOM_CONTROLLER = BLOCKS.register("network_room_controller",
            () -> new com.covalent.ifn.workshop.WorkshopBlock(com.covalent.ifn.workshop.WorkshopBlock.Kind.NETWORK));
    public static final Supplier<Block> CRAFTING_WORKSHOP_CONTROLLER = BLOCKS.register("crafting_workshop_controller",
            () -> new com.covalent.ifn.workshop.WorkshopBlock(com.covalent.ifn.workshop.WorkshopBlock.Kind.CRAFTING));
    public static final Supplier<Block> SIMULATED_CRAFTING_CONTROLLER = BLOCKS.register("simulated_crafting_controller",
            () -> new com.covalent.ifn.workshop.WorkshopBlock(com.covalent.ifn.workshop.WorkshopBlock.Kind.SIMULATION));
    public static final Supplier<Block> SIMULATED_PROCESSING_CONTROLLER = BLOCKS.register("simulated_processing_controller",
            () -> new com.covalent.ifn.workshop.WorkshopBlock(com.covalent.ifn.workshop.WorkshopBlock.Kind.PROCESSING));
    public static final Supplier<Block> LIGHTNING_PROCESSING_CONTROLLER = LIGHTNING ? BLOCKS.register("lightning_processing_controller",
            () -> new com.covalent.ifn.workshop.WorkshopBlock(com.covalent.ifn.workshop.WorkshopBlock.Kind.LIGHTNING)) : null;
    public static final Supplier<Block> PETROCHEMICAL_CONTROLLER = net.neoforged.fml.ModList.get().isLoaded("immersiveengineering")
            ? BLOCKS.register("petrochemical_controller", () -> new com.covalent.ifn.workshop.WorkshopBlock(
                    com.covalent.ifn.workshop.WorkshopBlock.Kind.PETROCHEMICAL)) : null;
    public static final Supplier<Block> PANDORA_CONTROLLER = net.neoforged.fml.ModList.get().isLoaded("oritech")
            ? BLOCKS.register("pandora_controller", () -> new com.covalent.ifn.workshop.WorkshopBlock(
                    com.covalent.ifn.workshop.WorkshopBlock.Kind.PANDORA)) : null;
    public static final java.util.List<Supplier<Block>> WORKSHOPS = java.util.stream.Stream.of(
            EQUIPMENT_CONTROLLER, NETWORK_ROOM_CONTROLLER,
            CRAFTING_WORKSHOP_CONTROLLER,
            SIMULATED_CRAFTING_CONTROLLER,
            SIMULATED_PROCESSING_CONTROLLER,
            PETROCHEMICAL_CONTROLLER, PANDORA_CONTROLLER, LIGHTNING_PROCESSING_CONTROLLER).filter(java.util.Objects::nonNull).toList();
    public static final Supplier<Block> FACTORY_CABLE = factoryCable("factory_cable");
    public static final Supplier<Block> FACTORY_CABLE_ORANGE = factoryCable("factory_cable_orange");
    public static final Supplier<Block> FACTORY_CABLE_MAGENTA = factoryCable("factory_cable_magenta");
    public static final Supplier<Block> FACTORY_CABLE_LIGHT_BLUE = factoryCable("factory_cable_light_blue");
    public static final Supplier<Block> FACTORY_CABLE_YELLOW = factoryCable("factory_cable_yellow");
    public static final Supplier<Block> FACTORY_CABLE_LIME = factoryCable("factory_cable_lime");
    public static final Supplier<Block> FACTORY_CABLE_PINK = factoryCable("factory_cable_pink");
    public static final Supplier<Block> FACTORY_CABLE_GRAY = factoryCable("factory_cable_gray");
    public static final Supplier<Block> FACTORY_CABLE_LIGHT_GRAY = factoryCable("factory_cable_light_gray");
    public static final Supplier<Block> FACTORY_CABLE_CYAN = factoryCable("factory_cable_cyan");
    public static final Supplier<Block> FACTORY_CABLE_PURPLE = factoryCable("factory_cable_purple");
    public static final Supplier<Block> FACTORY_CABLE_BLUE = factoryCable("factory_cable_blue");
    public static final Supplier<Block> FACTORY_CABLE_BROWN = factoryCable("factory_cable_brown");
    public static final Supplier<Block> FACTORY_CABLE_GREEN = factoryCable("factory_cable_green");
    public static final Supplier<Block> FACTORY_CABLE_RED = factoryCable("factory_cable_red");
    public static final Supplier<Block> FACTORY_CABLE_BLACK = factoryCable("factory_cable_black");

    public static final java.util.List<Supplier<Block>> FACTORY_CABLES = java.util.List.of(
            FACTORY_CABLE, FACTORY_CABLE_ORANGE, FACTORY_CABLE_MAGENTA, FACTORY_CABLE_LIGHT_BLUE,
            FACTORY_CABLE_YELLOW, FACTORY_CABLE_LIME, FACTORY_CABLE_PINK, FACTORY_CABLE_GRAY,
            FACTORY_CABLE_LIGHT_GRAY, FACTORY_CABLE_CYAN, FACTORY_CABLE_PURPLE, FACTORY_CABLE_BLUE,
            FACTORY_CABLE_BROWN, FACTORY_CABLE_GREEN, FACTORY_CABLE_RED, FACTORY_CABLE_BLACK);
    public static final Supplier<Block> POOL_STORAGE = machine("pool_storage");
    public static final Supplier<Block> POOL_PARALLEL = machine("pool_parallel");
    public static final Supplier<Block> POOL_CONTROLLER = BLOCKS.register("pool_controller",
            com.covalent.ifn.pool.PoolControllerBlock::new);

    public static final Supplier<Block> POOL_CONNECTOR = BLOCKS.register("pool_connector",
            () -> new com.covalent.ifn.pool.PoolConnectorBlock(16));

    public static final Supplier<Block> POOL_CONNECTOR_OVERLOAD = BLOCKS.register("pool_connector_overload",
            () -> new com.covalent.ifn.pool.PoolConnectorBlock(128));
    public static final java.util.List<Supplier<Block>> POOL_CONNECTORS =
            java.util.List.of(POOL_CONNECTOR, POOL_CONNECTOR_OVERLOAD);
    public static final Supplier<Block> MEMORY_BLOCK = machine("memory_block");

    public static final Supplier<Block> ROOT_CONTROLLER_UNIT = BLOCKS.register("root_controller_unit",
            () -> new RootControllerUnitBlock());

    public static final Supplier<Block> NETWORK_ROUTER_L3 = BLOCKS.register("network_router_l3",
            () -> new NetworkRouterBlock(8));
    public static final Supplier<Block> NETWORK_ROUTER_L6 = BLOCKS.register("network_router_l6",
            () -> new NetworkRouterBlock(16));
    public static final Supplier<Block> NETWORK_ROUTER_L9 = BLOCKS.register("network_router_l9",
            () -> new NetworkRouterBlock(32));
    public static final Supplier<Block> NETWORK_ROUTER_MAX = BLOCKS.register("network_router_max",
            () -> new NetworkRouterBlock(128));

    public static final java.util.Map<String,Supplier<Block>> WIRELESS_ROUTERS = new java.util.LinkedHashMap<>();
    static {
        wireless("l3", 8);
        wireless("l6", 16);
        wireless("l9", 32);
        wireless("max", 128);
        if (LIGHTNING) wireless("overload", 128);
    }
    private static void wireless(String tier, int capacity) {
        String id = "wireless_router_" + tier;
        WIRELESS_ROUTERS.put(id, BLOCKS.register(id, () -> new NetworkRouterBlock(capacity, true, tier.equals("overload"))));
    }

    public static final Supplier<Block> DOMAIN_TERMINAL = LIGHTNING ? BLOCKS.register("overload_terminal",
            com.covalent.ifn.block.DomainTerminalBlock::new) : null;
    public static final Supplier<Block> OVERLOAD_ROOT = LIGHTNING ? BLOCKS.register("overload_root",
            () -> new RootControllerUnitBlock(true)) : null;

    public static final Supplier<Block> NETWORK_SWITCH = BLOCKS.register("network_switch", NetworkSwitchBlock::new);

    public static final Supplier<Block> NETWORK_DNS = BLOCKS.register("network_dns", com.covalent.ifn.block.DnsServerBlock::new);
    public static final Supplier<Block> NETWORK_DHCP = BLOCKS.register("network_dhcp", DhcpBlock::new);

    private static Supplier<Block> machine(String name) {
        return BLOCKS.register(name, () -> new AEBaseBlock(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL)) {
            @Override
            public IOrientationStrategy getOrientationStrategy() {
                return OrientationStrategies.horizontalFacing();
            }
        });
    }

    private static Supplier<Block> part(String name) {
        return BLOCKS.register(name, () -> new com.covalent.ifn.factory.FactoryCoverBlock(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL)));
    }

    private static Supplier<Block> energyHatch(String name, int limit, boolean input) {
        return BLOCKS.register(name, () -> new com.covalent.ifn.block.EnergyHatchBlock(limit, input,
                com.covalent.ifn.block.EnergyHatchBlock.hatchProperties()));
    }

    private static Supplier<Block> simple(String name, float hardness) {
        return BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of()
                .strength(hardness, 6.0F)
                .sound(SoundType.STONE)));
    }

    private static Supplier<Block> factoryCable(String name) {
        return BLOCKS.register(name, () -> new com.covalent.ifn.block.FactoryCableBlock(
                BlockBehaviour.Properties.of()
                        .strength(0.6F, 6.0F)
                        .sound(SoundType.STONE)
                        .noOcclusion()));
    }

    public static final java.util.Map<com.covalent.ifn.sequence.SequenceBlock.Kind,Supplier<Block>> SEQUENCE=new java.util.EnumMap<>(com.covalent.ifn.sequence.SequenceBlock.Kind.class);
    static {
        for(var k:com.covalent.ifn.sequence.SequenceBlock.Kind.values()) {
            if (!LIGHTNING && (k.matrix() || k == com.covalent.ifn.sequence.SequenceBlock.Kind.PIGMEE
                    || k == com.covalent.ifn.sequence.SequenceBlock.Kind.LIGHTNING)) continue;
            if(k==com.covalent.ifn.sequence.SequenceBlock.Kind.UNIVERSAL && !net.neoforged.fml.ModList.get().isLoaded("mekanism"))continue;
            SEQUENCE.put(k,BLOCKS.register("sequence_"+k.name().toLowerCase(java.util.Locale.ROOT),() -> k.logical()
                    ? new com.covalent.ifn.sequence.SequenceStructureBlock(k)
                    : new com.covalent.ifn.sequence.SequenceBlock(k)));
        }
    }
    private IfnBlocks() {
    }
}
