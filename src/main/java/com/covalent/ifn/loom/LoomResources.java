package com.covalent.ifn.loom;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.fml.ModList;

public final class LoomResources {
    public static String kind(ItemStack stack) {
        for (Class<?> cls=stack.getItem().getClass(); cls!=null; cls=cls.getSuperclass()) {
            if (cls.getName().equals("thelm.packagedauto.item.PackageItem")
                    || cls.getName().equals("thelm.packagedauto.item.VolumePackageItem")) return "package";
        }
        return "item";
    }

    public static List<String> inspect(ServerLevel level, BlockPos pos, Direction side) throws IOException {
        var rows=new ArrayList<String>();
        var items=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,side);
        if(items!=null) {
            rows.add("item slots "+items.getSlots());
            for(int i=0;i<items.getSlots() && rows.size()<24;i++) {
                var stack=items.getStackInSlot(i);
                if(!stack.isEmpty()) rows.add(kind(stack)+" ["+i+"] "+BuiltInRegistries.ITEM.getKey(stack.getItem())+" × "+stack.getCount());
            }
        }
        var fluids=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,side);
        if(fluids!=null) {
            rows.add("fluid tanks "+fluids.getTanks());
            for(int i=0;i<Math.min(fluids.getTanks(),16);i++) {
                var stack=fluids.getFluidInTank(i);
                if(!stack.isEmpty()) rows.add("fluid "+BuiltInRegistries.FLUID.getKey(stack.getFluid())+" "+stack.getAmount()+" mB");
            }
        }
        var energy=level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,side);
        if(energy!=null) rows.add("energy "+energy.getEnergyStored()+"/"+energy.getMaxEnergyStored()+" FE");
        if(ModList.get().isLoaded("mekanism")) chemicals(level,pos,side,rows);
        var be=level.getBlockEntity(pos);
        if(be!=null && ModList.get().isLoaded("botania")) {
            try {
                var receiver=Class.forName("vazkii.botania.api.mana.ManaReceiver");
                if(receiver.isInstance(be)) rows.add("mana "+receiver.getMethod("getCurrentMana").invoke(be)+" mana");
            } catch(ReflectiveOperationException | LinkageError ex) {rows.add("E_ADAPTER botania");}
        }
        return List.copyOf(rows);
    }

    private static void chemicals(ServerLevel level,BlockPos pos,Direction side,List<String> rows) {
        try {
            Object type=Class.forName("mekanism.common.capabilities.Capabilities").getField("CHEMICAL").get(null);
            @SuppressWarnings("unchecked")
            var cap=(BlockCapability<Object,Direction>)type.getClass().getMethod("block").invoke(type);
            Object handler=level.getCapability(cap,pos,side);
            if(handler==null) return;
            var api=Class.forName("mekanism.api.chemical.IChemicalHandler");
            int count=(int)api.getMethod("getChemicalTanks").invoke(handler);
            rows.add("chemical tanks "+count);
            var stackType=Class.forName("mekanism.api.chemical.ChemicalStack");
            for(int i=0;i<Math.min(count,16);i++) {
                Object stack=api.getMethod("getChemicalInTank",int.class).invoke(handler,i);
                long amount=(long)stackType.getMethod("getAmount").invoke(stack);
                if(amount>0) rows.add("chemical "+stackType.getMethod("getTypeRegistryName").invoke(stack)+" "+amount);
            }
        } catch(ReflectiveOperationException | LinkageError ex) {rows.add("E_ADAPTER mekanism");}
    }
    private LoomResources() {}
}
