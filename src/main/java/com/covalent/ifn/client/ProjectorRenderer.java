package com.covalent.ifn.client;

import com.covalent.ifn.display.Projector;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

final class ProjectorRenderer implements BlockEntityRenderer<Projector> {
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(DisplayRenderer.WHITE, false);
    @Override public AABB getRenderBoundingBox(Projector p) {
        return new AABB(p.getBlockPos()).inflate(1.5,0,1.5).expandTowards(0,5,0);
    }
    @Override public int getViewDistance() { return 128; }

    @Override public void render(Projector p, float delta, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (p.item().isEmpty()) return;
        var id = ResourceLocation.tryParse(p.item());
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return;
        var item = BuiltInRegistries.ITEM.get(id).getDefaultInstance();
        float t = p.getLevel().getGameTime()%24000 + delta;
        float y = 3.52f + .13f*(float)Math.sin(t*.065);
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.pushPose();
        pose.translate(0,y,0);
        pose.mulPose(Axis.YP.rotationDegrees(t*1.35f));
        pose.scale(2.15f,2.15f,2.15f);
        Minecraft.getInstance().getItemRenderer().renderStatic(item,ItemDisplayContext.NONE,LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,pose,buffers,p.getLevel(),0);
        pose.popPose();

        var b = buffers.getBuffer(GLOW);
        var matrix = pose.last();
        int tint = p.processing() ? 0xff9c36 : 0x45f6ff;
        for (int i=0;i<48;i++) {
            double a = Math.PI*i/24 + t*.022, end = a+Math.PI/24;
            strip(b,matrix,a,end,.27f,1.015f,1.35f,y,tint,i%6==0 ? 108 : 38,0);
            strip(b,matrix,a,end,1.19f,1.018f,1.3f,1.018f,tint,65,250);
            if (i%6<4) strip(b,matrix,a,end,1.4f,1.15f,1.4f,1.22f,tint,255,188);
            if (i%12<8) {
                float sweep=1.35f+3.5f*(t%70)/70;
                strip(b,matrix,a,end,1.56f,sweep,1.56f,sweep+.035f,tint,105,180);
                strip(b,matrix,-end,-a,1.35f,y-1.25f,1.43f,y-1.25f,tint,80,230);
            }
        }
        pose.popPose();
    }
    private static void strip(VertexConsumer b, PoseStack.Pose pose, double a, double c,
                              float r1,float y1,float r2,float y2,int color,int start,int end) {
        point(b,pose,a,r1,y1,color,start); point(b,pose,a,r2,y2,color,end);
        point(b,pose,c,r2,y2,color,end); point(b,pose,c,r1,y1,color,start);
    }
    private static void point(VertexConsumer b, PoseStack.Pose pose, double a, float r, float y, int rgb, int alpha) {
        b.addVertex(pose,(float)Math.cos(a)*r,y,(float)Math.sin(a)*r)
                .setColor(alpha<<24 | rgb).setUv(.5f,.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose,0,1,0);
    }
}
