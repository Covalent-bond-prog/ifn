package com.covalent.ifn.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class AeStyles {
    public static final int BG = 0xFFC6C6C6;
    public static final int LIGHT = 0xFFFFFFFF;
    public static final int DARK = 0xFF555555;
    public static final int INNER = 0xFF8B8B8B;
    public static final int TEXT = 0x404040;

    public static void panel(GuiGraphics graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, BG);
        graphics.fill(x, y, x + w, y + 1, LIGHT);
        graphics.fill(x, y, x + 1, y + h, LIGHT);
        graphics.fill(x, y + h - 1, x + w, y + h, DARK);
        graphics.fill(x + w - 1, y, x + w, y + h, DARK);
        graphics.fill(x + 1, y + 1, x + w - 1, y + 2, INNER);
        graphics.fill(x + 1, y + 1, x + 2, y + h - 1, INNER);
        graphics.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, LIGHT);
        graphics.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, LIGHT);
    }

    public static void inset(GuiGraphics graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFE8E8E8);
        graphics.fill(x + 1, y + 1, x + w - 1, y + 2, INNER);
        graphics.fill(x + 1, y + 1, x + 2, y + h - 1, INNER);
    }

    public static void button(GuiGraphics graphics, int x, int y, int w, int h, boolean hovered) {
        int base = hovered ? 0xFFD8D8D8 : BG;
        graphics.fill(x, y, x + w, y + h, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, base);
        graphics.fill(x + 1, y + 1, x + w - 1, y + 2, LIGHT);
        graphics.fill(x + 1, y + 1, x + 2, y + h - 1, LIGHT);
        graphics.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, DARK);
        graphics.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, DARK);
    }

    public static class AeButton extends Button {
        public AeButton(int x, int y, int w, int h, Component message, OnPress onPress) {
            super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            button(graphics, getX(), getY(), width, height, isHoveredOrFocused());
            graphics.drawCenteredString(Minecraft.getInstance().font, getMessage(),
                    getX() + width / 2, getY() + (height - 8) / 2, TEXT);
        }
    }

    private AeStyles() {
    }
}
