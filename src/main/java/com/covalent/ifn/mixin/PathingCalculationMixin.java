package com.covalent.ifn.mixin;

import appeng.api.networking.IGrid;
import appeng.me.GridNode;
import appeng.me.GridConnection;
import appeng.me.pathfinding.IPathItem;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.NetworkTopology;
import org.spongepowered.asm.mixin.Unique;
import java.util.ArrayList;
import java.util.Set;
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
    @Shadow @Final private Set<IPathItem> visited;
    @Shadow @Final private Set<GridNode> channelNodes;
    @Unique private int ifn$controllers;
    @Shadow @Final private Set<GridNode> multiblocksWithChannel;
    @Shadow private int channelsByBlocks;
    @Shadow private int channelsInUse;
    @Unique private AddressAuthority ifn$authority;
    @Unique private ArrayList<IPathItem> ifn$discovery;

    @Inject(method = "enqueue", at = @At("RETURN"))
    private void ifn$rememberOrder(IPathItem item, int queue, CallbackInfo ci) {
        if (ifn$discovery == null) {
            if (!(grid instanceof appeng.me.Grid network) || network.size() < 256) return;
            ifn$discovery = new ArrayList<>(network.size() * 2);
        }
        ifn$discovery.add(item);
    }

    @Inject(method = "propagateAssignments", at = @At("HEAD"), cancellable = true)
    private void ifn$propagateInReverse(CallbackInfo ci) {
        if (ifn$discovery == null || visited.size() != ifn$discovery.size() + ifn$controllers) return;
        for (int i = ifn$discovery.size() - 1; i >= 0; i--) {
            var item = ifn$discovery.get(i);
            if (item instanceof GridNode node) {
                boolean allocated = channelNodes.contains(node);
                channelsByBlocks += node.propagateChannelsUpwards(allocated);
                if (allocated) channelsInUse++;
            } else {
                channelsByBlocks += ((GridConnection) item).propagateChannelsUpwards();
            }
        }
        for (var member : multiblocksWithChannel) member.incrementChannelCount(1);
        ci.cancel();
    }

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
        if (ifn$discovery != null) {
            for (var ignored : grid.getMachineNodes(appeng.blockentity.networking.ControllerBlockEntity.class)) ifn$controllers++;
            for (var ignored : grid.getMachineNodes(com.covalent.ifn.block.RootControllerUnitBlockEntity.class)) ifn$controllers++;
        }
        ifn$authority = NetworkTopology.authority(grid);
        if (ifn$authority != null) ChannelGate.prune(grid);
    }

    @Inject(method = "tryUseChannel", at = @At("HEAD"), cancellable = true)
    private void ifn$channelGate(GridNode start, CallbackInfoReturnable<Boolean> cir) {
        if (ChannelGate.reason(start, ifn$authority) != ChannelGate.Deny.NONE) {
            cir.setReturnValue(false);
        }
    }
}
