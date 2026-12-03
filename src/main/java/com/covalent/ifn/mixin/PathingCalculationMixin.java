package com.covalent.ifn.mixin;

import appeng.api.networking.IGrid;
import appeng.me.GridNode;
import appeng.me.pathfinding.PathingCalculation;
import com.covalent.ifn.factory.ChannelGate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PathingCalculation.class)
public abstract class PathingCalculationMixin {

    @Inject(method = "tryUseChannel", at = @At("HEAD"), cancellable = true)
    private void ifn$channelGate(GridNode start, CallbackInfoReturnable<Boolean> cir) {
        if (ChannelGate.shouldDeny(start)) {
            cir.setReturnValue(false);
        }
    }
}
