package com.covalent.ifn.mixin;

import appeng.me.GridConnection;
import appeng.me.GridNode;
import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GridNode.class)
abstract class GridConnectionSnapshotMixin {
    @Unique private ImmutableList<GridConnection> ifn$snapshot;

    @WrapOperation(method = {"getConnections", "getPossibleOptions"}, at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/ImmutableList;copyOf(Ljava/util/Collection;)Lcom/google/common/collect/ImmutableList;"))
    private ImmutableList<GridConnection> ifn$connections(Collection<GridConnection> connections,
            Operation<ImmutableList<GridConnection>> copy) {
        if (ifn$snapshot == null) ifn$snapshot = copy.call(connections);
        return ifn$snapshot;
    }

    @Inject(method = {"addConnection", "removeConnection"}, at = @At("HEAD"))
    private void ifn$invalidateConnections(CallbackInfo ci) {
        ifn$snapshot = null;
    }

    @Inject(method = "setControllerRoute", at = @At(value = "INVOKE",
            target = "Ljava/util/List;remove(Ljava/lang/Object;)Z"))
    private void ifn$reorderConnections(CallbackInfo ci) {
        ifn$snapshot = null;
    }

    @Inject(method = "destroy", at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V"))
    private void ifn$clearConnections(CallbackInfo ci) {
        ifn$snapshot = null;
    }
}
