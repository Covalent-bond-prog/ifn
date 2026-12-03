package com.covalent.ifn.client;

import appeng.client.gui.me.patternaccess.PatternAccessTermScreen;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.menu.FactoryPatternAccessMenu;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class FactoryPatternAccessScreen extends PatternAccessTermScreen<FactoryPatternAccessMenu> {

    public FactoryPatternAccessScreen(FactoryPatternAccessMenu menu, Inventory playerInventory, Component title,
                                      ScreenStyle style) {
        super(menu, playerInventory, title, style);
        addToLeftToolbar(new TerminalSwitchButton(menu, FactoryTerminalMode.PATTERN_ACCESS));
    }
}
