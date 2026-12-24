package com.covalent.ifn.client;

import com.covalent.ifn.builder.WorkshopBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BuilderRenderer implements BlockEntityRenderer<WorkshopBuilder> {
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(DisplayRenderer.WHITE, false);
    private static final int CYAN=0x70faff, PINK=0xff89cf, GOLD=0xffde85, VIOLET=0xb89aff;
    private static final double TAU=2*Math.PI;
    private final WeakHashMap<WorkshopBuilder, Motion> motion = new WeakHashMap<>();
    private static final class Motion {
        long since, finish = Long.MIN_VALUE;
        boolean building;
        Vec3 from, to;
        double changed;

        Vec3 track(Vec3 target, double time) {
            if (to == null) from = to = target;
            double t = Math.clamp((time - changed) / 4, 0, 1);
            Vec3 current = from.lerp(to, t*t*(3-2*t));
            if (!to.equals(target)) {
                from = current;
                to = target;
                changed = time;
            }
            return current;
        }
    }
    @Override public int getViewDistance() { return 160; }
    @Override public AABB getRenderBoundingBox(WorkshopBuilder b) {
        if (!b.running() && !motion.containsKey(b)) return new AABB(b.getBlockPos());
        return new AABB(b.minCorner()).minmax(new AABB(b.maxCorner())).minmax(new AABB(b.getBlockPos()))
                .inflate(3).expandTowards(0,10,0);
    }

    @Override public void render(WorkshopBuilder b, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        long tick=b.getLevel().getGameTime();
        var m=motion.get(b);
        boolean checking = b.status().equals("checking"), verifying = b.status().equals("verifying");
        boolean active = b.running() && (b.status().equals("running") || checking || verifying);
        if (active) {
            if (m==null) { m=new Motion(); motion.put(b,m); }
            if (!m.building) m.since=tick;
            m.building=true;
        } else {
            if (m==null) return;
            if (!b.status().equals("complete")) { motion.remove(b); return; }
            if (m.building) { m.finish=tick; m.building=false; }
            if (tick-m.finish>64) { motion.remove(b); return; }
        }

        var origin=b.getBlockPos();
        var min=Vec3.atLowerCornerOf(b.minCorner().subtract(origin));
        var max=Vec3.atLowerCornerOf(b.maxCorner().subtract(origin)).add(1,1,1);
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .subtract(Vec3.atLowerCornerOf(origin));
        var pen=new Pen(buffers.getBuffer(GLOW),pose.last(),camera);
        double time=tick-m.since+partial;
        double done=active ? 0 : Math.clamp((tick-m.finish+partial)/64,0,1);
        double rise=1-Math.pow(Math.max(0,1-time/27),3);
        double h=min.y+(max.y-min.y)*rise;
        int opacity=(int)(200*(1-done));
        Vec3 focus = m.track(Vec3.atCenterOf(b.target().subtract(origin)).add(0,.68,0), time);
        double top = checking ? h : active && !verifying ? focus.y-.14 : max.y+.08;
        top=Math.clamp(top,min.y+.15,h+.15);
        double x0=min.x-.08,z0=min.z-.08,x1=max.x+.08,z1=max.z+.08;
        var corners=new Vec3[]{new Vec3(x0,0,z0),new Vec3(x1,0,z0),new Vec3(x1,0,z1),new Vec3(x0,0,z1)};
        for (int side=0;side<4;side++) {
            Vec3 a=corners[side], c=corners[(side+1)%4];
            int tint=side%2==0 ? CYAN : VIOLET;
            pen.line(a.add(0,min.y+.09,0),a.add(0,h,0),.034,tint,opacity);
            pen.line(a.add(0,h,0),c.add(0,h,0),.04,tint,opacity);
            pen.line(a.add(0,top,0),c.add(0,top,0),.08,GOLD,opacity);
            pen.line(a.add(0,top,0),c.add(0,top,0),.28,PINK,opacity/4);
            pen.quad(a.add(0,top,0),c.add(0,top,0),c.add(0,top-1,0),a.add(0,top-1,0),tint,64*(opacity)/200,0);
            for (int j=1; j<a.distanceTo(c)-.5; j+=2) {
                var v=a.lerp(c,j/a.distanceTo(c));
                pen.line(v.add(0,top,0),v.add(0,h,0),.018,tint,opacity/4);
            }
            for (int j=0;j<4;j++) {
                var v=a.lerp(c,(time/68+j*.25)%1);
                pen.star(v.add(0,top,0),.13+.07*Math.sin(time*.25+j),j%2==0 ? GOLD : PINK,opacity);
            }
            pen.star(a.add(0,h,0),.22,tint,opacity);
        }
        Vec3 base=new Vec3(.5,1.05,.5), center=new Vec3((x0+x1)/2,top+.15,(z0+z1)/2);
        if (checking) return;
        if (active) {
            if (verifying) focus = center;
            for (int strand=0;strand<2;strand++) {
                Vec3 prev=base;
                for (int i=1;i<=36;i++) {
                    double u=i/36.0, arc=Math.sin(u*Math.PI);
                    var point=base.lerp(focus,u).add(
                            arc*.42*Math.sin(time*.16+u*14+strand*Math.PI),
                            arc*(2.7+.5*Math.cos(time*.16+u*14+strand*Math.PI)),0);
                    int tint=strand==0 ? PINK : CYAN;
                    pen.line(prev,point,.052,tint,218);
                    pen.line(prev,point,.18,tint,64);
                    if ((i-(int)time)%9==0) pen.star(point,.15,GOLD,232);
                    prev=point;
                }
            }
            pen.star(focus,.31+.09*Math.sin(time*.52),0xfff2dc,235);
            for (int i=0;i<44;i++) {
                double u=(time/52+i*.618)%1, a=i*2.4+u;
                pen.star(center.add(Math.cos(a)*(x1-x0)*.48,4*u,Math.sin(a)*(z1-z0)*.48),
                        .08+.09*Math.sin(Math.PI*u),i%2==0 ? PINK : GOLD,(int)(208*Math.sin(Math.PI*u)));
            }
        } else {
            for (int j=0;j<2;j++) {
                double radius=(j==0 ? 7.8 : 5.4)*Math.sin(done*2);
                Vec3 prev=null;
                for (int i=0;i<=96;i++) {
                    double a=TAU*i/96+done*(j==0 ? .8 : -.8);
                    double r=radius*(.62+.38*Math.cos(a*6+j*Math.PI+done*3));
                    var v=center.add(r*Math.cos(a),.25+done*5+j+.5*Math.sin(a*6)+r*.35,r*Math.sin(a));
                    if (prev!=null) pen.line(prev,v,.11,j==0 ? PINK : CYAN,opacity);
                    if (i%4==0) pen.star(v,.22,GOLD,opacity);
                    prev=v;
                }
            }
            for (int i=0;i<78;i++) {
                double a=TAU*i*.618, r=(3+i%10)*done;
                var v=center.add(Math.cos(a)*r,done*(15+i%6)-16*done*done,Math.sin(a)*r);
                pen.star(v,.11+.08*Math.sin(a),i%3==0 ? PINK : GOLD,opacity);
            }
        }
    }

    private record Pen(VertexConsumer consumer, PoseStack.Pose pose, Vec3 eye) {
        void star(Vec3 center, double radius, int color, int alpha) {
            var up=new Vec3(0,radius,0);
            var side=eye.subtract(center).cross(up).normalize().scale(radius*.75);
            line(center.subtract(up),center.add(up),radius*.32,color,alpha);
            line(center.subtract(side),center.add(side),radius*.32,color,alpha);
            line(center.subtract(up.scale(.43)),center.add(up.scale(.43)),radius,0xfffaf0,alpha/2);
        }
        void line(Vec3 a, Vec3 b, double width, int color, int alpha) {
            var offset=b.subtract(a).cross(eye.subtract(a)).normalize().scale(width/2);
            quad(a.add(offset),a.subtract(offset),b.subtract(offset),b.add(offset),color,alpha,alpha);
        }
        void quad(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color,int first,int last) {
            vertex(a,color,first);vertex(b,color,first);vertex(c,color,last);vertex(d,color,last);
        }
        void vertex(Vec3 p,int color,int alpha) {
            consumer.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(alpha<<24|color)
                    .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose,0,1,0);
        }
    }
}
