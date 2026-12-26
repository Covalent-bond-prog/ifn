package com.covalent.ifn.builder;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static com.covalent.ifn.registry.IfnBlocks.*;

final class IndustrialPlans {
    private IndustrialPlans() {}

    private static final Block STEEL = Blocks.POLISHED_DEEPSLATE;
    private static final Block DARK = Blocks.POLISHED_BLACKSTONE;
    private static final Block WHITE = Blocks.SMOOTH_QUARTZ;
    private static final Block HOT = Blocks.WAXED_CUT_COPPER;
    private static final Block COLD = Blocks.WAXED_OXIDIZED_CUT_COPPER;
    private static final Block GRATE = Blocks.WAXED_COPPER_GRATE;
    private static final Block GOLD = Blocks.YELLOW_CONCRETE;
    private static final Block AMBER = Blocks.OCHRE_FROGLIGHT;
    private static final Block PEARL = Blocks.PEARLESCENT_FROGLIGHT;

    static Block petrochemical(int x, int y, int z) {
        int u=Math.min(x,23-x);
        int bay=(z+4)/8;
        int offset=Math.abs(z-8*bay);
        Block line=x<12 ? HOT : COLD;
        if (y==14) {
            if (u==10 && z>=4 && z<=27) return WORKSHOP_STRIP_LIGHT.get();
            if (u==5 && offset<=1 && bay>=1 && bay<=3) return RADIATOR.get();
            if (u==3 && z%4==1) return WORKSHOP_GRID_LIGHT.get();
            if (z==3 || z==28) return WORKSHOP_LIGHT.get();
            return HEATPROOF_WALL.get();
        }

        if (u>=9 && z>=25) {
            if (u==9) {
                if (z==25 && y<=10) return y%4==1 ? GOLD : STEEL;
                if (z==27 && y<=12) return y%3==0 ? DARK : line;
            }
            if (u>=10 && z<=28 && y<=10) {
                if (y==0 || y==9 || y==10) return y==9 ? HOT : DARK;
                if (z==25) {
                    if (y==4 || y==8) return STEEL;
                    return u==10 ? Blocks.ORANGE_STAINED_GLASS : Blocks.YELLOW_STAINED_GLASS;
                }
                if (z==26) return AMBER;
                return y%4==0 ? STEEL : Blocks.DEEPSLATE_TILES;
            }
            if (z==27 && y==12) return line;
        }

        if (bay>=1 && bay<=3) {
            int a=Math.abs(u-5);
            int radius=bay==2 ? 1 : 2;
            boolean inside=Math.max(a,offset)<=radius && a+offset<2*radius;
            int cap=bay==1 ? 6 : bay==2 ? 11 : 8;
            if (inside && y<=cap) {
                if (y==0) return a+offset>=radius ? DARK : line;
                if (y==1 || y==cap) return STEEL;
                if (y==cap-1) return bay==2 ? GOLD : line;
                if (u==5+radius && offset==0) return bay==2 ? Blocks.ORANGE_STAINED_GLASS : Blocks.CYAN_STAINED_GLASS;
                if (u==4+radius && offset==0) return bay==2 ? AMBER : Blocks.SEA_LANTERN;
                if (bay==2) return y%3==1 ? STEEL : line;
                if (Math.max(a,offset)==radius || a+offset==3) return y==3 ? Blocks.LIGHT_GRAY_CONCRETE : WHITE;
                return null;
            }
            if (a+offset<=1 && y==cap+1) return line;
            if (offset==0 && u>=5 && u<=8 && y==cap+1) return line;
            if (u==8 && offset==0 && y>=Math.min(cap+1,9) && y<=Math.max(cap+1,9)) return line;
            if (offset==0 && u==5 && y>cap+1 && y<=13) return Blocks.CHAIN;
            if (offset==0 && u>=5+radius && u<=8 && y==1) return line;
            if (offset==0 && u==8 && y==2) return Blocks.WAXED_CHISELED_COPPER;
        }

        if (z>=4 && z<=27) {
            if (u==8 && y==9) return z%4==2 ? STEEL : line;
            if (u==9 && y==10) return z%4==2 ? DARK : GOLD;
            if (u==8 && y==5) return GRATE;
        }
        if (z==4 || z==12 || z==20 || z==27) {
            if (u==8 && y<9) return y==4 ? GOLD : STEEL;
            if (u>=8 && y==11) return u==8 || u==11 ? STEEL : line;
            if (u==11 && y==10) return WORKSHOP_GRID_LIGHT.get();
            if (u==9 && y>=12) return Blocks.CHAIN;
            if (u>=3 && u<8 && y==5) return GRATE;
            if (u==3 && y<5) return STEEL;
        }
        if (u==9 && y==0 && z<=24 && z>=3) return z%4<2 ? Blocks.YELLOW_CARPET : Blocks.BLACK_CARPET;
        if (u==2 && z%4==0 && y>0 && y<12) return y==3 || y==10 ? AMBER : STEEL;
        return null;
    }

    static Block pandora(int x, int y, int z) {
        int a=Math.abs(2*x-25), b=Math.abs(2*z-25), c=Math.abs(2*y-13);
        int r=a*a+b*b, near=Math.min(a,b), far=Math.max(a,b);
        int band=Math.min(y,13-y);
        boolean emitter=near==5 && far==13;
        if (y==14) {
            if (emitter) return WORKSHOP_RAY_LIGHT.get();
            if (r<=10) return WORKSHOP_RING_LIGHT.get();
            if (far==19 && near<=15) return WORKSHOP_STRIP_LIGHT.get();
            if (far>=13 && far<=17 && near>=9 && near<=13) return RADIATOR.get();
            if (r>=82 && r<=110) return WORKSHOP_GRID_LIGHT.get();
            return SHIELDED_WALL.get();
        }
        if (emitter) return y==0 ? Blocks.AMETHYST_BLOCK : null;

        int sphere=r+c*c;
        if (sphere<=38) {
            if (sphere<=14) return PEARL;
            if (c==1) return near==1 ? Blocks.MAGENTA_STAINED_GLASS : Blocks.PURPLE_STAINED_GLASS;
            if (near==1) return Blocks.AMETHYST_BLOCK;
            return c==5 ? WHITE : Blocks.PURPUR_BLOCK;
        }

        if (band==0 && r<138) {
            if (r<=18) return PEARL;
            if (r<=52) return COLD;
            if (r<74) return DARK;
            if (near<=1) return Blocks.SEA_LANTERN;
            return r<106 ? STEEL : WHITE;
        }
        if (band==1 && r<=90) {
            if (r<22) return Blocks.AMETHYST_BLOCK;
            if (r<54) return Blocks.PURPLE_STAINED_GLASS;
            return far==7 && near==3 ? PEARL : DARK;
        }
        if (band==2 && r>=66 && r<=138) {
            if (near==1) return PEARL;
            return r<94 ? Blocks.AMETHYST_BLOCK : WHITE;
        }
        if (band==3 && near>=5 && far==7) return COLD;
        if (near==7 && far==9) {
            if (band<2) return STEEL;
            if (band==3 || band==6) return WHITE;
            return DARK;
        }
        if (a==9 && b==9) return band==2 || band==5 ? PEARL : Blocks.AMETHYST_BLOCK;

        if (z<5 && a<5) return null;
        if (z<=3) {
            if (y<3) return null;
            if (y==3) return z==3 && (a==9 || a==17) ? PEARL : STEEL;
        }
        if (far==21 && near<=17) {
            if (band==0 || band==6) return STEEL;
            if (near==5 || near==15) return COLD;
            if (near==3 || near==13) return PEARL;
            return Blocks.DEEPSLATE_TILES;
        }
        if (far==19 && near<=17) {
            if (near==1 || near==9 || near==17) return band==3 ? Blocks.SEA_LANTERN : WHITE;
            if (band==0 || band==6) return DARK;
            if (near==3 || near==13) return Blocks.PURPLE_STAINED_GLASS;
            return band==1 || band==5 ? RADIATOR.get() : COLD;
        }
        if (far==17 && near<=17) {
            if (band==0) return near==9 || near==1 ? WHITE : RADIATOR.get();
            if (band==1 && near%4==1) return STEEL;
            if (band==6) return near==5 || near==13 ? PEARL : STEEL;
        }
        if (near==15 && far==15) return band%3==0 ? WHITE : STEEL;
        return null;
    }
}
