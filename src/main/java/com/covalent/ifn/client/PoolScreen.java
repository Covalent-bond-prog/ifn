package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.ScreenStyle;
import appeng.menu.AEBaseMenu;
import com.mojang.math.Axis;
import com.covalent.ifn.pool.PoolQuantumLink;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.Locale;

abstract class PoolScreen<M extends AEBaseMenu> extends AEBaseScreen<M> {
    private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath("ifn", "textures/gui/pool_host.png");
    protected static final int DIM = 0xffc7b8cf, LIGHT = 0xfffcf1e4, ORANGE = 0xffffa051;
    protected static final int IDLE = 0xff7e7183;
    PoolScreen(M menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
    }

    protected Component quantumText(int state, boolean hasBridgeCard) {
        var value = PoolQuantumLink.State.values()[state];
        if (value == PoolQuantumLink.State.INCOMPLETE) {
            return label(hasBridgeCard ? "insert_singularity" : "insert_bridge");
        }
        return Component.translatable("gui.ifn.pool.quantum." + value.name().toLowerCase(Locale.ROOT));
    }

    protected static Component label(String key) {
        return Component.translatable("gui.ifn.pool.dashboard." + key);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        setTextContent("dialog_title", getTitle());
    }

    protected abstract void drawHost(GuiGraphics graphics);

    protected void text(GuiGraphics g, Component label, int x, int y, int width, int color) {
        float scale = Math.min(1f, (float) width / Math.max(1, font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    protected void network(GuiGraphics g, String state, String address, Component quantum, long used, long capacity) {
        boolean online = state.equals("online") || state.equals("full");
        int lamp = online ? ORANGE : IDLE;
        g.fill(231, 6, 237, 10, 0xff64576a);
        g.fill(232, 6, 236, 9, lamp);
        g.fill(10, 96, 13, 99, lamp);
        text(g, Component.translatable("gui.ifn.pool.state." + state), 16, 93, 96, LIGHT);
        text(g, Component.translatable("gui.ifn.pool.address", address.isEmpty()
                ? Component.translatable("gui.ifn.pool.unassigned") : address), 113, 93, 120, DIM);
        text(g, quantum, 10, 107, 224, DIM);
        drawOccupancy(g, used, capacity, online);
    }

    private void drawOccupancy(GuiGraphics g, long used, long capacity, boolean online) {
        centered(g, label("usage"), 127, DIM);
        boolean measured = online && capacity > 0;
        int tenths = measured ? (int) Math.round(1000.0 * used / capacity) : 0;
        if (measured) {
            float fraction = Math.clamp((float) used / capacity, 0.0f, 1.0f);
            g.pose().pushPose();
            g.pose().translate(207.5f, 162.5f, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(180.0f * fraction));
            g.fill(-21, -1, 2, 1, ORANGE);
            g.fill(-21, -1, -18, 0, 0xffffe5b2);
            g.pose().popPose();
            g.fill(205, 160, 210, 165, 0xff887987);
            g.fill(206, 161, 209, 164, ORANGE);
        }
        Component value = Component.literal(measured
                ? tenths / 10 + (tenths % 10 == 0 ? "" : "." + tenths % 10) + "%" : "—");
        centered(g, value, 168, measured ? ORANGE : DIM);
        text(g, Component.literal(used + " / " + capacity), 180, 181, 55, LIGHT);
        text(g, label("available"), 180, 196, 32, DIM);
        String remaining = Long.toString(online ? Math.max(0, capacity - used) : 0);
        text(g, Component.literal(remaining), 206, 196, 30, LIGHT);
    }

    private void centered(GuiGraphics g, Component label, int y, int color) {
        g.drawCenteredString(font, label, 207, y, color);
    }

    @Override
    public void drawBG(GuiGraphics graphics, int x, int y, int mouseX, int mouseY, float partialTick) {
        super.drawBG(graphics, x, y, mouseX, mouseY, partialTick);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.blit(PANEL, 0, 0, 0, 0, 246, 218, 246, 218);
        drawHost(graphics);
        graphics.pose().popPose();
        drawSlotFrames(menu, graphics, x, y, imageWidth);
    }

    static void drawSlotFrames(AEBaseMenu menu, GuiGraphics graphics, int x, int y, int width) {
        for (var slot : menu.slots) {
            if (slot.isActive() && slot.x >= 0 && slot.x + 16 <= width) {
                Icon.SLOT_BACKGROUND.getBlitter().dest(x + slot.x - 1, y + slot.y - 1).blit(graphics);
            }
        }
    }
}
