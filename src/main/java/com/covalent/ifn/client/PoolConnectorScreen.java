package com.covalent.ifn.client;

import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.menu.PoolConnectorMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.world.entity.player.Inventory;

public class PoolConnectorScreen extends PoolScreen<PoolConnectorMenu> {
    private final ItemStack controllerIcon = new ItemStack(IfnBlocks.POOL_CONTROLLER.get());
    private final ItemStack connectorIcon;

    public PoolConnectorScreen(PoolConnectorMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
        connectorIcon = new ItemStack(menu.getHost().getBlockState().getBlock());
        widgets.add("upgrades", new appeng.client.gui.widgets.UpgradesPanel(
                menu.getSlots(appeng.menu.SlotSemantics.UPGRADE), () -> {
                    if (!com.covalent.ifn.pool.PoolConnectorBlockEntity.bridgeCardAvailable()) {
                        return java.util.List.of(Component.translatable("gui.ifn.pool.bridge_provider"));
                    }
                    return appeng.api.upgrades.Upgrades.getTooltipLinesForMachine(menu.getHost().getBlockState().getBlock());
                }));
    }

    @Override
    protected void drawHost(GuiGraphics g) {
        text(g, label("controller"), 10, 26, 75, DIM);
        text(g, label("connector"), 94, 26, 72, DIM);
        g.renderItem(controllerIcon, 15, 39);
        g.renderItem(connectorIcon, 129, 39);
        int color = menu.state.equals("online") || menu.state.equals("full") ? ORANGE : IDLE;
        g.fill(36, 45, 122, 48, 0xff302c35);
        g.fill(36, 46, 122, 47, color);
        g.fill(36, 44, 38, 49, color);
        g.fill(120, 44, 122, 49, color);
        g.fill(9, 59, 168, 60, 0xff645b6b);
        text(g, label("port"), 12, 69, 129, DIM);
        if (!menu.slots.get(1).isActive()) {
            g.fill(149, 64, 165, 80, 0xff403b47);
            g.fill(154, 71, 160, 72, IDLE);
        }
        text(g, label("devices"), 180, 27, 55, DIM);
        text(g, Component.literal(Integer.toString(menu.members)), 180, 40, 55, LIGHT);
        g.fill(180, 52, 234, 53, 0xff504957);
        text(g, label("mode"), 180, 57, 55, DIM);
        text(g, label(menu.binding), 180, 70, 55, ORANGE);
        Component quantum = menu.quantumState == 0 ? label("install_bridge") : quantumText(menu.quantumState, menu.slots.get(0).hasItem());
        network(g, menu.state, menu.address, quantum, menu.used, menu.capacity);
    }
}
