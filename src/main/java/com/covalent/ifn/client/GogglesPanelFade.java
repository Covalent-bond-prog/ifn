package com.covalent.ifn.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;

import java.util.List;

final class GogglesPanelFade {
    private static TextureTarget layer;

    static void release() {
        if (layer != null) {
            layer.destroyBuffers();
            layer = null;
        }
    }

    static void draw(GuiGraphics graphics, int x, int y, ItemStack icon, String title,
                     List<GogglesPanel.Row> rows, float opacity) {
        var mc = Minecraft.getInstance();
        int width = GogglesPanel.WIDTH;
        int height = GogglesPanel.height(rows.size());
        double scale = mc.getWindow().getGuiScale();
        int pixelsWide = (int) Math.ceil(width * scale);
        int pixelsHigh = (int) Math.ceil(height * scale);
        graphics.flush();
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        try {
            if (layer == null) {
                layer = new TextureTarget(pixelsWide, pixelsHigh, true, Minecraft.ON_OSX);
                layer.setClearColor(0, 0, 0, 0);
            } else if (layer.width != pixelsWide || layer.height != pixelsHigh) {
                layer.resize(pixelsWide, pixelsHigh, Minecraft.ON_OSX);
            }
            layer.clear(Minecraft.ON_OSX);
            layer.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, width, height, 0, 1000,
                    ClientHooks.getGuiFarPlane()), VertexSorting.ORTHOGRAPHIC_Z);
            var offscreen = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            GogglesPanel.draw(offscreen, mc.font, 0, 0, icon, title, rows);
            offscreen.flush();
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.setProjectionMatrix(projection, sorting);
        }

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        try {
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, layer.getColorTextureId());
            RenderSystem.setShaderColor(opacity, opacity, opacity, opacity);
            var pose = graphics.pose().last().pose();
            var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            quad.addVertex(pose, x, y, 0).setUv(0, 1);
            quad.addVertex(pose, x, y + height, 0).setUv(0, 0);
            quad.addVertex(pose, x + width, y + height, 0).setUv(1, 0);
            quad.addVertex(pose, x + width, y, 0).setUv(1, 1);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
        }
    }

    private GogglesPanelFade() {}
}
