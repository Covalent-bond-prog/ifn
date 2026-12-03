package com.covalent.ifn.client;

import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.net.FactoryTerminalModePayload;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

public class TerminalSelectScreen extends Screen {

    private static final int OUTER_RADIUS = 100;
    private static final int INNER_RADIUS = 42;

    private final BlockPos pos;
    private final FactoryTerminalMode[] modes = FactoryTerminalMode.values();
    private final ScreenStyle style;
    private int hovered = -1;

    private TerminalSelectScreen(BlockPos pos) {
        super(Component.translatable("ifn.terminal.select"));
        this.pos = pos;
        this.style = AeUi.style("screens/loomshell.json");
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new TerminalSelectScreen(pos));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);

        float centerX = this.width / 2.0F;
        float centerY = this.height / 2.0F;
        int angle = 360 / this.modes.length;
        this.hovered = Math.floorDiv((int) getAngle(mouseX - centerX, mouseY - centerY), angle);
        if (this.hovered < 0 || this.hovered >= this.modes.length) {
            this.hovered = -1;
        }

        for (int i = 0; i < this.modes.length; i++) {
            drawSegment(graphics.pose(), i * angle, (i + 1) * angle, centerX, centerY,
                    0x7D7D7D, i == this.hovered);
        }

        int textColor = this.style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();
        for (int i = 0; i < this.modes.length; i++) {
            double mid = Math.toRadians(i * angle + angle / 2.0 - 90);
            int radius = (OUTER_RADIUS + INNER_RADIUS) / 2 + (i == this.hovered ? 5 : 0);
            int x = (int) (centerX + Math.cos(mid) * radius);
            int y = (int) (centerY + Math.sin(mid) * radius);
            Component name = this.modes[i].displayName();
            int width = this.font.width(name);
            graphics.drawString(this.font, name, x - width / 2, y - 4, textColor, true);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static void drawSegment(PoseStack poseStack, int startingAngle, int endingAngle, float centerX,
                                    float centerY, int rgb, boolean selected) {
        int outerRadius = OUTER_RADIUS + (selected ? 10 : 0);
        int color = selected ? darken(rgb) : rgb;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = selected ? 200 : 150;

        poseStack.pushPose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f matrix = poseStack.last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        for (int i = endingAngle; i >= startingAngle; i--) {
            buffer.addVertex(matrix, centerX + xOf(i, outerRadius), centerY - yOf(i, outerRadius), 0.0F)
                    .setColor(r, g, b, a);
        }
        for (int i = startingAngle; i <= endingAngle; i++) {
            buffer.addVertex(matrix, centerX + xOf(i, INNER_RADIUS), centerY - yOf(i, INNER_RADIUS), 0.0F)
                    .setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static int darken(int rgb) {
        int r = (int) (((rgb >> 16) & 0xFF) * 0.65);
        int g = (int) (((rgb >> 8) & 0xFF) * 0.65);
        int b = (int) ((rgb & 0xFF) * 0.65);
        return (r << 16) | (g << 8) | b;
    }

    private static float xOf(int angle, int radius) {
        return (float) (Math.sin(Math.toRadians(angle)) * radius);
    }

    private static float yOf(int angle, int radius) {
        return (float) (Math.cos(Math.toRadians(angle)) * radius);
    }

    private static float getAngle(double x, double y) {
        float angle = (float) (Math.toDegrees(Math.atan2(y, x)) + 90.0);
        if (angle < 0) {
            angle += 360.0F;
        } else if (angle > 360.0F) {
            angle -= 360.0F;
        }
        return angle;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            float centerX = this.width / 2.0F;
            float centerY = this.height / 2.0F;
            int angle = 360 / this.modes.length;
            int selected = Math.floorDiv((int) getAngle(mouseX - centerX, mouseY - centerY), angle);
            if (selected >= 0 && selected < this.modes.length) {
                PacketDistributor.sendToServer(
                        new FactoryTerminalModePayload(this.pos==null?BlockPos.ZERO:this.pos, this.modes[selected].ordinal(),this.pos==null));
                this.onClose();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderTransparentBackground(graphics);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
