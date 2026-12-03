package com.covalent.ifn.block;

import appeng.api.config.*;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.blockentity.AEBaseBlockEntity;
import com.covalent.ifn.factory.*;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

public class EnergyHatchBlockEntity extends AEBaseBlockEntity implements IEnergyStorage, IFactoryDevice {
    private long tick=Long.MIN_VALUE;
    private int spent,legacy;
    private FactoryControllerPanelBlockEntity master;
    private com.covalent.ifn.factory.FactoryShape ownerShape;
    public EnergyHatchBlockEntity(BlockPos pos, BlockState state) { super(IfnBlockEntities.ENERGY_HATCH.get(),pos,state); }
    public String factoryDeviceName() {return getBlockState().getBlock().getName().getString();}
    public int factoryChannels() {return 0;}
    public boolean needsFactoryAddress() {return true;}
    public int limit() {return (int)Math.min(Integer.MAX_VALUE,PowerUnit.AE.convertTo(PowerUnit.FE,((EnergyHatchBlock)getBlockState().getBlock()).limit()));}
    public boolean isInput() {return ((EnergyHatchBlock)getBlockState().getBlock()).input();}
    public boolean isOutput() {return !isInput();}
    private boolean owns(FactoryControllerPanelBlockEntity p) {
        if(p==null || p.isRemoved() || !p.master() || !p.formed())return false;
        var shape=p.shape();
        if(p==master && shape.equals(ownerShape))return true;
        if(!FactoryPattern.parts(shape.origin(),shape.rotation()).contains(worldPosition))return false;
        ownerShape=shape;return true;
    }
    private FactoryEnergy pool() {
        if(level==null || level.isClientSide) return null;
        if(!owns(master)) {
            master=null;
            for(var pos:BlockPos.betweenClosed(worldPosition.offset(-3,-1,-3),worldPosition.offset(3,1,3)))
                if(level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity p && owns(p)) {master=p;break;}
        }
        return master==null?null:master.power();
    }
    public int remaining() {long now=level.getGameTime();if(now!=tick){tick=now;spent=0;}return limit()-spent;}
    public void use(int amount) {spent+=amount;}
    public int takeLegacy() {int result=legacy;legacy=0;if(result>0)setChanged();return result;}
    private static final class OpAdapter {
        @SuppressWarnings("unchecked")
        static final net.neoforged.neoforge.capabilities.BlockCapability<?,Direction> CAP =
            (net.neoforged.neoforge.capabilities.BlockCapability<?,Direction>)net.neoforged.neoforge.capabilities.BlockCapability.getAll().stream()
                .filter(c->c.name().equals(net.minecraft.resources.ResourceLocation.parse("brandonscore:op")) && c.contextClass()==Direction.class
                    && IEnergyStorage.class.isAssignableFrom(c.typeClass())).findFirst().orElse(null);
    }
    public int external(int request,boolean simulate) {
        int want=Math.min(request,remaining()),got=0;
        for(Direction face:Direction.values()) {
            if(got>=want) break;
            var at=worldPosition.relative(face);
            if(!level.isLoaded(at) || level.getBlockEntity(at) instanceof EnergyHatchBlockEntity) continue;
            int n=want-got;
            var fe=level.getCapability(Capabilities.EnergyStorage.BLOCK,at,face.getOpposite());
            if((fe==null || !fe.canExtract()) && OpAdapter.CAP!=null && level.getCapability(OpAdapter.CAP,at,face.getOpposite()) instanceof IEnergyStorage op)fe=op;
            if(fe!=null && fe.canExtract()) got+=Math.clamp(fe.extractEnergy(n,simulate),0,n);
            else if(level.getBlockEntity(at) instanceof IAEPowerStorage cell && cell.isAEPublicPowerStorage() && cell.getPowerFlow().isAllowExtraction()) {
                double ae=PowerUnit.FE.convertTo(PowerUnit.AE,n);
                double amount=cell.extractAEPower(ae,simulate?Actionable.SIMULATE:Actionable.MODULATE,PowerMultiplier.ONE);
                got+=Math.clamp((int)PowerUnit.AE.convertTo(PowerUnit.FE,amount),0,n);
            }
        }
        if(!simulate) use(got);
        return got;
    }
    public int receiveEnergy(int amount,boolean simulate) {var p=pool();return p==null || !isInput()?0:p.receive(this,amount,simulate);}
    public int extractEnergy(int amount,boolean simulate) {var p=pool();return p==null || isInput()?0:p.extract(this,amount,simulate);}
    public int getEnergyStored() {var p=pool();return p==null?0:(int)Math.min(Integer.MAX_VALUE,p.stored());}
    public int getMaxEnergyStored() {var p=pool();return p==null?0:(int)Math.min(Integer.MAX_VALUE,p.capacity());}
    public boolean canExtract() {var p=pool();return isOutput() && p!=null && p.enabled();}
    public boolean canReceive() {return isInput() && pool()!=null;}
    public void saveAdditional(CompoundTag t,HolderLookup.Provider r) {super.saveAdditional(t,r);if(legacy>0)t.putInt("energy",legacy);}
    public void loadTag(CompoundTag t,HolderLookup.Provider r) {super.loadTag(t,r);legacy=Math.max(0,t.getInt("energy"));}
}
