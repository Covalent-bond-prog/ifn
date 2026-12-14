package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import appeng.blockentity.AEBaseBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class DhcpMenu extends AEBaseMenu {

    public static final MenuType<DhcpMenu> TYPE = MenuTypeBuilder
            .create(DhcpMenu::new, AEBaseBlockEntity.class)
            .withMenuTitle(host -> Component.translatable("block.ifn.network_dhcp"))
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "dhcp"));

    private final AEBaseBlockEntity host;

    public DhcpMenu(MenuType<DhcpMenu> type, int id, Inventory playerInventory, AEBaseBlockEntity host) {
        super(type, id, playerInventory, host);
        this.host = host;
    }

    public AEBaseBlockEntity getHost() {
        return host;
    }
}
