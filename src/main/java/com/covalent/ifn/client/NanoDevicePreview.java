package com.covalent.ifn.client;

import com.covalent.ifn.loom.EditorDeviceInfo;
import com.covalent.ifn.mixin.NanoScreenBackground;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public final class NanoDevicePreview {
    private static final int LIGHT = 0xffeee7f2, ORANGE = 0xffff913b;

    private record Hit(int slot, float x, float y, float size) {}

    private final List<Hit> hits = new ArrayList<>();
    private EditorDeviceInfo.Device lastDevice;
    private AbstractContainerScreen<?> screen;
    private String face = "", layout = "";
    private float yaw, pitch, zoom;
    private boolean slots;
    private long transition;
    private int hover = -1;
    private static boolean initializing;

    public static boolean initializing() {
        return initializing;
    }

    void clear() {
        lastDevice = null;
        screen = null;
        layout = face = "";
        slots = false;
        hover = -1;
        hits.clear();
    }

    static boolean matches(EditorDeviceInfo.Device d, String selector) {
        return selector.equals("ip:" + d.ip())
                || selector.equals("pos:" + d.pos())
                || selector.equals("type:" + d.type())
                || selector.equals("name:" + d.name());
    }

    int hit(double x, double y) {
        for (var h : hits)
            if (x >= h.x && x < h.x + h.size && y >= h.y && y < h.y + h.size) return h.slot;
        return -1;
    }

    void hover(double x, double y) {
        hover = hit(x, y);
    }

    void rotate(double dx, double dy) {
        yaw += (float) dx * 2;
        pitch = Math.clamp(pitch + (float) dy * 2, -90, 90);
    }

    void zoom(double delta) {
        zoom = Math.clamp(zoom * (float) Math.pow(1.15, delta), .35f, 2.5f);
    }

    void draw(
            GuiGraphics g,
            Font font,
            int left,
            int top,
            int right,
            int bottom,
            int ox,
            int oy,
            EditorDeviceInfo.Device device,
            EditorDeviceInfo info,
            NanoCompletion.Context ctx,
            String value) {
        var state = Block.stateById(device.state());
        if (!device.equals(lastDevice)) {
            clear();
            lastDevice = device;
            yaw = -32;
            pitch = 22;
            zoom = 1;
        }
        boolean showSlots = ctx.mode() == NanoCompletion.Mode.SLOT;
        String direction =
                showSlots ? ctx.face() : ctx.mode() == NanoCompletion.Mode.FACE ? value : "";
        if (!face.equals(direction)) {
            face = direction;
            yaw =
                    switch (face) {
                        case "north" -> 180;
                        case "east" -> -90;
                        case "west" -> 90;
                        default -> 0;
                    };
            pitch =
                    switch (face) {
                        case "up" -> 90;
                        case "down" -> -90;
                        default -> 0;
                    };
        }
        if (showSlots != slots) {
            slots = showSlots;
            transition = Util.getMillis();
            hover = -1;
        }
        hits.clear();
        var title = state.getBlock().getName().getString() + " · " + device.ip();
        g.drawString(font, font.plainSubstrByWidth(title, right - left), left, top, LIGHT, false);
        int y = top + 11, end = bottom - 11;
        if (end <= y) return;
        g.enableScissor(ox + left, oy + y, ox + right, oy + end);
        try {
            float progress = Math.min(1f, (Util.getMillis() - transition) / 180f);
            if (!slots || progress < .5f) {
                var pose = g.pose();
                float size =
                        Math.min(right - left, end - y)
                                * .56f
                                * zoom
                                * (slots ? 1f - progress : 1f);
                g.flush();
                pose.pushPose();
                try {
                    pose.translate((left + right) / 2f, (y + end) / 2f, 65);
                    pose.scale(size, -size, size);
                    pose.mulPose(Axis.XP.rotationDegrees(pitch));
                    pose.mulPose(Axis.YP.rotationDegrees(yaw));
                    pose.translate(-.5, -.5, -.5);
                    Minecraft.getInstance()
                            .getBlockRenderer()
                            .renderSingleBlock(
                                    state,
                                    pose,
                                    g.bufferSource(),
                                    LightTexture.FULL_BRIGHT,
                                    OverlayTexture.NO_OVERLAY);
                    g.flush();
                } finally {
                    pose.popPose();
                }
            } else {
                if (!layout.equals(info.layout())) {
                    layout = info.layout();
                    screen = nativeScreen(state, device, layout);
                }
                drawSlots(
                        g,
                        left,
                        y,
                        right,
                        end,
                        ox,
                        oy,
                        info,
                        value,
                        Math.min(1f, .7f + .3f * progress));
            }
        } finally {
            g.disableScissor();
        }
        String key =
                slots
                        ? info.slots() == 0
                                ? "no_slots"
                                : nativeLayout(info) ? "native_slots" : "port_slots"
                        : "rotate";
        String caption = Component.translatable("gui.ifn.nano." + key).getString();
        if (slots && info.slots() > 0) {
            String index = hover >= 0 ? Integer.toString(hover) : value;
            if (info.slots() > EditorDeviceInfo.PAGE && !info.cells().isEmpty())
                caption =
                        (info.cells().getFirst().index() / EditorDeviceInfo.PAGE + 1)
                                + "/"
                                + Math.ceilDiv(info.slots(), EditorDeviceInfo.PAGE)
                                + " · "
                                + caption;
            caption = "#" + index + " " + caption;
        } else if (!face.isEmpty())
            caption =
                    Component.translatable("gui.ifn.nano.direction." + face).getString()
                            + " · "
                            + caption;
        g.drawString(
                font, font.plainSubstrByWidth(caption, right - left), left, end + 2, ORANGE, false);
    }

    private boolean nativeLayout(EditorDeviceInfo info) {
        if (layout.equals("inscriber")) return true;
        return screen != null
                && info.cells().stream()
                        .allMatch(
                                c ->
                                        layout.equals("mekanism")
                                                ? c.x() >= 0 && c.y() >= 0
                                                : c.guiSlot() >= 0
                                                        && c.guiSlot()
                                                                < screen.getMenu().slots.size());
    }

    private void drawSlots(
            GuiGraphics g,
            int left,
            int top,
            int right,
            int bottom,
            int ox,
            int oy,
            EditorDeviceInfo info,
            String value,
            float animation) {
        if (info.cells().isEmpty()) return;
        boolean nativeGui = nativeLayout(info);
        boolean positioned = layout.equals("mekanism") || layout.equals("inscriber");
        int width =
                nativeGui
                        ? screen == null ? 176 : screen.getXSize()
                        : 18 * Math.min(8, info.cells().size());
        int height =
                nativeGui
                        ? screen == null ? 82 : screen.getYSize() - 86
                        : 18 * ((info.cells().size() + 7) / 8);
        if (nativeGui && positioned)
            for (var c : info.cells()) height = Math.max(height, c.y() + 18);
        float scale =
                Math.min(
                                (right - left) / (float) width,
                                (bottom - top) / (float) Math.max(1, height))
                        * animation;
        float x = (left + right - width * scale) / 2f, y = (top + bottom - height * scale) / 2f;
        var pose = g.pose();
        g.enableScissor(
                ox + (int) x,
                oy + (int) y,
                ox + (int) Math.ceil(x + width * scale),
                oy + (int) Math.ceil(y + height * scale));
        pose.pushPose();
        try {
            pose.translate(x, y, 1);
            pose.scale(scale, scale, 1);
            if (nativeGui && screen != null) {
                pose.pushPose();
                try {
                    pose.translate(-screen.getGuiLeft(), -screen.getGuiTop(), 0);
                    ((NanoScreenBackground) screen).ifn$background(g, 0, -10000, -10000);
                    if (layout.equals("mekanism"))
                        for (var widget : screen.children())
                            if (widget instanceof Renderable r) r.render(g, -10000, -10000, 0);
                } finally {
                    pose.popPose();
                }
                if (layout.equals("mekanism")) {
                    pose.pushPose();
                    try {
                        pose.translate(0, 0, -400);
                        ((NanoScreenBackground) screen).ifn$labels(g, -10000, -10000);
                    } finally {
                        pose.popPose();
                    }
                }
            } else if (nativeGui) {
                g.blit(
                        ResourceLocation.fromNamespaceAndPath("ae2", "textures/guis/inscriber.png"),
                        0,
                        0,
                        0,
                        0,
                        width,
                        height);
            }
            int row = 0;
            for (var c : info.cells()) {
                int sx = row % 8 * 18 + 1, sy = row / 8 * 18 + 1;
                if (nativeGui && positioned) {
                    sx = c.x();
                    sy = c.y();
                } else if (nativeGui) {
                    var slot = screen.getMenu().slots.get(c.guiSlot());
                    sx = slot.x;
                    sy = slot.y;
                } else {
                    g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff897e91);
                    g.fill(sx, sy, sx + 16, sy + 16, 0xff443c48);
                }
                if (c.count() > 0) {
                    var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.item()));
                    var stack = new ItemStack(item, c.count());
                    g.renderItem(stack, sx, sy);
                    g.renderItemDecorations(Minecraft.getInstance().font, stack, sx, sy);
                }
                if (hover >= 0 ? c.index() == hover : Integer.toString(c.index()).equals(value)) {
                    pose.pushPose();
                    pose.translate(0, 0, 180);
                    g.fill(sx, sy, sx + 16, sy + 16, 0x66ffa044);
                    g.renderOutline(sx - 1, sy - 1, 18, 18, ORANGE);
                    pose.popPose();
                }
                hits.add(new Hit(c.index(), x + sx * scale, y + sy * scale, 16 * scale));
                row++;
            }
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static AbstractContainerScreen<?> nativeScreen(
            BlockState state, EditorDeviceInfo.Device device, String layout) {
        if (layout.isEmpty() || layout.equals("inscriber")) return null;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        try {
            var scratch = new Inventory(mc.player);
            AbstractContainerMenu menu;
            if (layout.equals("mekanism")) {
                if (!(state.getBlock() instanceof EntityBlock block)) return null;
                var coords = device.pos().split(",");
                var pos =
                        new BlockPos(
                                Integer.parseInt(coords[0]),
                                Integer.parseInt(coords[1]),
                                Integer.parseInt(coords[2]));
                var tile = block.newBlockEntity(pos, state);
                if (tile == null) return null;
                tile.setLevel(mc.level);
                var gui = Class.forName("mekanism.common.block.attribute.AttributeGui");
                var attr =
                        Class.forName("mekanism.common.block.attribute.Attribute")
                                .getMethod("get", BlockState.class, Class.class)
                                .invoke(null, state, gui);
                if (attr == null) return null;
                var base = Class.forName("mekanism.common.tile.base.TileEntityMekanism");
                var provider =
                        (MenuProvider)
                                gui.getMethod("getProvider", base, boolean.class)
                                        .invoke(attr, tile, false);
                menu = provider.createMenu(-1, scratch, mc.player);
            } else {
                var type =
                        BuiltInRegistries.MENU.getOptional(
                                ResourceLocation.withDefaultNamespace(layout));
                if (type.isEmpty()) return null;
                menu = type.get().create(-1, scratch);
            }
            if (menu == null) return null;
            var factory = MenuScreens.getScreenFactory((MenuType) menu.getType());
            if (factory.isEmpty()) return null;
            var tmp =
                    ((MenuScreens.ScreenConstructor) factory.get())
                            .create(menu, scratch, state.getBlock().getName());
            if (!(tmp instanceof AbstractContainerScreen<?> view)) return null;
            initializing = true;
            try {
                view.init(mc, 320, 240);
            } finally {
                initializing = false;
            }
            return view;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }
}
