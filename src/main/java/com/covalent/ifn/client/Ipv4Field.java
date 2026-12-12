package com.covalent.ifn.client;

import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.net.DeviceAddress;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class Ipv4Field extends AbstractWidget {
    private final EditBox[] octets = new EditBox[4];
    private final Font font;
    private final int textColor, focusColor;
    private final Consumer<String> changed;
    private Consumer<String> subnetPaste;
    private int current;
    private boolean loading;
    private boolean advancedAfterThirdDigit;

    Ipv4Field(ScreenStyle style, Font font, int x, int y, int width, Component label,
              String value, Consumer<String> changed) {
        super(x, y, width, 16, label);
        this.font = font;
        this.changed = changed;
        textColor = style.getColor(PaletteColor.TEXTFIELD_TEXT).toARGB();
        focusColor = style.getColor(PaletteColor.SELECTION_COLOR).toARGB();
        for (int i = 0; i < 4; i++) {
            int left = start(i);
            var box = new EditBox(font, left, y + 4, start(i + 1) - left - 3, 10, label);
            box.setBordered(false);
            box.setTextColor(textColor);
            box.setMaxLength(3);
            box.setFilter(Ipv4Field::validOctetDraft);
            box.setResponder(s -> { if (!loading) changed.accept(getValue()); });
            octets[i] = box;
        }
        load(value);
    }

    static boolean validOctetDraft(String s) {
        return s.isEmpty() || s.length() <= 3 && s.chars().allMatch(c -> c >= '0' && c <= '9')
                && Integer.parseInt(s) <= 255;
    }

    private int start(int index) { return getX() + 3 + (width - 4) * index / 4; }

    String getValue() {
        String value = String.join(".", octets[0].getValue(), octets[1].getValue(),
                octets[2].getValue(), octets[3].getValue());
        return value.equals("...") ? "" : value;
    }

    boolean complete() {
        for (var box : octets) if (box.getValue().isEmpty()) return false;
        return true;
    }

    void setValue(String value) {
        load(value);
        changed.accept(getValue());
    }

    private void load(String value) {
        String[] parts = value.split("\\.", -1);
        loading = true;
        for (int i = 0; i < 4; i++) octets[i].setValue(i < parts.length ? parts[i] : "");
        loading = false;
        advancedAfterThirdDigit = false;
    }

    void onSubnetPaste(Consumer<String> listener) { subnetPaste = listener; }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        octets[current].setFocused(focused);
        if (!focused) advancedAfterThirdDigit = false;
    }

    private void select(int index) {
        octets[current].setFocused(false);
        current = index;
        var box = octets[index];
        box.setFocused(true);
        box.moveCursorToEnd(false);
        box.setHighlightPos(0);
    }

    @Override public void onClick(double x, double y) {
        advancedAfterThirdDigit = false;
        int index = 0;
        while (index < 3 && x >= start(index + 1) - 2) index++;
        select(index);
        octets[index].mouseClicked(x, octets[index].getY() + 2, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    @Override public boolean charTyped(char ch, int modifiers) {
        if (!isFocused()) return false;
        var box = octets[current];
        if (ch == '.' || ch == ' ') {
            if (!advancedAfterThirdDigit && !box.getValue().isEmpty() && current < 3) select(current + 1);
            advancedAfterThirdDigit = false;
        } else if (ch >= '0' && ch <= '9') {
            advancedAfterThirdDigit = false;
            box.charTyped(ch, modifiers);
            if (box.getValue().length() == 3 && box.getCursorPosition() == 3 && current < 3) {
                select(current + 1);
                advancedAfterThirdDigit = true;
            }
        }
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!isFocused()) return false;
        var box = octets[current];
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_TAB) return false;
        if (Screen.isPaste(key)) {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard().strip();
            if (subnetPaste != null && clip.contains("/")) subnetPaste.accept(clip);
            else if (clip.contains(".")) {
                try {
                    setValue(DeviceAddress.text(DeviceAddress.parse(clip)));
                    select(3);
                } catch (IllegalArgumentException ignored) { }
            } else if (!clip.isEmpty() && validOctetDraft(clip)) box.insertText(clip);
            return true;
        }
        if (Screen.isCopy(key) && box.getHighlighted().isEmpty() && complete()) {
            Minecraft.getInstance().keyboardHandler.setClipboard(getValue());
            return true;
        }
        if (current > 0 && (key == GLFW.GLFW_KEY_BACKSPACE && box.getValue().isEmpty()
                || key == GLFW.GLFW_KEY_LEFT && box.getCursorPosition() == 0 && box.getHighlighted().isEmpty())) {
            select(current - 1);
            octets[current].moveCursorToEnd(false);
            return true;
        }
        if (current < 3 && key == GLFW.GLFW_KEY_RIGHT && box.getCursorPosition() == box.getValue().length()
                && box.getHighlighted().isEmpty()) {
            select(current + 1);
            return true;
        }
        return box.keyPressed(key, scan, modifiers) || key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_GRAVE_ACCENT;
    }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(getX(), getY(), getRight(), getBottom(), isFocused() ? focusColor : 0xff777585);
        g.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, 0xff34323e);
        for (int i = 0; i < 4; i++) {
            octets[i].render(g, mouseX, mouseY, partial);
            if (i > 0) g.drawString(font, ".", start(i) - 4, getY() + 4, textColor, false);
        }
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.translatable("gui.ifn.ipv4.octet",
                getMessage(), getValue(), current + 1));
    }
}
