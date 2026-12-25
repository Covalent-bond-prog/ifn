package com.covalent.ifn.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import appeng.crafting.CraftingEvent;
import com.covalent.ifn.workshop.ServiceNode;
import java.util.*;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.CraftingInput;
import org.spongepowered.asm.mixin.Unique;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import com.covalent.ifn.api.workshop.IndustrialProcesses;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=MolecularAssemblerBlockEntity.class,remap=false)
abstract class AssemblerCaptureMixin {
    @Unique private List<ItemStack> ifn$inputs;
    @Unique private ItemStack ifn$product;
    @Redirect(method="tickingRequest", at=@At(value="INVOKE",target="Lappeng/crafting/CraftingEvent;fireAutoCraftingEvent(Lnet/minecraft/world/level/Level;Lappeng/api/crafting/IPatternDetails;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)V"))
    private void ifn$completed(Level level, IPatternDetails pattern, ItemStack output, Container grid) {
        CraftingEvent.fireAutoCraftingEvent(level,pattern,output,grid);
        var assembler=(MolecularAssemblerBlockEntity)(Object)this;
        if (!ServiceNode.watched(assembler)) return;
        var inputs=new ArrayList<ItemStack>();
        for (int i=0;i<grid.getContainerSize();i++) inputs.add(grid.getItem(i).copyWithCount(1));
        ifn$inputs=inputs;
        ifn$product=output.copy();
    }

    @Redirect(method="tickingRequest", at=@At(value="INVOKE",target="Lappeng/blockentity/crafting/IMolecularAssemblerSupportedPattern;getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/core/NonNullList;"))
    private NonNullList<ItemStack> ifn$remainders(IMolecularAssemblerSupportedPattern plan,CraftingInput grid) {
        var slots=ifn$inputs;
        var output=ifn$product;
        ifn$inputs=null;
        ifn$product=null;
        var remaining=plan.getRemainingItems(grid);
        if (slots!=null) ServiceNode.capture((MolecularAssemblerBlockEntity)(Object)this,slots,
                IndustrialProcesses.expand(slots,remaining),output,"craft",1);
        return remaining;
    }
}
