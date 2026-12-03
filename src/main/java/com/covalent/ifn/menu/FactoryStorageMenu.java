package com.covalent.ifn.menu;

import appeng.api.storage.ITerminalHost;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.me.common.MEStorageMenu;
import com.covalent.ifn.IfnMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class FactoryStorageMenu extends MEStorageMenu {

    public static final MenuType<FactoryStorageMenu> TYPE = MenuTypeBuilder
            .create(FactoryStorageMenu::new, ITerminalHost.class)
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "factory_storage"));

    public FactoryStorageMenu(int id, Inventory playerInventory, ITerminalHost host) {
        super(TYPE, id, playerInventory, host);
        if(host instanceof com.covalent.ifn.block.FactoryRouterBlockEntity router)
            router.rememberTerminal(playerInventory.player,TYPE);
    }
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return super.stillValid(player) && com.covalent.ifn.terminal.RemoteFactoryLocator.valid(this,player);
    }
}
