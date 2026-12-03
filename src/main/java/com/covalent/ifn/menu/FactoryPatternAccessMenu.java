package com.covalent.ifn.menu;

import appeng.api.storage.IPatternAccessTermMenuHost;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.PatternAccessTermMenu;
import com.covalent.ifn.IfnMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class FactoryPatternAccessMenu extends PatternAccessTermMenu {

    public static final MenuType<FactoryPatternAccessMenu> TYPE = MenuTypeBuilder
            .create(FactoryPatternAccessMenu::new, IPatternAccessTermMenuHost.class)
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "factory_pattern_access"));

    public FactoryPatternAccessMenu(int id, Inventory playerInventory, IPatternAccessTermMenuHost host) {
        super(TYPE, id, playerInventory, host, true);
        if(host instanceof com.covalent.ifn.block.FactoryRouterBlockEntity router)
            router.rememberTerminal(playerInventory.player,TYPE);
    }
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return super.stillValid(player) && com.covalent.ifn.terminal.RemoteFactoryLocator.valid(this,player);
    }
}
