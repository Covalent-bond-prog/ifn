package com.covalent.ifn.mixin;

import appeng.api.networking.ticking.TickRateModulation;
import appeng.blockentity.misc.InscriberBlockEntity;
import com.covalent.ifn.api.workshop.IndustrialProcesses;
import com.covalent.ifn.workshop.ServiceNode;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=InscriberBlockEntity.class,remap=false)
abstract class InscriberCaptureMixin {

    @Inject(method="tickingRequest",at=@At(value="INVOKE",target="Lappeng/blockentity/misc/InscriberBlockEntity;setProcessingTime(I)V",ordinal=0))
    private void ifn$inscribed(CallbackInfoReturnable<TickRateModulation> ci) {
        var device=(InscriberBlockEntity)(Object)this;
        if (!ServiceNode.watched(device)) return;
        var inv=device.getInternalInventory();
        var task=device.getTask();
        if (task==null) return;
        var slots=List.of(inv.getStackInSlot(0).copyWithCount(1),inv.getStackInSlot(1).copyWithCount(1),inv.getStackInSlot(2).copyWithCount(1));
        ServiceNode.capture(device,slots,IndustrialProcesses.plates(slots,task.getProcessType()),task.getResultItem(),"inscribe",1);
    }
}
