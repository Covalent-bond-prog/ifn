package com.covalent.ifn.client;

import appeng.client.gui.style.BackgroundGenerator;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.ITooltip;
import com.covalent.ifn.IfnMod;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AeUi {

    private static final ResourceLocation VERTICAL_BUTTONS =
            ResourceLocation.fromNamespaceAndPath("ae2", "vertical_buttons_bg");

    private static final Map<String, ScreenStyle> STYLES = new HashMap<>();

    public static ScreenStyle style(String path) {
        return style(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, path));
    }

    public static ScreenStyle style(ResourceLocation id) {
        return STYLES.computeIfAbsent(id.toString(), key -> load(id));
    }

    private static ScreenStyle load(ResourceLocation id) {
        try (BufferedReader reader = Minecraft.getInstance().getResourceManager().openAsReader(id)) {
            JsonObject json = ScreenStyle.GSON.fromJson(reader, JsonObject.class);
            ScreenStyle style = ScreenStyle.GSON.fromJson(json, ScreenStyle.class);
            style.validate();
            return style;
        } catch (Exception e) {
            throw new RuntimeException( "Cannot load screen style " + id + "：" + e.getMessage(), e);
        }
    }

    public static void drawWindow(GuiGraphics graphics, ScreenStyle style, int x, int y) {
        var background = style.getGeneratedBackground();
        if (background != null) {
            BackgroundGenerator.draw(background.getWidth(), background.getHeight(), graphics, x, y);
        }
    }

    public static void drawVerticalBar(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.blitSprite(VERTICAL_BUTTONS, x, y, width, height);
    }

    public static void drawTooltips(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof ITooltip tooltip) || !(child instanceof AbstractWidget widget)
                    || !widget.visible || !tooltip.isTooltipAreaVisible()) {
                continue;
            }
            Rect2i area = tooltip.getTooltipArea();
            if (mouseX < area.getX() || mouseY < area.getY()
                    || mouseX >= area.getX() + area.getWidth() || mouseY >= area.getY() + area.getHeight()) {
                continue;
            }
            List<Component> lines = tooltip.getTooltipMessage();
            if (!lines.isEmpty()) {
                graphics.renderComponentTooltip(Minecraft.getInstance().font, lines, mouseX, mouseY);
            }
        }
    }

    private AeUi() {
    }
}
