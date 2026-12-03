package com.covalent.ifn.client;

import appeng.client.gui.me.items.PatternEncodingTermScreen;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.menu.FactoryPatternMenu;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class FactoryPatternScreen extends PatternEncodingTermScreen<FactoryPatternMenu> {

    public FactoryPatternScreen(FactoryPatternMenu menu, Inventory playerInventory, Component title,
                                ScreenStyle style) {
        super(menu, playerInventory, title, style);
        addToLeftToolbar(new TerminalSwitchButton(menu, FactoryTerminalMode.PATTERN_ENCODING));
    }
}
