package com.covalent.ifn.mixin;

import appeng.me.Grid;
import appeng.me.service.PathingService;
import com.covalent.ifn.factory.IIfnChannelService;
import com.covalent.ifn.factory.IfnChannelService;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PathingService.class)
public abstract class PathingServiceMixin {
    @Shadow @Final private Grid grid;
    @Shadow private boolean reboot;

    @Inject(method = "onServerEndTick", at = @At("HEAD"))
    private void ifn$addressNewEndpoints(CallbackInfo ci) {
        if (reboot && !grid.isEmpty()) {
            ((IfnChannelService) grid.getService(IIfnChannelService.class)).beforePathing();
        }
    }
}
