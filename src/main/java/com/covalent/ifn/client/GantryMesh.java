package com.covalent.ifn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

final class GantryMesh {
    enum Skin {
        TRUSS(0,0,64,16), BADGE(64,0,64,16), TRACK(0,16,64,16), STRIPE(64,16,64,16),
        LATTICE(0,32,16,64), MAST(16,32,16,64), CAB(32,32,32,16), LOAD(64,32,32,16),
        BOGIE(96,32,32,16), DRUM(32,48,32,16), WARNING(64,48,32,16), LAMP(96,48,32,16),
        YELLOW(32,64,16,16), STEEL(48,64,16,16), GRAY(64,64,16,16), VENT(96,64,16,16),
        BEACON(112,64,16,16), BEAM(32,80,64,16), MOTOR(96,80,32,16), RAM(0,96,16,32),
        SLEEVE(16,96,16,32), SPREADER(32,96,32,16);

        final float u, v, s, t;
        Skin(int x, int y, int w, int h) {
            u=(x+.1f)/128; v=(y+.1f)/128; s=(x+w-.1f)/128; t=(y+h-.1f)/128;
        }
    }

    private final VertexConsumer out;
    private final PoseStack.Pose pose;
    private final Vec3 eye;
    private final int light;
    GantryMesh(VertexConsumer out, PoseStack.Pose pose, Vec3 eye, int light) {
        this.out=out;
        this.pose=pose;
        this.eye=eye;
        this.light=light;
    }

    void box(Skin face, double x, double y, double z, double w, double h, double d) {
        if (h<=.005) return;
        double x0=x-w/2, x1=x+w/2, y0=y-h/2, y1=y+h/2, z0=z-d/2, z1=z+d/2;
        int lum=face==Skin.LAMP || face==Skin.BEACON ? LightTexture.FULL_BRIGHT : light;
        if (eye.z<z0) wall(face,x1,z0,x0,z0,y0,y1,0xfff6f6ff,lum);
        if (eye.z>z1) wall(face,x0,z1,x1,z1,y0,y1,0xffeeeff8,lum);
        if (eye.x<x0) wall(face,x0,z0,x0,z1,y0,y1,0xffcacada,lum);
        if (eye.x>x1) wall(face,x1,z1,x1,z0,y0,y1,0xffd9dbe3,lum);
        if (eye.y>=y0 && eye.y<=y1) return;
        Skin cap = switch(face) {
            case LATTICE,TRUSS,MAST,TRACK,DRUM,BOGIE,CAB,VENT,SPREADER,BADGE -> Skin.STEEL;
            case STRIPE,MOTOR,WARNING,SLEEVE -> Skin.YELLOW;
            case LOAD -> Skin.GRAY;
            default -> face;
        };
        double top=eye.y>y1?y1:y0;
        int rgb=eye.y>y1?0xffffffff:0xff96939f;
        pos(x0,top,z0,cap.u,cap.v,rgb,lum);
        pos(x1,top,z0,cap.s,cap.v,rgb,lum);
        pos(x1,top,z1,cap.s,cap.t,rgb,lum);
        pos(x0,top,z1,cap.u,cap.t,rgb,lum);
    }

    private void wall(Skin tex, double x0, double z0, double x1, double z1,
                      double y0,double y1,int rgb,int light) {
        pos(x0,y1,z0,tex.u,tex.v,rgb,light);
        pos(x0,y0,z0,tex.u,tex.t,rgb,light);
        pos(x1,y0,z1,tex.s,tex.t,rgb,light);
        pos(x1,y1,z1,tex.s,tex.v,rgb,light);
    }

    private void pos(double x,double y,double z,float u,float v,int rgb,int lum) {
        out.addVertex(pose,(float)x,(float)y,(float)z).setColor(rgb).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(lum).setNormal(pose,0,1,0);
    }

    void line(double x,double y,double z,double x1,double y1,double z1,double width,int color) {
        double dx=x1-x,dy=y1-y,dz=z1-z, ex=eye.x-x,ey=eye.y-y,ez=eye.z-z;
        double a=dy*ez-dz*ey,b=dz*ex-dx*ez,c=dx*ey-dy*ex;
        double n=a*a+b*b+c*c;
        if (n<1e-10) return;
        double k=.5*width/Math.sqrt(n);
        a*=k; b*=k; c*=k;
        pos(x+a,y+b,z+c,.5f,.5f,color,light);
        pos(x-a,y-b,z-c,.5f,.5f,color,light);
        pos(x1-a,y1-b,z1-c,.5f,.5f,color,light);
        pos(x1+a,y1+b,z1+c,.5f,.5f,color,light);
    }

    void halo(double x,double y,double z,double r,int color) {
        double dx=eye.x-x,dy=eye.y-y,dz=eye.z-z;
        double h=Math.hypot(dx,dz),len=Math.hypot(h,dy);
        if (len<.05) return;
        double a=h<.001?r:r*dz/h, c=h<.001?0:-r*dx/h;
        double u=c*dy/len, v=r*h/len, w=-a*dy/len;
        pos(x-a+u,y+v,z-c+w,0,0,color,light);
        pos(x-a-u,y-v,z-c-w,0,1,color,light);
        pos(x+a-u,y-v,z+c-w,1,1,color,light);
        pos(x+a+u,y+v,z+c+w,1,0,color,light);
    }
}
