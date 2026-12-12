package com.covalent.ifn.client;

import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.menu.PoolControllerMenu;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class PoolControllerScreen extends PoolScreen<PoolControllerMenu> {
    public PoolControllerScreen(PoolControllerMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
    }

    @Override
    protected void drawHost(GuiGraphics g) {
        text(g, label("link_cards"), 9, 24, 155, DIM);
        text(g, label("singularities"), 9, 56, 155, DIM);
        for (int column = 0; column < 9; column++) {
            int x = 9 + column * 18;
            boolean card = menu.slots.get(column).hasItem();
            boolean enabled = menu.slots.get(column + 9).isActive();
            int group = ethernetGroup(column);
            if (group != 0) {
                int color = java.awt.Color.HSBtoRGB(group * 0.618034f % 1f, 0.42f, 1f);
                g.fill(x + 2, 51, x + 6, 54, color);
                g.fill(x + 6, 52, x + 10, 53, color);
                g.fill(x + 10, 51, x + 14, 54, color);
            } else g.fill(x, 52, x + 16, 53, card ? ORANGE : IDLE);
            if (!enabled) {
                g.fill(x, 67, x + 16, 83, 0xff403b47);
                g.fill(x + 5, 74, x + 11, 75, IDLE);
            }
        }
        text(g, label("bound"), 180, 27, 55, DIM);
        text(g, Component.literal(menu.bound + " / 9"), 180, 40, 55, LIGHT);
        g.fill(180, 52, 234, 53, 0xff504957);
        text(g, label("online"), 180, 57, 55, DIM);
        text(g, Component.literal(Integer.toString(menu.members)), 180, 70, 55, ORANGE);

        int slot = hoveredSlot == null ? -1 : hoveredSlot.index;
        slot = slot >= 0 && slot < 18 ? slot % 9 : -1;
        if (slot < 0 || state(slot) == 0 && ethernetGroup(slot) == 0) {
            slot = 0;
            while (slot < 9 && state(slot) == 0) slot++;
        }
        Component quantum = label("select_slot");
        if (slot < 9) {
            var mode = PoolControllerBlockEntity.detectModePublic(menu.slots.get(slot).getItem());
            var detail = quantumText(state(slot), mode == PoolControllerBlockEntity.SlotMode.QUANTUM);
            quantum = Component.translatable("gui.ifn.pool.quantum.column", slot + 1, detail);
            int group = ethernetGroup(slot);
            if (group != 0) quantum = quantum.copy().append(Component.translatable("gui.ifn.pool.dashboard.ethernet", group));
        }
        network(g, menu.state, menu.address, quantum, menu.used, menu.capacity);
    }

    private int state(int column) {
        return (menu.quantumStates >> (3 * column)) & 7;
    }

    private int ethernetGroup(int column) {
        return (int) (menu.ethernetGroups >>> (4 * column)) & 15;
    }
}
