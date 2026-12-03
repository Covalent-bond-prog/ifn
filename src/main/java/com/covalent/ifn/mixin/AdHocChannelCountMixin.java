package com.covalent.ifn.mixin;

import appeng.me.GridNode;
import appeng.me.service.PathingService;
import com.covalent.ifn.factory.ChannelGate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashSet;

@Mixin(PathingService.class)
public abstract class AdHocChannelCountMixin {
    @WrapOperation(method = "calculateAdHocChannels", at = @At(value = "INVOKE",
            target = "Ljava/util/HashSet;contains(Ljava/lang/Object;)Z"))
    private boolean ifn$skipDenied(HashSet<?> ignored, Object node, Operation<Boolean> original) {
        return original.call(ignored, node) || node instanceof GridNode n && ChannelGate.shouldDeny(n);
    }
}
