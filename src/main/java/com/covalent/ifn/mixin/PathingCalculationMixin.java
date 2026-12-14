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

    @Shadow @Final private IGrid grid;

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
            method = {"<init>", "propagateAssignments"},
            at = @At(value = "INVOKE", target = "Lappeng/api/networking/IGrid;getMachineNodes(Ljava/lang/Class;)Ljava/lang/Iterable;"),
            remap = false)
    private Iterable<appeng.api.networking.IGridNode> ifn$controllerFaces(IGrid grid, Class<?> machine,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Iterable<appeng.api.networking.IGridNode>> original) {
        var nodes = original.call(grid, machine);
        if (machine != appeng.blockentity.networking.ControllerBlockEntity.class) return nodes;
        return com.google.common.collect.Iterables.concat(nodes,
                grid.getMachineNodes(com.covalent.ifn.block.RootControllerUnitBlockEntity.class));
    }

    @Inject(method = "compute", at = @At("HEAD"))
    private void ifn$prune(CallbackInfo ci) {
        ChannelGate.prune(grid);
    }

    @Inject(method = "tryUseChannel", at = @At("HEAD"), cancellable = true)
    private void ifn$channelGate(GridNode start, CallbackInfoReturnable<Boolean> cir) {
        if (ChannelGate.shouldDeny(start)) {
            cir.setReturnValue(false);
        }
    }
}
