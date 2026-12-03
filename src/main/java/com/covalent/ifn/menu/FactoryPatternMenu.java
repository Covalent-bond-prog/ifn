package com.covalent.ifn.menu;

import appeng.helpers.IPatternTerminalMenuHost;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.me.items.PatternEncodingTermMenu;
import com.covalent.ifn.IfnMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class FactoryPatternMenu extends PatternEncodingTermMenu {

    public static final MenuType<FactoryPatternMenu> TYPE = MenuTypeBuilder
            .create(FactoryPatternMenu::new, IPatternTerminalMenuHost.class)
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "factory_pattern"));

    public FactoryPatternMenu(int id, Inventory playerInventory, IPatternTerminalMenuHost host) {
        super(TYPE, id, playerInventory, host, true);
        if(host instanceof com.covalent.ifn.block.FactoryRouterBlockEntity router)
            router.rememberTerminal(playerInventory.player,TYPE);
    }
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return super.stillValid(player) && com.covalent.ifn.terminal.RemoteFactoryLocator.valid(this,player);
    }
}
