package com.covalent.ifn.mixin;

import appeng.api.networking.ticking.TickRateModulation;
import appeng.me.service.TickManagerService;
import appeng.me.service.helpers.TickTracker;
import com.covalent.ifn.factory.ChannelGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TickManagerService.class)
public abstract class GridWorkAdmissionMixin {
    @Inject(method = "unsafeTickingRequest", at = @At("HEAD"), cancellable = true)
    private void ifn$checkWork(TickTracker tracker, int elapsed, CallbackInfoReturnable<TickRateModulation> ci) {
        if (ChannelGate.blocksWork(tracker.getNode())) ci.setReturnValue(TickRateModulation.IDLE);
    }
}
