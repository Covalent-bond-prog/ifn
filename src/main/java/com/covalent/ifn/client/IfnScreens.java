package com.covalent.ifn.client;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.menu.DhcpMenu;
import com.covalent.ifn.menu.RouterMenu;
import com.covalent.ifn.registry.IfnMenus;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = IfnMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class IfnScreens {

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(IfnMenus.WORKSHOP.get(), (com.covalent.ifn.workshop.WorkshopMenu menu, Inventory inv, Component title) ->
                new WorkshopScreen(menu, inv, title, AeUi.style("screens/workshop.json")));
        event.register(IfnMenus.SEQUENCE.get(),(com.covalent.ifn.sequence.SequenceMenu menu,Inventory inventory,Component title)->new SequenceScreen(menu,inventory,title,aeStyle("screens/ifn_sequence.json")));
        event.register(IfnMenus.DNS.get(), (com.covalent.ifn.menu.DnsMenu menu, Inventory inventory, Component title) -> new DnsScreen(menu,inventory,title,AeUi.style("screens/dns.json")));
        event.register(IfnMenus.DHCP.get(),
                (DhcpMenu menu, Inventory inventory, Component title) ->
                        new DhcpScreen(menu, inventory, title, AeUi.style("screens/dhcp.json")));
        event.register(IfnMenus.ROUTER.get(),
                (RouterMenu menu, Inventory inventory, Component title) ->
                        new RouterScreen(menu, inventory, title, aeStyle("screens/ifn_router.json")));

        event.register(IfnMenus.MEMORY_SLOT.get(),
                (com.covalent.ifn.menu.MemorySlotMenu menu, Inventory inventory, Component title) ->
                        new MemorySlotScreen(menu, inventory, title, AeUi.style("screens/memory_slot.json")));

        event.register(IfnMenus.POOL_CONTROLLER.get(),
                (com.covalent.ifn.menu.PoolControllerMenu menu, Inventory inventory, Component title) ->
                        new PoolControllerScreen(menu, inventory, title, aeStyle("screens/ifn_pool_controller.json")));

        event.register(IfnMenus.POOL_CONNECTOR.get(),
                (com.covalent.ifn.menu.PoolConnectorMenu menu, Inventory inventory, Component title) ->
                        new PoolConnectorScreen(menu, inventory, title, aeStyle("screens/ifn_pool_connector.json")));

        event.register(IfnMenus.POOL_CONNECTOR_OVERLOAD.get(),
                (com.covalent.ifn.menu.PoolConnectorMenu menu, Inventory inventory, Component title) ->
                        new PoolConnectorScreen(menu, inventory, title, aeStyle("screens/ifn_pool_connector.json")));

        event.register(IfnMenus.LOOM_SHELL.get(),
                (com.covalent.ifn.menu.FactoryLoomShellMenu menu, Inventory inventory, Component title) ->
                        new FactoryLoomShellScreen(menu, inventory, title, AeUi.style("screens/loomshell.json")));
        event.register(IfnMenus.FACTORY_STORAGE.get(),
                (com.covalent.ifn.menu.FactoryStorageMenu menu, Inventory inventory, Component title) ->
                        new FactoryStorageScreen(menu, inventory, title, aeStyle("screens/terminals/terminal.json")));
        event.register(IfnMenus.FACTORY_CRAFTING.get(),
                (com.covalent.ifn.menu.FactoryCraftingMenu menu, Inventory inventory, Component title) ->
                        new FactoryCraftingScreen(menu, inventory, title, aeStyle("screens/terminals/crafting_terminal.json")));
        event.register(IfnMenus.FACTORY_PATTERN.get(),
                (com.covalent.ifn.menu.FactoryPatternMenu menu, Inventory inventory, Component title) ->
                        new FactoryPatternScreen(menu, inventory, title, aeStyle("screens/terminals/pattern_encoding_terminal.json")));
        event.register(IfnMenus.FACTORY_PATTERN_ACCESS.get(),
                (com.covalent.ifn.menu.FactoryPatternAccessMenu menu, Inventory inventory, Component title) ->
                        new FactoryPatternAccessScreen(menu, inventory, title, aeStyle("screens/terminals/pattern_access_terminal.json")));
    }

    private static appeng.client.gui.style.ScreenStyle aeStyle(String path) {
        return appeng.client.gui.style.StyleManager.loadStyleDoc("/" + path);
    }

    private IfnScreens() {
    }
}
