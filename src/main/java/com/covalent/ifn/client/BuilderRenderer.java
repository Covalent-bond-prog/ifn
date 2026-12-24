package com.covalent.ifn.client;

import com.covalent.ifn.builder.WorkshopBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

import static com.covalent.ifn.client.GantryMesh.Skin.*;

final class BuilderRenderer implements BlockEntityRenderer<WorkshopBuilder> {
    private static final RenderType RIG = RenderType.entityCutoutNoCull(ResourceLocation.parse("ifn:textures/entity/builder_gantry.png"));
    private static final RenderType ARC = NeoForgeRenderTypes.getUnlitTranslucent(ResourceLocation.parse("ifn:textures/effect/builder_arc.png"), false);
    private static final int STOW_TICKS = 66;
    private final WeakHashMap<WorkshopBuilder, Motion> motion = new WeakHashMap<>();

    private record Weld(Vec3 point, double start, int seed) {}

    private static final class Motion {
        final Weld[] welds = new Weld[4];
        final long since;
        double last, moved, finish=-1;
        int progress, next;
        Vec3 from, to;
        double trolley, velocity, sway, swayRate;

        Motion(long tick, double length, boolean resumed) {
            since=tick-(resumed ? 17 : 0);
            trolley=-length*.32;
            from=to=new Vec3(trolley,.05,0);
        }

        Vec3 track(Vec3 target, int step, double t, double length, boolean working) {
            double dt=Math.clamp(t-last,0,1.5);
            last=t;
            Vec3 focus=from.lerp(to,ease((t-moved)/3.5));
            if (step!=progress && working) {
                if (progress==0 && step>4) focus=target;
                progress=step;
                from=focus;
                to=target;
                moved=t;
                welds[next++ & 3]=new Weld(target,t+.5,step);
            }
            double goal=Math.clamp(to.x,1.35-length/2,length/2-1.35);
            double speed=Math.clamp((goal-trolley)*.21,-.58,.58);
            double acceleration=Math.clamp((speed-velocity)*.38,-.075,.075);
            velocity+=acceleration*dt;
            trolley+=velocity*dt;
            swayRate+=(-.10*sway-.22*swayRate-acceleration*.6)*dt;
            sway=Math.clamp(sway+swayRate*dt,-.35,.35);
            return focus;
        }
    }

    private static double ease(double t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    @Override public int getViewDistance() { return 160; }

    @Override public AABB getRenderBoundingBox(WorkshopBuilder b) {
        if (!b.running() && !motion.containsKey(b)) return new AABB(b.getBlockPos());
        return new AABB(b.minCorner()).minmax(new AABB(b.maxCorner())).inflate(3).expandTowards(0,10,0);
    }

    @Override public void render(WorkshopBuilder b, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var m=motion.get(b);
        boolean working=b.running() && b.status().equals("running");
        boolean checking=b.running() && b.status().equals("checking") && b.progress()==0;
        boolean verifying=b.running() && b.status().equals("verifying");
        long tick=b.getLevel().getGameTime();
        double length=b.depth(),width=b.width();
        if (working || checking || verifying) {
            if (m==null || m.finish>=0) {
                m=new Motion(tick,length,b.progress()>0);
                motion.put(b,m);
            }
        } else {
            if (m==null) return;
            if (!b.status().equals("complete")) { motion.remove(b); return; }
            if (m.finish<0) m.finish=tick-m.since;
            if (tick-m.since-m.finish>=STOW_TICKS) { motion.remove(b); return; }
        }

        var min=b.minCorner();
        var max=b.maxCorner();
        Vec3 center=new Vec3((min.getX()+max.getX()+1)*.5,min.getY()+1,(min.getZ()+max.getZ()+1)*.5);
        var back=b.facing().getOpposite();
        int dx=back.getStepX(),dz=back.getStepZ();
        var eye=local(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(center),dx,dz);
        var target=local(b.target().getCenter().subtract(center).add(0,.54,0),dx,dz);
        double t=tick-m.since+partial, retire=m.finish<0?0:t-m.finish;
        double height=b.height()-1;
        var focus=m.track(target,b.progress(),t,length,working);
        double layer=checking ? 0 : verifying || m.finish>=0 ? height : Math.clamp(focus.y-.04,0,height);
        double raise=ease((t+1)/17);
        double railY=(Math.min(height+5.4,layer+8.2)+2.35)*raise-2.35;
        double withdraw=ease(retire/20);
        double parked=ease((retire-9)/28);
        double drop=ease((retire-39)/27);
        double stroke=t/(54+width*2.5);
        double swing=Math.sin(stroke*Math.PI*2-.8);
        double bridgeZ=(width/2-1.15)*swing*(1-parked)+(width/2+1.12)*parked;
        double x=m.trolley*(1-parked);
        double loadX=x+m.sway*(1-withdraw);
        double loadZ=bridgeZ+.14*swing*(1-withdraw);
        double lift=ease((Math.cos((t-10)*Math.PI/26)+.4)*.75);
        double bottom=layer+1.28+(railY-layer-3.98)*lift;
        bottom=bottom*(1-withdraw)+(railY-1.78)*withdraw;
        bottom=Math.min(railY-1.78,bottom);
        boolean detail=eye.lengthSqr()<64*64;
        int workLight=LightTexture.pack(Math.max(12,LightTexture.block(light)),LightTexture.sky(light));
        pose.pushPose();
        pose.translate(center.x-b.getBlockPos().getX(),center.y-b.getBlockPos().getY(),center.z-b.getBlockPos().getZ());
        pose.mulPose(Axis.YP.rotation((float)Math.atan2(-dz,dx)));
        double down=(railY+2.35)*drop;
        railY-=down;
        bottom-=down;
        var steel=new GantryMesh(buffers.getBuffer(RIG),pose.last(),eye,workLight);
        structure(steel,length,width,railY,bridgeZ,detail,drop);
        carrier(steel,x,railY,bridgeZ,loadX,bottom,loadZ,detail);
        var fx=new GantryMesh(buffers.getBuffer(ARC),pose.last(),eye,LightTexture.FULL_BRIGHT);
        cables(fx,x,railY,bridgeZ,loadX,bottom,loadZ);
        markers(fx,length,width,layer,railY,bridgeZ,t,retire,verifying);
        double elapsed=t-m.moved;
        if (working && t>10 && bottom>m.to.y+.2 && elapsed<6) {
            Vec3 cut=m.to.add(0,0,.68*(ease(elapsed/3.7)-.5));
            for (int side=-1;side<=1;side+=2) {
                double nozzle=loadX+side*1.19;
                fx.line(nozzle,bottom,loadZ,cut.x,cut.y,cut.z,.21,0x6404baff);
                fx.line(nozzle,bottom,loadZ,cut.x,cut.y,cut.z,.064,0xf5ccffff);
                fx.halo(nozzle,bottom,loadZ,.34,0xc456eaff);
            }
            fx.halo(cut.x,cut.y+.09,cut.z,1.32,0xd41185ff);
            fx.halo(cut.x,cut.y+.12,cut.z,.60+.08*Math.cos(t*2),0xffeaffff);
            fx.line(cut.x-.36,cut.y+.026,cut.z,cut.x+.36,cut.y+.026,cut.z,.09,0xfffffccc);
        }
        if (detail) for (var weld:m.welds)
            if (weld!=null && t>weld.start && t-weld.start<13) sparks(fx,weld,t-weld.start);
        pose.popPose();
    }

    private static Vec3 local(Vec3 v,int dx,int dz) {
        return new Vec3(v.x*dx+v.z*dz,v.y,v.z*dx-v.x*dz);
    }

    private static void structure(GantryMesh g,double length,double width,double y,double z,boolean detail,double drop) {
        double end=length/2+.6, rail=width/2+1.12;
        for (int i=-1;i<=1;i+=2) {
            double x=i*end;
            for (int j=-1;j<=1;j+=2) {
                double corner=j*rail;
                double foot=.5-drop;
                g.box(STEEL,x,foot-.28,corner,1.26,.42,1.26);
                g.box(WARNING,x,foot+.08,corner,.9,.34,.9);
                if (y>1.8) {
                    double rise=y-1.75;
                    int n=(int)Math.ceil(rise/5);
                    for(int k=0;k<n;k++) {
                        double h=Math.min(5,rise-k*5);
                        g.box(LATTICE,x,.55+k*5+h/2,corner,.78,h,.78);
                    }
                    if (detail) g.box(MAST,x,.54+rise*.5,corner,.28,rise,.28);
                    g.box(YELLOW,x,y-1.27,corner,.86,.32,.86);
                    g.box(RAM,x,y-.72,corner,.45,.83,.45);
                }
                g.box(STEEL,x,y-.29,corner,1.02,.51,1.04);
                g.box(SLEEVE,x,y+.24,corner,.68,.53,.68);
                g.box(BEACON,x,y+.61,corner,.28,.23,.28);
            }
            int n=(int)Math.ceil(rail/3);
            for (int k=0;k<n;k++)
                g.box(TRACK,x,y-.15,(k+.5)*2*rail/n-rail,.59,.52,2*rail/n);
            g.box(GRAY,x,y+.135,0,.26,.085,rail*2);
            g.box(BOGIE,x,y+.34,z,.92,.42,1.85);
            g.box(YELLOW,x,y+.75,z,.91,.45,1.65);
            g.box(MOTOR,x,y+1.19,z,.85,.6,1.3);
            g.box(STRIPE,x,y+1.56,z,1.02,.22,1.52);
            if (detail) {
                g.box(VENT,x,y+1.8,z,.62,.28,.84);
                g.box(LAMP,x,y+.72,z-.88,.71,.23,.11);
                g.box(BEACON,x,y+2.04,z,.23,.21,.23);
            }
        }
        double span=2*end-.84;
        int bays=(int)Math.ceil(span/4.6);
        for (int side=-1;side<=1;side+=2) {
            double web=z+side*.54;
            g.box(BEAM,0,y+.51,web,span,.20,.32);
            g.box(BEAM,0,y+1.54,web,span,.19,.31);
            g.box(GRAY,0,y+.355,web,span,.10,.14);
            for (int k=0;k<bays;k++) {
                double mid=(k+.5)*span/bays-span/2;
                g.box(TRUSS,mid,y+1.02,web,span/bays,.93,.14);
                if (detail) g.box(YELLOW,mid-span/bays*.5,y+1.02,web,.12,.98,.16);
            }
            if (detail) {
                for (int i=-1;i<=1;i+=2) {
                    g.box(STRIPE,i*(end-1.48),y+.51,web,1.84,.23,.34);
                    g.box(LAMP,i*(end-1.5),y+.27,web,.74,.16,.26);
                }
                g.box(BADGE,0,y+1.04,web+side*.10,Math.min(3.6,span*.38),.8,.12);
            }
        }
        if (detail) {
            g.box(STEEL,0,y+1.56,z,span,.1,.86);
            for (int i=0;i<=bays*2;i++) {
                double pos=span*(i/(bays*2.)-.5);
                g.box(SLEEVE,pos,y+1.89,z+.52,.068,.62,.068);
            }
            g.box(BEAM,0,y+2.19,z+.52,span,.075,.075);
        }
    }

    private static void carrier(GantryMesh g,double x,double y,double z,double a,double bottom,double c,boolean detail) {
        g.box(STEEL,x,y+.11,z,2.24,.41,1.62);
        g.box(CAB,x,y-.31,z,2.05,.53,1.46);
        g.box(DRUM,x,y-.70,z,1.62,.34,1.20);
        for (int i=-1;i<=1;i+=2) {
            g.box(BOGIE,x,y+.22,z+i*.74,1.83,.33,.18);
            g.box(YELLOW,x+i*.89,y-.7,z,.22,.39,1.24);
            if (detail) g.box(LAMP,x,y-.12,z+i*.75,.86,.13,.15);
        }
        g.box(SPREADER,a,bottom+.66,c,2.14,.39,1.16);
        g.box(WARNING,a,bottom+.905,c,2.30,.16,1.2);
        g.box(LOAD,a,bottom+.28,c,1.80,.45,1.02);
        for (int i=-1;i<=1;i+=2) {
            double side=a+i*1.19;
            g.box(MOTOR,side,bottom+.61,c,.34,.65,1.12);
            g.box(STEEL,side,bottom+.19,c,.24,.26,.42);
            g.box(LAMP,side,bottom+.04,c,.13,.16,.21);
            if (detail) {
                g.box(YELLOW,a+i*.94,bottom+.27,c,.12,.55,1.09);
                g.box(STEEL,a+i*.79,bottom+.035,c,.38,.10,1.09);
            }
        }
    }

    private static void cables(GantryMesh g,double x,double y,double z,double a,double bottom,double c) {
        for (int i=-1;i<=1;i+=2) for (int j=-1;j<=1;j+=2) {
            g.line(x+.68*i,y-.79,z+.49*j,a+.9*i,bottom+.98,c+.50*j,.077,0xff192333);
            g.line(x+.61*i,y-.79,z+.49*j,a+.83*i,bottom+.98,c+.50*j,.033,0xff8391a4);
        }
    }

    private static void markers(GantryMesh g,double length,double width,double layer,double y,double z,
                                double t,double retire,boolean verifying) {
        double end=length/2+.6;
        int beacon=(int)(70+150*Math.pow(.5+.5*Math.sin(t*.32),3))<<24|0xff7d18;
        for (int i=-1;i<=1;i+=2) {
            for (int j=-1;j<=1;j+=2) g.halo(i*end,y+.66,j*(width/2+1.12),.58,beacon);
            g.halo(i*end,y+2.12,z,.58,beacon);
        }
        if (retire>20 || layer>y) return;
        int color=verifying || retire>0 ? 0xe258ffac : 0xd36df8ff;
        double h=layer+.072, a=length/2+.07, c=width/2+.07;
        for (int i=-1;i<=1;i+=2) {
            g.line(-a,h,i*c,a,h,i*c,.05,color);
            g.line(i*a,h,-c,i*a,h,c,.05,color);
            for(int j=-1;j<=1;j+=2) {
                g.line(i*a,h,j*c,i*end,h,j*(c+1.05),.056,color);
                g.line(i*a,h,j*c,i*a,h+.48,j*c,.08,color);
                g.halo(i*a,h,j*c,.34,color);
            }
        }
    }

    private static void sparks(GantryMesh g,Weld weld,double age) {
        Vec3 p=weld.point;
        for(int i=0;i<21;i++) {
            double t=age-(i%7)*.35;
            if(t<0) continue;
            double angle=weld.seed*.731+i*2.40;
            double speed=.12+(i*7%13)*.018;
            double vx=speed*Math.cos(angle), vz=speed*Math.sin(angle), vy=.16+(i*5%11)*.024;
            double x=p.x+vx*t,y=p.y+t*(vy-.034*t),z=p.z+vz*t;
            if(y<.01) continue;
            int alpha=(int)(255*(1-ease((t-4)/6.5)));
            if(alpha<=0) continue;
            int rgb=t<1.2?0xffffcb:t<3.8?0xffbd23:0xff5715;
            double streak=Math.min(t,1.14);
            g.line(x,y,z,x-vx*streak,y-(vy-.068*t)*streak,z-vz*streak,.045+i%3*.016,alpha<<24|rgb);
            if(i%3==0) g.halo(x,y,z,.18,(alpha*2/3)<<24|0xff7f00);
        }
    }
}
