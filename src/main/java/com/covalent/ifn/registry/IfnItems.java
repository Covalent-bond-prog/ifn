package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.workshop.RackSwitchItem;
import com.covalent.ifn.item.ComputerNetworksItem;
import com.covalent.ifn.item.NetworkGogglesItem;
import com.covalent.ifn.item.NetworkToolItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class IfnItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, IfnMod.MODID);

    public static final List<Supplier<Item>> ALL = new ArrayList<>();

    public static final Supplier<Item> RUBBER_DUCK = blockItem("rubber_duck", IfnBlocks.RUBBER_DUCK);
    public static final Supplier<Item> COMPUTER_NETWORKS = track(ITEMS.register("computer_networks", ComputerNetworksItem::new));
    public static final Supplier<Item> FACTORY_CASING = blockItem("factory_casing", IfnBlocks.FACTORY_CASING);
    public static final Supplier<Item> FACTORY_ROUTER_L3 = blockItem("factory_router_l3", IfnBlocks.FACTORY_ROUTER_L3);
    public static final Supplier<Item> FACTORY_ROUTER_L6 = blockItem("factory_router_l6", IfnBlocks.FACTORY_ROUTER_L6);
    public static final Supplier<Item> FACTORY_ROUTER_L9 = blockItem("factory_router_l9", IfnBlocks.FACTORY_ROUTER_L9);
    public static final Supplier<Item> FACTORY_ROUTER_MAX = blockItem("factory_router_max", IfnBlocks.FACTORY_ROUTER_MAX);
    public static final Supplier<Item> FACTORY_DHCP = blockItem("factory_dhcp", IfnBlocks.FACTORY_DHCP);
    public static final Supplier<Item> ENERGY_INPUT_HATCH = blockItem("energy_input_hatch", IfnBlocks.ENERGY_INPUT_HATCH);
    public static final Supplier<Item> ENERGY_INPUT_HATCH_L4 = blockItem("energy_input_hatch_l4", IfnBlocks.ENERGY_INPUT_HATCH_L4);
    public static final Supplier<Item> ENERGY_INPUT_HATCH_L6 = blockItem("energy_input_hatch_l6", IfnBlocks.ENERGY_INPUT_HATCH_L6);
    public static final Supplier<Item> ENERGY_INPUT_HATCH_L8 = blockItem("energy_input_hatch_l8", IfnBlocks.ENERGY_INPUT_HATCH_L8);
    public static final Supplier<Item> ENERGY_INPUT_HATCH_L10 = blockItem("energy_input_hatch_l10", IfnBlocks.ENERGY_INPUT_HATCH_L10);
    public static final Supplier<Item> ENERGY_INPUT_HATCH_MAX = blockItem("energy_input_hatch_max", IfnBlocks.ENERGY_INPUT_HATCH_MAX);
    public static final Supplier<Item> ENERGY_OUTPUT_HATCH = blockItem("energy_output_hatch", IfnBlocks.ENERGY_OUTPUT_HATCH);
    public static final Supplier<Item> ENERGY_OUTPUT_HATCH_L4 = blockItem("energy_output_hatch_l4", IfnBlocks.ENERGY_OUTPUT_HATCH_L4);
    public static final Supplier<Item> ENERGY_OUTPUT_HATCH_L6 = blockItem("energy_output_hatch_l6", IfnBlocks.ENERGY_OUTPUT_HATCH_L6);
    public static final Supplier<Item> ENERGY_OUTPUT_HATCH_L8 = blockItem("energy_output_hatch_l8", IfnBlocks.ENERGY_OUTPUT_HATCH_L8);
    public static final Supplier<Item> ENERGY_OUTPUT_HATCH_L10 = blockItem("energy_output_hatch_l10", IfnBlocks.ENERGY_OUTPUT_HATCH_L10);
    public static final Supplier<Item> ENERGY_OUTPUT_HATCH_MAX = blockItem("energy_output_hatch_max", IfnBlocks.ENERGY_OUTPUT_HATCH_MAX);
    public static final Supplier<Item> FACTORY_DRIVE = blockItem("factory_drive", IfnBlocks.FACTORY_DRIVE);
    public static final Supplier<Item> MEMORY_SLOT = blockItem("memory_slot", IfnBlocks.MEMORY_SLOT);
    public static final Supplier<Item> FACTORY_CONTROLLER_PANEL = blockItem("factory_controller_panel", IfnBlocks.FACTORY_CONTROLLER_PANEL);
    public static final Supplier<Item> FACTORY_FLOOR = blockItem("factory_floor", IfnBlocks.FACTORY_FLOOR);
    public static final Supplier<Item> WORKSHOP_FLOOR = blockItem("workshop_floor", IfnBlocks.WORKSHOP_FLOOR);
    public static final Supplier<Item> SOUNDPROOF_WALL = blockItem("soundproof_wall", IfnBlocks.SOUNDPROOF_WALL);
    public static final Supplier<Item> REINFORCED_WALL = blockItem("reinforced_wall", IfnBlocks.REINFORCED_WALL);
    public static final Supplier<Item> CLEANROOM_WALL = blockItem("cleanroom_wall", IfnBlocks.CLEANROOM_WALL);
    public static final Supplier<Item> PRESSURE_WALL = blockItem("pressure_wall", IfnBlocks.PRESSURE_WALL);
    public static final Supplier<Item> SEALED_PRESSURE_WALL = blockItem("sealed_pressure_wall", IfnBlocks.SEALED_PRESSURE_WALL);
    public static final Supplier<Item> HEATPROOF_WALL = blockItem("heatproof_wall", IfnBlocks.HEATPROOF_WALL);
    public static final Supplier<Item> SHIELDED_WALL = blockItem("shielded_wall", IfnBlocks.SHIELDED_WALL);
    public static final Supplier<Item> WORKSHOP_BUILDER = blockItem("workshop_builder", IfnBlocks.WORKSHOP_BUILDER);
    public static final Supplier<Item> DISPLAY_PANEL = blockItem("display_panel", IfnBlocks.DISPLAY_PANEL);
    public static final Supplier<Item> DISPLAY_HUB = blockItem("display_hub", IfnBlocks.DISPLAY_HUB);
    public static final Supplier<Item> PROJECTOR = blockItem("projector", IfnBlocks.PROJECTOR);
    public static final Supplier<Item> COMPUTE_COLUMN = blockItem("compute_column", IfnBlocks.COMPUTE_COLUMN);
    public static final Supplier<Item> PROJECTOR_FRAME = blockItem("projector_frame", IfnBlocks.PROJECTOR_FRAME);
    public static final Supplier<Item> EQUIPMENT_CONTROLLER = blockItem("equipment_controller", IfnBlocks.EQUIPMENT_CONTROLLER);
    public static final Supplier<Item> DATA_COLLECTOR = blockItem("data_collector", IfnBlocks.DATA_COLLECTOR);
    public static final Supplier<Item> SERVICE_LIFT = blockItem("service_lift", IfnBlocks.SERVICE_LIFT);
    public static final Supplier<Item> PARALLEL_MODULE = blockItem("parallel_module", IfnBlocks.PARALLEL_MODULE);
    public static final Supplier<Item> PARCEL=track(ITEMS.register("stock_parcel",com.covalent.ifn.workshop.StockParcel::new));
    public static final Supplier<Item> STRANGE_CRAFT = track(ITEMS.register("strange_craft", () -> new Item(new Item.Properties())));
    public static final Supplier<Item> STRANGE_PROCESS = track(ITEMS.register("strange_process", () -> new Item(new Item.Properties())));
    public static final Supplier<Item> FAILURE_DATA = track(ITEMS.register("failure_data", () -> new Item(new Item.Properties())));
    public static final java.util.Map<String, Supplier<Item>> IGK = new java.util.LinkedHashMap<>();
    static {
        int index = 0;
        for (String name : List.of("1000","2000","3000","4000","5000","6000","h100","h100plus")) {
            int rate = 1 << index++;
            IGK.put(name, track(ITEMS.register("igk_"+name, () -> new com.covalent.ifn.workshop.Platform(rate))));
        }
    }
    public static final Supplier<Item> RACK = blockItem("rack", IfnBlocks.RACK);
    public static final Supplier<Item> WORKSHOP_LIGHT = blockItem("workshop_light", IfnBlocks.WORKSHOP_LIGHT);
    public static final Supplier<Item> WORKSHOP_STRIP_LIGHT = blockItem("workshop_strip_light", IfnBlocks.WORKSHOP_STRIP_LIGHT);
    public static final Supplier<Item> WORKSHOP_GRID_LIGHT = blockItem("workshop_grid_light", IfnBlocks.WORKSHOP_GRID_LIGHT);
    public static final Supplier<Item> WORKSHOP_RING_LIGHT = blockItem("workshop_ring_light", IfnBlocks.WORKSHOP_RING_LIGHT);
    public static final Supplier<Item> WORKSHOP_RAY_LIGHT = blockItem("workshop_ray_light", IfnBlocks.WORKSHOP_RAY_LIGHT);
    public static final Supplier<Item> RADIATOR = blockItem("radiator", IfnBlocks.RADIATOR);
    public static final Supplier<Item> SHIELDED_DOOR = door("shielded_door", IfnBlocks.SHIELDED_DOOR);
    public static final Supplier<Item> GLASS_DOOR = door("glass_door", IfnBlocks.GLASS_DOOR);
    public static final Supplier<Item> SEALED_DOOR = door("sealed_door", IfnBlocks.SEALED_DOOR);
    private static Supplier<Item> door(String name, Supplier<Block> block) {
        return track(ITEMS.register(name, () -> new net.minecraft.world.item.DoubleHighBlockItem(block.get(), new Item.Properties())));
    }
    public static final java.util.Map<RackSwitchItem.Model, Supplier<Item>> RACK_SWITCHES = new java.util.EnumMap<>(RackSwitchItem.Model.class);
    static {
        for (var model : RackSwitchItem.Model.values())
            RACK_SWITCHES.put(model, track(ITEMS.register(model.id(), () -> new RackSwitchItem(model))));
    }
    public static final Supplier<Item> NETWORK_ROOM_CONTROLLER = blockItem("network_room_controller", IfnBlocks.NETWORK_ROOM_CONTROLLER);
    public static final Supplier<Item> CRAFTING_WORKSHOP_CONTROLLER = blockItem("crafting_workshop_controller", IfnBlocks.CRAFTING_WORKSHOP_CONTROLLER);
    public static final Supplier<Item> SIMULATED_CRAFTING_CONTROLLER = blockItem("simulated_crafting_controller", IfnBlocks.SIMULATED_CRAFTING_CONTROLLER);
    public static final Supplier<Item> SIMULATED_PROCESSING_CONTROLLER = blockItem("simulated_processing_controller", IfnBlocks.SIMULATED_PROCESSING_CONTROLLER);
    public static final Supplier<Item> PETROCHEMICAL_CONTROLLER = IfnBlocks.PETROCHEMICAL_CONTROLLER == null
            ? null : blockItem("petrochemical_controller", IfnBlocks.PETROCHEMICAL_CONTROLLER);
    public static final Supplier<Item> PANDORA_CONTROLLER = IfnBlocks.PANDORA_CONTROLLER == null
            ? null : blockItem("pandora_controller", IfnBlocks.PANDORA_CONTROLLER);
    public static final Supplier<Item> LIGHTNING_PROCESSING_CONTROLLER = IfnBlocks.LIGHTNING
            ? blockItem("lightning_processing_controller", IfnBlocks.LIGHTNING_PROCESSING_CONTROLLER) : null;
    public static final Supplier<Item> FACTORY_CABLE = blockItem("factory_cable", IfnBlocks.FACTORY_CABLE);
    public static final Supplier<Item> FACTORY_CABLE_ORANGE = blockItem("factory_cable_orange", IfnBlocks.FACTORY_CABLE_ORANGE);
    public static final Supplier<Item> FACTORY_CABLE_MAGENTA = blockItem("factory_cable_magenta", IfnBlocks.FACTORY_CABLE_MAGENTA);
    public static final Supplier<Item> FACTORY_CABLE_LIGHT_BLUE = blockItem("factory_cable_light_blue", IfnBlocks.FACTORY_CABLE_LIGHT_BLUE);
    public static final Supplier<Item> FACTORY_CABLE_YELLOW = blockItem("factory_cable_yellow", IfnBlocks.FACTORY_CABLE_YELLOW);
    public static final Supplier<Item> FACTORY_CABLE_LIME = blockItem("factory_cable_lime", IfnBlocks.FACTORY_CABLE_LIME);
    public static final Supplier<Item> FACTORY_CABLE_PINK = blockItem("factory_cable_pink", IfnBlocks.FACTORY_CABLE_PINK);
    public static final Supplier<Item> FACTORY_CABLE_GRAY = blockItem("factory_cable_gray", IfnBlocks.FACTORY_CABLE_GRAY);
    public static final Supplier<Item> FACTORY_CABLE_LIGHT_GRAY = blockItem("factory_cable_light_gray", IfnBlocks.FACTORY_CABLE_LIGHT_GRAY);
    public static final Supplier<Item> FACTORY_CABLE_CYAN = blockItem("factory_cable_cyan", IfnBlocks.FACTORY_CABLE_CYAN);
    public static final Supplier<Item> FACTORY_CABLE_PURPLE = blockItem("factory_cable_purple", IfnBlocks.FACTORY_CABLE_PURPLE);
    public static final Supplier<Item> FACTORY_CABLE_BLUE = blockItem("factory_cable_blue", IfnBlocks.FACTORY_CABLE_BLUE);
    public static final Supplier<Item> FACTORY_CABLE_BROWN = blockItem("factory_cable_brown", IfnBlocks.FACTORY_CABLE_BROWN);
    public static final Supplier<Item> FACTORY_CABLE_GREEN = blockItem("factory_cable_green", IfnBlocks.FACTORY_CABLE_GREEN);
    public static final Supplier<Item> FACTORY_CABLE_RED = blockItem("factory_cable_red", IfnBlocks.FACTORY_CABLE_RED);
    public static final Supplier<Item> FACTORY_CABLE_BLACK = blockItem("factory_cable_black", IfnBlocks.FACTORY_CABLE_BLACK);
    public static final Supplier<Item> POOL_STORAGE = blockItem("pool_storage", IfnBlocks.POOL_STORAGE);
    public static final Supplier<Item> POOL_PARALLEL = blockItem("pool_parallel", IfnBlocks.POOL_PARALLEL);
    public static final Supplier<Item> POOL_CONTROLLER = blockItem("pool_controller", IfnBlocks.POOL_CONTROLLER);
    public static final Supplier<Item> POOL_CONNECTOR = blockItem("pool_connector", IfnBlocks.POOL_CONNECTOR);
    public static final Supplier<Item> POOL_CONNECTOR_OVERLOAD =
            blockItem("pool_connector_overload", IfnBlocks.POOL_CONNECTOR_OVERLOAD);
    public static final Supplier<Item> MEMORY_BLOCK = blockItem("memory_block", IfnBlocks.MEMORY_BLOCK);
    public static final Supplier<Item> ROOT_CONTROLLER_UNIT = blockItem("root_controller_unit", IfnBlocks.ROOT_CONTROLLER_UNIT);
    public static final Supplier<Item> NETWORK_ROUTER_L3 = blockItem("network_router_l3", IfnBlocks.NETWORK_ROUTER_L3);
    public static final Supplier<Item> NETWORK_ROUTER_L6 = blockItem("network_router_l6", IfnBlocks.NETWORK_ROUTER_L6);
    public static final Supplier<Item> NETWORK_ROUTER_L9 = blockItem("network_router_l9", IfnBlocks.NETWORK_ROUTER_L9);
    public static final Supplier<Item> NETWORK_ROUTER_MAX = blockItem("network_router_max", IfnBlocks.NETWORK_ROUTER_MAX);
    static {
        IfnBlocks.WIRELESS_ROUTERS.forEach(IfnItems::blockItem);
        if (IfnBlocks.LIGHTNING) blockItem("overload_terminal", IfnBlocks.DOMAIN_TERMINAL);
        if (IfnBlocks.LIGHTNING) blockItem("overload_root", IfnBlocks.OVERLOAD_ROOT);
    }
    public static final Supplier<Item> RANGE_CARD = upgrade("wireless_range_card");
    public static final Supplier<Item> INSTANT_CARD = upgrade("wireless_instant_card");
    public static final Supplier<Item> LIGHTNING_CARD = IfnBlocks.LIGHTNING ? upgrade("lightning_channel_card") : () -> net.minecraft.world.item.Items.AIR;
    public static final Supplier<Item> WIRELESS_CARD = track(ITEMS.register("wireless_network_card", com.covalent.ifn.item.WirelessCard::new));
    public static final Supplier<Item> NETWORK_SWITCH = blockItem("network_switch", IfnBlocks.NETWORK_SWITCH);
    public static final Supplier<Item> NETWORK_DNS = blockItem("network_dns", IfnBlocks.NETWORK_DNS);
    public static final Supplier<Item> DFS_CONTROLLER = blockItem("dfs_controller", IfnBlocks.DFS_CONTROLLER);
    public static final Supplier<Item> NETWORK_DHCP = blockItem("network_dhcp", IfnBlocks.NETWORK_DHCP);

    public static final Supplier<Item> FACTORY_DISK_HOUSING = simple("factory_disk_housing");
    public static final Supplier<Item> FACTORY_DISK_COMPONENT_1K = simple("factory_disk_component_1k");
    public static final Supplier<Item> FACTORY_DISK_COMPONENT_4K = simple("factory_disk_component_4k");
    public static final Supplier<Item> FACTORY_DISK_COMPONENT_16K = simple("factory_disk_component_16k");
    public static final Supplier<Item> FACTORY_DISK_COMPONENT_64K = simple("factory_disk_component_64k");
    public static final Supplier<Item> FACTORY_DISK_COMPONENT_256K = simple("factory_disk_component_256k");
    public static final Supplier<Item> FACTORY_DISK_COMPONENT_1M = simple("factory_disk_component_1m");
    public static final Supplier<Item> FACTORY_DISK_1K = disk("factory_disk_1k", 1024L, FACTORY_DISK_COMPONENT_1K);
    public static final Supplier<Item> FACTORY_DISK_4K = disk("factory_disk_4k", 4096L, FACTORY_DISK_COMPONENT_4K);
    public static final Supplier<Item> FACTORY_DISK_16K = disk("factory_disk_16k", 16384L, FACTORY_DISK_COMPONENT_16K);
    public static final Supplier<Item> FACTORY_DISK_64K = disk("factory_disk_64k", 65536L, FACTORY_DISK_COMPONENT_64K);
    public static final Supplier<Item> FACTORY_DISK_256K = disk("factory_disk_256k", 262144L, FACTORY_DISK_COMPONENT_256K);
    public static final Supplier<Item> FACTORY_DISK_1M = disk("factory_disk_1m", 1048576L, FACTORY_DISK_COMPONENT_1M);
    public static final Supplier<Item> MEMORY_CARD_1K = memoryCard("memory_card_1k", "1K", 1024L, 1);
    public static final Supplier<Item> MEMORY_CARD_4K = memoryCard("memory_card_4k", "4K", 4096L, 4);
    public static final Supplier<Item> MEMORY_CARD_16K = memoryCard("memory_card_16k", "16K", 16384L, 16);
    public static final Supplier<Item> MEMORY_CARD_64K = memoryCard("memory_card_64k", "64K", 65536L, 64);
    public static final Supplier<Item> MEMORY_CARD_256K = memoryCard("memory_card_256k", "256K", 262144L, 256);
    public static final Supplier<Item> PROGRAM_DATA = simple("program_data");
    public static final Supplier<Item> IP_CONFIGURATOR = simple("ip_configurator");
    public static final Supplier<Item> WIRELESS_TERMINAL = track(ITEMS.register("wireless_terminal",com.covalent.ifn.item.FactoryWirelessTerminal::new));
    public static final Supplier<Item> NETWORK_TOOL = track(ITEMS.register("network_tool",
            () -> new NetworkToolItem(new Item.Properties().stacksTo(1))));
    public static final Supplier<Item> NETWORK_GOGGLES = track(ITEMS.register("network_goggles",
            () -> new NetworkGogglesItem(new Item.Properties().stacksTo(1))));

    private static Supplier<Item> blockItem(String name, Supplier<Block> block) {
        return track(ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties())));
    }

    private static Supplier<Item> upgrade(String id) {
        return track(ITEMS.register(id, () -> new appeng.items.materials.UpgradeCardItem(new Item.Properties())));
    }

    private static Supplier<Item> simple(String name) {
        return track(ITEMS.register(name, () -> new Item(new Item.Properties())));
    }

    private static Supplier<Item> memoryCard(String name, String tier, long capacity, int ioPerTick) {
        return track(ITEMS.register(name, () -> new com.covalent.ifn.item.MemoryCardItem(tier, capacity, ioPerTick,
                new Item.Properties().stacksTo(1))));
    }

    private static Supplier<Item> disk(String name, long capacity, Supplier<Item> component) {
        return track(ITEMS.register(name, () -> new com.covalent.ifn.item.FactoryDiskItem(capacity, component,
                new Item.Properties().stacksTo(1))));
    }

    private static Supplier<Item> track(Supplier<Item> item) {
        ALL.add(item);
        return item;
    }

    public static final Supplier<Item> STRANGE_ASSEMBLY=simple("strange_assembly");
    static { IfnBlocks.SEQUENCE.forEach((k,b)->blockItem("sequence_"+k.name().toLowerCase(java.util.Locale.ROOT),b)); }
    private IfnItems() {
    }
}
