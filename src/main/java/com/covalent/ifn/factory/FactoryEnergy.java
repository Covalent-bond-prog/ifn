package com.covalent.ifn.factory;

import appeng.api.config.*;
import appeng.api.networking.energy.IAEPowerStorage;
import com.covalent.ifn.block.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.capabilities.Capabilities;
import java.util.*;

public final class FactoryEnergy {
    private final FactoryControllerPanelBlockEntity panel;
    private List<EnergyHatchBlockEntity> inputs=List.of(), outputs=List.of();
    private FactoryShape shape;
    private long stored, capacity, tick=Long.MIN_VALUE;
    private int idle, dry, idlePaid;
    private long fresh, pushed, lastPush=Long.MIN_VALUE, externalDelivered, inputRate;
    private boolean external, reserveFirst, enabled, servicing;
    public FactoryEnergy(FactoryControllerPanelBlockEntity panel) { this.panel=panel; }

    private void layout() {
        var current=panel.shape();
        if(current==null || !panel.master()) { shape=null; inputs=outputs=List.of(); capacity=0; return; }
        long now=panel.getLevel().getGameTime();
        if(current.equals(shape) && tick!=Long.MIN_VALUE && Math.floorMod(now + panel.getBlockPos().hashCode(), 20)!=0) return;
        shape=current;
        var in=new ArrayList<EnergyHatchBlockEntity>(); var out=new ArrayList<EnergyHatchBlockEntity>();
        long cap=0; int load=2;
        for(var pos:FactoryPattern.parts(current.origin(),current.rotation())) {
            var be=panel.getLevel().getBlockEntity(pos);
            if(be instanceof EnergyHatchBlockEntity h) {
                (h.isInput()?in:out).add(h); cap+=h.limit();
                int legacy=h.takeLegacy(); if(legacy>0) stored+=legacy;
            } else if(be instanceof MemorySlotBlockEntity m) load+=(m.capacityBytes()+1023)/1024;
            else if(be instanceof FactoryDriveBlockEntity d) {
                var inv=d.getInternalInventory();
                for(int i=0;i<inv.size();i++) if(!inv.getStackInSlot(i).isEmpty()) load+=2;
            }
        }
        inputs=in; outputs=out; inputRate=in.stream().mapToLong(EnergyHatchBlockEntity::limit).sum(); capacity=cap; stored=Math.min(stored,capacity);
        idle=load+panel.bus().slotsUsed();
    }

    public void update() {
        if(servicing || !panel.master() || !panel.formed()) return;
        long now=panel.getLevel().getGameTime();
        if(tick==now) return;
        servicing=true;
        try {
            layout(); tick=now; fresh=0;externalDelivered=0;
            if(lastPush==Long.MIN_VALUE || now-lastPush>1)pushed=0;
            long before=stored;
            idlePaid=(int)Math.min(idle,stored);
            stored-=idlePaid;pushed=Math.min(stored,pushed);
            boolean live=false;
            for(var h:inputs) {
                int available=h.external(h.limit(),true);
                live|=available>0;
                int room=(int)Math.min(Integer.MAX_VALUE,Math.max(0,capacity-stored));
                int pulled=h.external(Math.min(available,room),false);
                fresh+=pulled; stored+=pulled;
            }
            payIdle();
            boolean previous=external;int prevDry=dry;
            if(live) {external=true;dry=0;}
            else if(external && ++dry>=100) {external=false;dry=0;}
            if(before!=stored || previous!=external || dry!=prevDry) panel.setChanged();
        } finally {servicing=false;}
    }
    private void payIdle() {
        int extra=(int)Math.min(stored, idle-idlePaid);
        idlePaid+=extra;
        stored-=extra;
        pushed=Math.min(stored,pushed);
        fresh=Math.min(stored,fresh);
    }

    public boolean powered() {
        if (!panel.master() || !panel.formed()) return false;
        update();
        return idle>0 && idlePaid==idle;
    }

    public int receive(EnergyHatchBlockEntity h,int amount,boolean simulate) {
        if(!simulate)update();
        if(servicing || !inputs.contains(h)) return 0;
        int moved=(int)Math.max(0,Math.min(capacity-stored,Math.min(amount,h.remaining())));
        if(!simulate && moved>0) {h.use(moved);stored+=moved;pushed=Math.min(inputRate,pushed+moved);payIdle();lastPush=tick;external=true;dry=0;panel.setChanged();}
        return moved;
    }
    public int extract(EnergyHatchBlockEntity h,int amount,boolean simulate) {
        if(!simulate)update();
        if(!enabled || servicing || !outputs.contains(h)) return 0;
        int want=Math.max(0,Math.min(amount,h.remaining()));
        int held=(int)Math.min(want,stored);
        int moved, fromPush=0;
        if(reserveFirst || !external) moved=held;
        else {
            boolean current=tick==panel.getLevel().getGameTime();
            want=(int)Math.min(want,inputRate-(current?externalDelivered:0));
            int pulledHeld=(int)Math.min(Math.min(held,want),current?fresh:0);
            if(lastPush!=Long.MIN_VALUE && panel.getLevel().getGameTime()-lastPush<=1)
                fromPush=(int)Math.min(pushed,Math.min(held,want)-pulledHeld);
            held=pulledHeld+fromPush;
            moved=held;
            servicing=true;
            try {for(var in:inputs) moved+=in.external(want-moved,simulate);}
            finally {servicing=false;}
        }
        if(!simulate && moved>0) {
            stored-=held;
            fresh=Math.max(0,fresh-(held-fromPush));
            pushed=Math.min(stored,Math.max(0,pushed-fromPush));
            if(external && !reserveFirst)externalDelivered+=moved;
            h.use(moved);panel.setChanged();
        }
        return moved;
    }

    public long send(Direction side,long amount) {
        update();
        if(!enabled || servicing || amount<=0)return 0;
        long delivered=0;
        for(var hatch:outputs){
            if(delivered==amount)break;
            var target=hatch.getBlockPos().relative(side);
            if(!panel.getLevel().isLoaded(target) || panel.getLevel().getBlockEntity(target) instanceof EnergyHatchBlockEntity)continue;
            var sink=panel.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,target,side.getOpposite());
            if(sink==null || !sink.canReceive())continue;
            int available=extract(hatch,(int)Math.min(Integer.MAX_VALUE,amount-delivered),true);
            int requested=Math.clamp(sink.receiveEnergy(available,true),0,available);
            int offered=extract(hatch,requested,false);
            if(offered==0)continue;
            servicing=true;
            try{
                int accepted=Math.clamp(sink.receiveEnergy(offered,false),0,offered);
                delivered+=accepted;stored+=offered-accepted;
            }finally{servicing=false;panel.setChanged();}
        }
        return delivered;
    }
    public boolean consume(long fe) {
        if (fe <= 0 || servicing || !powered() || stored < fe) return false;
        stored -= fe;
        pushed = Math.min(pushed, stored);
        fresh = Math.min(fresh, stored);
        panel.setChanged();
        return true;
    }
    public long stored() {return stored;}
    public long capacity() {return capacity;}
    public boolean enabled() {return enabled;}
    public String status() {update();return stored+"/"+capacity+" FE · idle "+idle+" FE/t · output "+(enabled?"on":"off")+" · reserve-first "+reserveFirst+" · "+(external?"external ("+dry+"/100)":"reserve");}
    public void configure(boolean output,boolean value) {if(output) enabled=value;else reserveFirst=value;panel.setChanged();}
    public void save(CompoundTag t) {t.putLong("stored",stored);t.putBoolean("external",external);t.putInt("dry",dry);t.putBoolean("reserveFirst",reserveFirst);t.putBoolean("output",enabled);}
    public void load(CompoundTag t) {stored=Math.max(0,t.getLong("stored"));external=t.getBoolean("external");dry=t.getInt("dry");reserveFirst=t.getBoolean("reserveFirst");enabled=t.getBoolean("output");shape=null;tick=Long.MIN_VALUE;}
}
