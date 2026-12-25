package com.covalent.ifn.mixin;

import appeng.blockentity.misc.ChargerBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import com.covalent.ifn.workshop.ServiceNode;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=ChargerBlockEntity.class,remap=false)
abstract class ChargerCaptureMixin {
    @Redirect(method="doWork",at=@At(value="INVOKE",target="Lappeng/util/inv/AppEngInternalInventory;setItemDirect(ILnet/minecraft/world/item/ItemStack;)V"))
    private void ifn$charged(AppEngInternalInventory inv,int slot,ItemStack result) {
        var device=(ChargerBlockEntity)(Object)this;
        var before=ServiceNode.watched(device)?inv.getStackInSlot(slot).copyWithCount(1):ItemStack.EMPTY;
        inv.setItemDirect(slot,result);
        if (!before.isEmpty()) ServiceNode.capture(device,List.of(before),result,"charge",1);
    }
}
