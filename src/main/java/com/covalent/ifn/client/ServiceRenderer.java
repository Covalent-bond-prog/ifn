package com.covalent.ifn.client;

import com.covalent.ifn.workshop.WorkshopController;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.AABB;

final class ServiceRenderer implements BlockEntityRenderer<WorkshopController> {
    private static final RenderType GLOW=RenderType.entityTranslucentEmissive(DisplayRenderer.WHITE,false);
    @Override public AABB getRenderBoundingBox(WorkshopController c) {
        return new AABB(c.getBlockPos()).inflate(.25,0,.25).expandTowards(0,2,0);
    }
    @Override public void render(WorkshopController c,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (!c.kind().service()) return;
        float t=c.getLevel().getGameTime()%24000+partial;
        float pulse=Math.clamp((c.service().animation()-c.getLevel().getGameTime()-partial)/16f,0,1);
        int color=c.kind().processing()?0xffa638:0x3bf7e5;
        if (pulse>0 && c.kind().inference()) color=switch(c.service().signal()) {
            case 2 -> 0x93ff57; case 3 -> 0xff385b; default -> 0xa388ff;
        };
        var b=buffers.getBuffer(GLOW);
        pose.pushPose(); pose.translate(.5,1.02,.5);
        for (int ring=0;ring<3;ring++) for (int i=0;i<36;i++) {
            double a=(i*Math.PI/18)+(ring==1?-1:1)*t*(.02+ring*.009);
            float r=.27f+.084f*ring;
            float h=.04f+.08f*ring+.026f*(float)Math.sin(t*.1+ring);
            if (i%9<7) ProjectorRenderer.strip(b,pose.last(),a,a+.157,r,h,r+.035f,h,color,195,115);
            if (pulse>0) {
                float y=h+(1-pulse)*1.45f;
                ProjectorRenderer.strip(b,pose.last(),a,a+.13,r,h,r*.62f,y,color,(int)(90*pulse),0);
                if (i%3==0) ProjectorRenderer.strip(b,pose.last(),a,a+.11,r*.62f,y,r*.62f,y+.09f,color,155,255);
            }
        }
        pose.popPose();
    }
}
