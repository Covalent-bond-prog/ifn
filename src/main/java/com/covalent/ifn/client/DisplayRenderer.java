package com.covalent.ifn.client;

import com.covalent.ifn.display.DisplayFrame;
import com.covalent.ifn.display.DisplayHub;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

final class DisplayRenderer implements BlockEntityRenderer<DisplayHub> {
    static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("ifn","textures/effect/pixel.png");
    private static final RenderType PIXELS = RenderType.entityCutoutNoCull(WHITE);
    private static final int WHITE_INK = 0xf1fbff, DIM = 0x85a9c5, GRID = 0x1e3953;
    @Override public int getViewDistance() { return 144; }

    @Override public AABB getRenderBoundingBox(DisplayHub hub) {
        if (!hub.rectangular()) return new AABB(hub.getBlockPos());
        return new AABB(hub.topLeft()).minmax(new AABB(hub.topLeft()
                .relative(hub.facing().getCounterClockWise(), hub.width()-1).below(hub.height()-1))).inflate(.1);
    }

    @Override public void render(DisplayHub hub, float delta, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!hub.online() || !hub.rectangular()) return;
        var offset = hub.topLeft().subtract(hub.getBlockPos());
        float w = hub.width()-.09f, h = hub.height()-.09f;
        pose.pushPose();
        pose.translate(offset.getX()+.5,offset.getY()+.955,offset.getZ()+.5);
        pose.mulPose(Axis.YP.rotationDegrees(-hub.facing().toYRot()));
        pose.translate(-.455,0,.508);
        float scale = Math.min(w/480,h/240);
        pose.scale(scale,-scale,scale);
        float width = w/scale, height = h/scale;
        var screen = new Canvas(pose,buffers);
        screen.box(0,0,width,height,0x071324);
        pose.translate((width-480)/2,(height-240)/2,.12);
        screen.dashboard(hub,(hub.getLevel().getGameTime()%24000)+delta);
        pose.popPose();
    }

    private record Canvas(PoseStack pose, MultiBufferSource buffers) {
        void point(VertexConsumer b, float x, float y, int rgb) {
            b.addVertex(pose.last(),x,y,0).setColor(0xff000000 | rgb).setUv(.5f,.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose.last(),0,0,1);
        }
        void box(float x, float y, float w, float h, int rgb) {
            var b = buffers.getBuffer(PIXELS);
            point(b,x,y,rgb); point(b,x,y+h,rgb); point(b,x+w,y+h,rgb); point(b,x+w,y,rgb);
        }
        void line(float x, float y, float a, float b, float thickness, int color) {
            var pen = buffers.getBuffer(PIXELS);
            float k = (float)(.5*thickness/Math.max(.01,Math.hypot(x-a,y-b)));
            float dx=(b-y)*k, dy=(x-a)*k;
            point(pen,x+dx,y+dy,color); point(pen,x-dx,y-dy,color);
            point(pen,a-dx,b-dy,color); point(pen,a+dx,b+dy,color);
        }
        void text(String value, float x, float y, float size, float width, int rgb) {
            Font font = Minecraft.getInstance().font;
            pose.pushPose();
            pose.translate(x,y,.35);
            pose.scale(size,size,1);
            font.drawInBatch(font.plainSubstrByWidth(value,(int)(width/size)), 0,0,0xff000000|rgb,false,
                    pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        void dashboard(DisplayHub hub, float time) {
            DisplayFrame f = hub.frame();
            boolean processing = f.processing();
            boolean pandora = f.type().equals("PANDORA");
            int tint = pandora ? 0xe2acff : processing ? 0xffba59 : 0x46f4dd;
            int blue = pandora ? 0x9575ff : processing ? 0xff734d : 0x37a9ff;
            box(0,0,480,29,0x102843);
            box(0,0,5,29,tint);
            box(0,211,480,29,0x10243a);
            box(392,10,5,7,tint);
            box(14,218,3,13,blue);
            boolean inference=f.type().equals("PROCESSING") || f.type().equals("SIMULATION");
            if (hub.input()==1 && f.type().equals("EQUIPMENT")) {
                text("IGK    /    COMPUTE CLUSTER",15,9,1.5f,363,WHITE_INK);
                plot(time,tint,blue);
                text(f.state(),214,46,2,256,tint);
                text(f.residual()+" HOSTS    "+f.ticks()+" OP/T",214,79,1.5f,256,WHITE_INK);
                text("SAMPLES     "+f.batch(),214,112,1.35f,256,WHITE_INK);
                text("EPOCHS      "+f.cost()+" / "+f.baseline(),214,142,1.35f,256,WHITE_INK);
                for (int i=0;i<34;i++) box(216+i*7.3f,184,5,8,i*f.baseline()<34*f.cost() ? tint : GRID);
                text("TRAINING   /   INFERENCE",26,220,1.2f,240,blue);
            } else if (hub.input()==2) {
                text("LOOM OS   /   INTEGRATED DISPLAY",15,9,1.5f,363,WHITE_INK);
                int y = 39;
                for (var s : f.text().split("\n",14)) {
                    if (y>194) break;
                    text(s.replace("\r","").replace('\t',' '),16,y,1.5f,448,tint);
                    y+=14;
                }
            } else {
                text(switch (f.type()) {
                    case "PETROCHEMICAL" -> "03    /    UHP REFINERY";
                    case "PANDORA" -> "04    /    PANDORA CORE";
                    case "PROCESSING" -> "02    /    PROCESS SIMULATION";
                    default -> "01    /    CRAFT SIMULATION";
                },15,8,1.6f,365,WHITE_INK);
                String name = inference ? "NO ORDER" : "NO PATTERN";
                var key = ResourceLocation.tryParse(f.item());
                if (key!=null && BuiltInRegistries.ITEM.containsKey(key))
                    name=BuiltInRegistries.ITEM.get(key).getDescription().getString();
                if (f.type().isEmpty()) name = "NO SIGNAL";
                plot(time,tint,blue);
                box(200,43,1,153,GRID);
                box(216,110,248,1,GRID);
                box(216,158,248,1,GRID);
                float progress = inference && f.baseline()>0 ? (float)f.cost()/f.baseline() : f.ticks()<=0 ? 0 : Math.clamp((hub.getLevel().getGameTime()-f.started()+time%1)/f.ticks(),0f,1f);
                for (int i=0;i<34;i++) box(216+i*7.3f,195,5,6,i<progress*34 ? tint : GRID);
                text("OUTPUT",216,43,1,240,DIM);
                text(name,215,59,2.1f,250,WHITE_INK);
                text(f.item(),216,86,1,250,blue);
                text(inference ? "ITEMS / TICK" : "SPEED",216,120,1,108,DIM);
                text(f.ticks()==0 ? "--" : inference ? String.format(Locale.ROOT,"%.2f",f.state().equals("SUCCESS")?(double)f.batch()/f.ticks():0) : String.format(Locale.ROOT,"%.2f x",40.0/f.ticks()),216,134,1.8f,115,tint);
                text("BATCH",348,120,1,116,DIM);
                text(f.batch()==0 ? "--" : Long.toString(f.batch()),348,134,f.batch()>99999999 ? 1 : 1.8f,116,WHITE_INK);
                text("COST    "+(f.ticks()==0 ? "--" : f.cost()+" / "+f.baseline()),216,170,1,164,DIM);
                text(f.ticks()==0 ? "-- ticks" : f.ticks()+" ticks",389,170,1,77,WHITE_INK);
                text(f.state().isEmpty() ? "STANDBY" : f.state().toUpperCase(Locale.ROOT),28,220,1.3f,245,
                        f.state().startsWith("ERR") || f.state().equals("FAILED") ? 0xff7058 : tint);
            }
            text("HDMI  0"+hub.input(),405,9,1.25f,73,WHITE_INK);
            if (hub.input()==1 && !inference && !f.type().equals("EQUIPMENT") && f.ticks()>0) text("L1  "+f.residual(),188,220,1.1f,97,DIM);
            text("CH   "+hub.granted()+" / "+hub.factoryChannels(),292,220,1.1f,103,DIM);
            text(hub.width()+" x "+hub.height(),410,220,1.1f,62,WHITE_INK);
        }

        void plot(float t, int tint, int blue) {
            for (int i=0;i<11;i++) {
                box(16+17*i,35,1,170,0x0f233b);
                box(16,35+17*i,170,1,0x0f233b);
            }
            float cx=101, cy=120;
            for (int i=0;i<64;i++) {
                double a = Math.PI*i/32;
                float x=(float)Math.cos(a), y=(float)Math.sin(a);
                line(cx+x*76,cy+y*76,cx+x*(i%4==0?69:73),cy+y*(i%4==0?69:73),1.7f,i%4==0 ? tint : GRID);
            }
            for (int layer=0; layer<3; layer++) {
                float r=20+layer*17;
                double theta=t*(layer==1 ? -.019 : .013)+layer*.83;
                for (int i=0;i<6;i++) {
                    double a=theta+i*Math.PI/3, b=a+Math.PI/3;
                    float x=cx+r*(float)Math.cos(a), y=cy+r*(float)Math.sin(a);
                    float u=cx+r*(float)Math.cos(b), v=cy+r*(float)Math.sin(b);
                    line(x,y,u,v,1.8f,layer==1 ? tint : blue);
                    if (layer==0) line(cx,cy,x,y,1,GRID);
                    else line(x,y,cx+(r-17)*(float)Math.cos(a-theta*2+.83),cy+(r-17)*(float)Math.sin(a-theta*2+.83),1,0x285470);
                    box(x-2,y-2,4,4,WHITE_INK);
                    float p=(t%40)/40;
                    box(x+(u-x)*p-2,y+(v-y)*p-2,4,4,tint);
                }
            }
            box(96,115,10,10,tint);
            box(99,118,4,4,WHITE_INK);
        }
    }
}
