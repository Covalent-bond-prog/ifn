package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.block.MemorySlotBlockEntity;
import com.covalent.ifn.item.MemoryCardItem;
import com.covalent.ifn.menu.MemorySlotMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public class MemorySlotScreen extends AEBaseScreen<MemorySlotMenu> {

    private static final int WIDTH = 195;
    private static final int HEIGHT = 214;

    private static final int SLOT_X = 12;
    private static final int SLOT_Y = 26;
    private static final int SLOT_STEP = 18;
    private static final int SLOT_FRAME = 18;

    private static final int INV_X = 8;
    private static final int INV_Y = 130;
    private static final int HOTBAR_Y = 188;

    private static final int DASH_X = 62;
    private static final int DASH_Y = 18;
    private static final int DASH_W = 126;
    private static final int DASH_H = 100;

    private static final int PANEL = 0xFFC6C6CE;
    private static final int PANEL_BORDER = 0xFF5A5A64;
    private static final int SLOT_BORDER = 0xFF373737;
    private static final int SLOT_INNER = 0xFF8B8B8B;
    private static final int SLOT_HIGHLIGHT = 0xFFC6C6C6;
    private static final int TEXT = 0xFF413F54;
    private static final int MUTED = 0xFF878FA5;
    private static final int ACCENT = 0xFF4A7FB5;
    private static final int PURPLE = 0xFF6B4A9A;
    private static final int BAR_BG = 0xFF9A9AA3;
    private static final int CAPACITY = 0xFF4A7FB5;
    private static final int IO = 0xFFC9A24A;
    private static final int WARN = 0xFFB84A3A;

    public MemorySlotScreen(MemorySlotMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    @Override
    protected boolean shouldAddToolbar() {
        return false;
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        setTextContent("dialog_title", this.getTitle());
    }

    @Override
    public void drawBG(GuiGraphics graphics, int offsetX, int offsetY, int mouseX, int mouseY, float partialTicks) {
        super.drawBG(graphics, offsetX, offsetY, mouseX, mouseY, partialTicks);
        drawSlotFrames(graphics, offsetX, offsetY);
        drawDashboard(graphics, offsetX, offsetY);
    }

    private void drawSlotFrames(GuiGraphics graphics, int x, int y) {
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                frame(graphics, x + SLOT_X + col * SLOT_STEP - 1, y + SLOT_Y + row * SLOT_STEP - 1, SLOT_FRAME);
            }
        }

        graphics.drawString(this.font, Component.translatable("container.inventory"), x + INV_X, y + 120, MUTED, false);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                frame(graphics, x + INV_X + col * SLOT_STEP - 1, y + INV_Y + row * SLOT_STEP - 1, SLOT_FRAME);
            }
        }
        for (int col = 0; col < 9; col++) {
            frame(graphics, x + INV_X + col * SLOT_STEP - 1, y + HOTBAR_Y - 1, SLOT_FRAME);
        }
    }

    private static void frame(GuiGraphics graphics, int x, int y, int size) {
        graphics.fill(x, y, x + size, y + size, SLOT_BORDER);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, SLOT_INNER);
        graphics.fill(x + 1, y + 1, x + size - 1, y + 2, SLOT_HIGHLIGHT);
    }

    private void drawDashboard(GuiGraphics graphics, int x, int y) {
        int dx = x + DASH_X;
        int dy = y + DASH_Y;

        graphics.fill(dx, dy, dx + DASH_W, dy + DASH_H, PANEL_BORDER);
        graphics.fill(dx + 1, dy + 1, dx + DASH_W - 1, dy + DASH_H - 1, PANEL);
        graphics.fill(dx + 4, dy, dx + DASH_W - 4, dy + 1, PURPLE);
        graphics.drawString(this.font, Component.translatable("gui.ifn.memory.status"), dx + 5, dy + 4, TEXT, false);

        Stats stats = stats();

        graphics.drawString(this.font, Component.translatable("gui.ifn.memory.capacity"), dx + 5, dy + 15, MUTED, false);
        drawBar(graphics, dx + 5, dy + 24, DASH_W - 10, 5,
                stats.total <= 0 ? 0.0 : (double) stats.used / stats.total,
                stats.total <= 0 ? 0xFFB0B0B8 : (stats.used >= stats.total * 0.85 ? WARN : CAPACITY));
        graphics.drawString(this.font, GogglesPanel.bytes(stats.used) + " / " + GogglesPanel.bytes(stats.total),
                dx + 5, dy + 29, TEXT, false);

        graphics.drawString(this.font, Component.translatable("gui.ifn.memory.io"), dx + 5, dy + 40, MUTED, false);
        drawBar(graphics, dx + 5, dy + 49, DASH_W - 10, 5, stats.io / 1024.0, IO);
        graphics.drawString(this.font, stats.io + " /tick", dx + 5, dy + 54, TEXT, false);

        graphics.drawString(this.font, Component.translatable("gui.ifn.memory.cards"), dx + 5, dy + 65, MUTED, false);
        for (int i = 0; i < MemorySlotBlockEntity.SLOT_COUNT; i++) {
            boolean filled = this.getMenu().getSlot(i).getItem().getItem() instanceof MemoryCardItem;
            graphics.fill(dx + 42 + i * 10, dy + 65, dx + 48 + i * 10, dy + 71,
                    filled ? PURPLE : 0xFFB0B0B8);
        }
        graphics.drawString(this.font, stats.cards + " / " + MemorySlotBlockEntity.SLOT_COUNT,
                dx + 82, dy + 65, TEXT, false);

        graphics.drawString(this.font, Component.translatable("gui.ifn.memory.board"), dx + 5, dy + 76, PURPLE, false);
        graphics.drawString(this.font, Component.translatable("gui.ifn.memory.free", GogglesPanel.bytes(stats.free)),
                dx + 5, dy + 87, MUTED, false);
    }

    private static void drawBar(GuiGraphics graphics, int x, int y, int width, int height,
                                double ratio, int color) {
        graphics.fill(x, y, x + width, y + height, BAR_BG);
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        int filled = (int) Math.round(width * clamped);
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + height, color);
            graphics.fill(x, y, x + filled, y + 1, brighten(color));
        }
    }

    private static int brighten(int color) {
        int alpha = (color >>> 24) & 0xFF;
        int red = Math.min(255, ((color >>> 16) & 0xFF) + 40);
        int green = Math.min(255, ((color >>> 8) & 0xFF) + 40);
        int blue = Math.min(255, (color & 0xFF) + 40);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private record Stats(long total, long used, int io, int cards, long free) {
    }

    private Stats stats() {
        long total = com.covalent.ifn.factory.FactoryNumbers.ONBOARD_BYTES;
        int io = 0;
        int cards = 0;
        for (int slot = 0; slot < MemorySlotBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = this.getMenu().getSlot(slot).getItem();
            if (stack.getItem() instanceof MemoryCardItem card) {
                total += card.capacityBytes();
                io += card.ioPerTick();
                cards++;
            }
        }
        long used = Math.min(getMenu().usedBytes, total);
        return new Stats(total, used, io, cards, Math.max(0L, total - used));
    }
}
