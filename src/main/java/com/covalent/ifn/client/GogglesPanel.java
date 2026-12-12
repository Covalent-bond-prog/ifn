package com.covalent.ifn.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

public final class GogglesPanel {

    public static final int WIDTH = 176;
    private static final int PADDING = 4;
    private static final int TITLE_HEIGHT = 16;
    private static final int ROW_HEIGHT = 10;
    private static final int VALUE_X = 44;
    private static final int BAR_X = 34;
    private static final int BAR_WIDTH = 52;
    private static final int BAR_HEIGHT = 4;

    private static final int BG = 0x990B1119;
    private static final int BORDER = 0xCC3B4558;
    private static final int TITLE = 0xFFF2F4F8;
    private static final int LABEL = 0xFF9AA6B8;
    private static final int VALUE = 0xFFE6EAF2;
    private static final int MUTED = 0xFF7C8798;
    private static final int BAR_BG = 0xFF1E242E;
    private static final int BAR_SHADOW = 0x99000000;

    public record Row(String label, String value, Float ratio, int color) {
        public static Row bar(String label, String value, double ratio, int color) {
            return new Row(label, value, (float) Math.max(0.0, Math.min(1.0, ratio)), color);
        }

        public static Row text(String label, String value) {
            return new Row(label, value, null, VALUE);
        }

        public static Row muted(String label, String value) {
            return new Row(label, value, null, MUTED);
        }
    }

    public static int height(int rowCount) {
        return PADDING + TITLE_HEIGHT + rowCount * ROW_HEIGHT + 4;
    }

    public static void draw(GuiGraphics graphics, Font font, int x, int y, ItemStack icon, String title,
                            List<Row> rows) {
        int height = height(rows.size());
        int width = WIDTH;

        fillRounded(graphics, x, y, width, height, 2, BORDER);
        fillRounded(graphics, x + 1, y + 1, width - 2, height - 2, 2, BG);

        int textX = x + PADDING;
        if (!icon.isEmpty()) {
            graphics.renderItem(icon, x + 3, y + 3);
            textX += 16;
        }
        graphics.drawString(font, title, textX, y + 5, TITLE, true);

        int separatorY = y + PADDING + TITLE_HEIGHT - 2;
        graphics.fill(x + 4, separatorY, x + width - 4, separatorY + 1, 0x33FFFFFF);

        int rowY = y + PADDING + TITLE_HEIGHT;
        for (Row row : rows) {
            if (row.ratio() != null) {
                drawBarRow(graphics, font, x, rowY, row);
            } else {
                drawTextRow(graphics, font, x, rowY, row);
            }
            rowY += ROW_HEIGHT;
        }
    }

    private static void drawBarRow(GuiGraphics graphics, Font font, int x, int y, Row row) {
        graphics.drawString(font, row.label(), x + PADDING, y + 1, LABEL, true);

        int barX = x + BAR_X;
        int barY = y + 3;
        graphics.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, BAR_SHADOW);
        graphics.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, BAR_BG);
        int filled = Math.round(BAR_WIDTH * row.ratio());
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, row.color());
            graphics.fill(barX, barY, barX + filled, barY + 1, brighten(row.color()));
        }

        String value = fit(font, row.value(), WIDTH - BAR_X - BAR_WIDTH - 4 - PADDING);
        graphics.drawString(font, value, x + WIDTH - PADDING - font.width(value), y + 1, VALUE, true);
    }

    private static void drawTextRow(GuiGraphics graphics, Font font, int x, int y, Row row) {
        graphics.drawString(font, row.label(), x + PADDING, y + 1, LABEL, true);
        String label = row.label();
        int labelWidth = font.width(label);
        int valueX = x + Math.max(VALUE_X, PADDING + labelWidth + 6);
        String value = fit(font, row.value(), x + WIDTH - PADDING - valueX);
        graphics.drawString(font, value, valueX, y + 1, row.color(), true);
    }

    private static String fit(Font font, String value, int maxWidth) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String cut = font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…")));
        return cut + "…";
    }

    private static int brighten(int color) {
        int alpha = (color >>> 24) & 0xFF;
        int red = Math.min(255, ((color >>> 16) & 0xFF) + 40);
        int green = Math.min(255, ((color >>> 8) & 0xFF) + 40);
        int blue = Math.min(255, (color & 0xFF) + 40);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static void fillRounded(GuiGraphics graphics, int x, int y, int width, int height, int radius, int color) {
        graphics.fill(x + radius, y, x + width - radius, y + height, color);
        graphics.fill(x, y + radius, x + radius, y + height - radius, color);
        graphics.fill(x + width - radius, y + radius, x + width, y + height - radius, color);
    }


    public static String bytes(long value) {
        if (value >= 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f MB", value / 1048576.0);
        }
        if (value >= 1024L) {
            return String.format(Locale.ROOT, "%.1f KB", value / 1024.0);
        }
        return value + " B";
    }

    public static int memoryColor(double ratio) {
        return ratio >= 0.85 ? 0xFFE06C5A : (ratio >= 0.7 ? 0xFFE0A23C : 0xFF5AA9E6);
    }

    public static int cpuColor(double ratio) {
        return ratio >= 0.85 ? 0xFFE06C5A : (ratio >= 0.6 ? 0xFFE0A23C : 0xFF6FBF73);
    }

    public static int storageColor(double ratio) {
        return ratio >= 0.9 ? 0xFFE06C5A : 0xFFD9A441;
    }

    private GogglesPanel() {
    }
}
