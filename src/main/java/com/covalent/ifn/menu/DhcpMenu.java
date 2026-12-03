package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.DhcpBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class DhcpMenu extends AEBaseMenu {

    public static final MenuType<DhcpMenu> TYPE = MenuTypeBuilder
            .create(DhcpMenu::new, DhcpBlockEntity.class)
            .withMenuTitle(host -> Component.translatable("block.ifn.network_dhcp"))
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "dhcp"));

    private final DhcpBlockEntity host;

    public DhcpMenu(MenuType<DhcpMenu> type, int id, Inventory playerInventory, DhcpBlockEntity host) {
        super(type, id, playerInventory, host);
        this.host = host;
    }

    public DhcpBlockEntity getHost() {
        return host;
    }
}
