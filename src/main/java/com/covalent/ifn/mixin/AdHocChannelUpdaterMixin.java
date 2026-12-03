package com.covalent.ifn.mixin;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.me.GridNode;
import appeng.me.pathfinding.AdHocChannelUpdater;
import com.covalent.ifn.factory.ChannelGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AdHocChannelUpdater.class)
public abstract class AdHocChannelUpdaterMixin {
    @Inject(method = "visitNode", at = @At("HEAD"), cancellable = true)
    private void ifn$checkChannel(IGridNode node, CallbackInfoReturnable<Boolean> ci) {
        if (node instanceof GridNode n && node.hasFlag(GridFlags.REQUIRE_CHANNEL) && ChannelGate.shouldDeny(n)) {
            n.setAdHocChannels(0);
            ci.setReturnValue(true);
        }
    }
}
