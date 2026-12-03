package com.covalent.ifn.client;

import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.menu.FactoryStorageMenu;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class FactoryStorageScreen extends MEStorageScreen<FactoryStorageMenu> {

    public FactoryStorageScreen(FactoryStorageMenu menu, Inventory playerInventory, Component title,
                                ScreenStyle style) {
        super(menu, playerInventory, title, style);
        addToLeftToolbar(new TerminalSwitchButton(menu, FactoryTerminalMode.STORAGE));
    }
}
