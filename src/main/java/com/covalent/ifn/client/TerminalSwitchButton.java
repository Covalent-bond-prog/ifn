package com.covalent.ifn.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.IconButton;
import appeng.menu.AEBaseMenu;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

public class TerminalSwitchButton extends IconButton {
    private final Component label;

    public TerminalSwitchButton(AEBaseMenu menu, FactoryTerminalMode current) {
        super(button -> {
            if (menu instanceof com.covalent.ifn.menu.FactoryLoomShellMenu shell && shell.domainTerminal()) {
                shell.openMeStorage();
            } else if (menu instanceof com.covalent.ifn.menu.FactoryStorageMenu storage
                    && storage.getTarget() instanceof com.covalent.ifn.block.DomainTerminalBlockEntity) {
                storage.openDomainShell();
            } else if(menu.getLocator() instanceof com.covalent.ifn.terminal.RemoteFactoryLocator
                    || menu instanceof com.covalent.ifn.menu.FactoryLoomShellMenu shell && shell.wireless() && shell.remoteConnected){
                TerminalSelectScreen.open(null);
            }else if (menu.getTarget() instanceof BlockEntity be) {
                TerminalSelectScreen.open(be.getBlockPos());
            }
        });
        if (menu instanceof com.covalent.ifn.menu.FactoryLoomShellMenu shell && shell.domainTerminal())
            label = Component.translatable("ifn.domain_terminal.open_me");
        else if (menu.getTarget() instanceof com.covalent.ifn.block.DomainTerminalBlockEntity)
            label = Component.translatable("ifn.terminal.switch",FactoryTerminalMode.LOOM_SHELL.displayName());
        else label = Component.translatable("ifn.terminal.switch",current.displayName());
    }

    @Override
    protected Icon getIcon() {
        return Icon.ARROW_RIGHT;
    }

    @Override
    public List<Component> getTooltipMessage() {
        return List.of(label);
    }
}
