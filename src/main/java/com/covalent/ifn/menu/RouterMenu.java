package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class RouterMenu extends AEBaseMenu {

    public static final MenuType<RouterMenu> TYPE = MenuTypeBuilder
            .create(RouterMenu::new, NetworkRouterBlockEntity.class)
            .withMenuTitle(host -> host.getBlockState().getBlock().getName())
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "router"));

    private final NetworkRouterBlockEntity host;

    public RouterMenu(MenuType<RouterMenu> type, int id, Inventory playerInventory, NetworkRouterBlockEntity host) {
        super(type, id, playerInventory, host);
        this.host = host;
    }

    public NetworkRouterBlockEntity getHost() {
        return host;
    }
}
