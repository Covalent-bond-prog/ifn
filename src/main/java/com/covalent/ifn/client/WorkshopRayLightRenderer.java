package com.covalent.ifn.client;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.workshop.WorkshopRayLight;
import com.covalent.ifn.workshop.WorkshopRayLight.Emitter;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

final class WorkshopRayLightRenderer implements BlockEntityRenderer<Emitter> {
    private static final RenderType LIGHT = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "textures/effect/workshop_ray.png"), false);

    @Override public AABB getRenderBoundingBox(Emitter lamp) {
        return new AABB(lamp.getBlockPos()).expandTowards(0, -WorkshopRayLight.RANGE, 0);
    }

    @Override public void render(Emitter lamp, float delta, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float length = lamp.beamLength();
        if (length == 0) return;
        float end = -Math.abs(length);
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = camera.x - lamp.getBlockPos().getX() - .5;
        double dz = camera.z - lamp.getBlockPos().getZ() - .5;
        double distance = Math.hypot(dx, dz);
        var buffer = buffers.getBuffer(LIGHT);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        var matrix = pose.last();
        if (distance > .001) {
            float x = (float)(dz / distance), z = (float)(-dx / distance);
            int alpha = length > 0 ? 185 : 0;
            vertex(buffer, matrix, -.28f*x, 0, -.28f*z, 0, 0, 255);
            vertex(buffer, matrix, -.46f*x, end, -.46f*z, 0, .5f, alpha);
            vertex(buffer, matrix, .46f*x, end, .46f*z, 1, .5f, alpha);
            vertex(buffer, matrix, .28f*x, 0, .28f*z, 1, 0, 255);
        }
        if (length > 0) {
            float y = end + .003f;
            vertex(buffer, matrix, -.5f, y, -.5f, 0, .5f, 255);
            vertex(buffer, matrix, -.5f, y, .5f, 0, 1, 255);
            vertex(buffer, matrix, .5f, y, .5f, 1, 1, 255);
            vertex(buffer, matrix, .5f, y, -.5f, 1, .5f, 255);
        }
        pose.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int alpha) {
        buffer.addVertex(pose, x, y, z).setColor(255, 255, 255, alpha).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
