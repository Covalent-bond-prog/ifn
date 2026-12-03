package com.covalent.ifn.client;

import appeng.client.gui.me.items.CraftingTermScreen;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.menu.FactoryCraftingMenu;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class FactoryCraftingScreen extends CraftingTermScreen<FactoryCraftingMenu> {

    public FactoryCraftingScreen(FactoryCraftingMenu menu, Inventory playerInventory, Component title,
                                 ScreenStyle style) {
        super(menu, playerInventory, title, style);
        addToLeftToolbar(new TerminalSwitchButton(menu, FactoryTerminalMode.CRAFTING));
    }
}
