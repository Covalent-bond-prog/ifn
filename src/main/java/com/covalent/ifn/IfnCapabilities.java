package com.covalent.ifn;

import appeng.api.AECapabilities;
import appeng.api.networking.IInWorldGridNodeHost;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

@EventBusSubscriber(modid = IfnMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class IfnCapabilities {

    @SubscribeEvent
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.WORKSHOP_BUILDER.get(), (host, context) -> host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.DISPLAY_HUB.get(), (host, context) -> host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.FACTORY_CABLE.get(), (host, context) -> host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.NETWORK_ROUTER.get(), (host, context) -> (IInWorldGridNodeHost) host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,IfnBlockEntities.NETWORK_DNS.get(),(host,side)->host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.NETWORK_DHCP.get(), (host, context) -> (IInWorldGridNodeHost) host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.NETWORK_SWITCH.get(), (host, context) -> (IInWorldGridNodeHost) host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.ROOT_CONTROLLER_UNIT.get(), (host, context) -> (IInWorldGridNodeHost) host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.POOL_CONTROLLER.get(), (host, context) -> host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.POOL_CONNECTOR.get(), (host, context) -> host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.FACTORY_DRIVE.get(), (host, context) -> (IInWorldGridNodeHost) host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,IfnBlockEntities.SEQUENCE.get(),(host,side)->host);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,IfnBlockEntities.SEQUENCE.get(),(host,side)->host.port(side));
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,IfnBlockEntities.SEQUENCE.get(),(host,side)->host.canReceive() ? host : null);
        event.registerItem(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM,(stack,ctx)->
            new appeng.items.tools.powered.powersink.PoweredItemCapabilities(stack,(com.covalent.ifn.item.FactoryWirelessTerminal)stack.getItem()),com.covalent.ifn.registry.IfnItems.WIRELESS_TERMINAL.get());
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                IfnBlockEntities.ENERGY_HATCH.get(), (host, context) -> host);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                IfnBlockEntities.FACTORY_ROUTER.get(), (host, context) -> (IInWorldGridNodeHost) host);
    }

    private IfnCapabilities() {
    }
}
