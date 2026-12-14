package com.covalent.ifn.mixin;

import appeng.api.networking.GridFlags;
import appeng.me.GridNode;
import appeng.api.networking.IGrid;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.NetworkTopology;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.covalent.ifn.factory.ChannelGate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.moakiee.thunderbolt.core.channel.BorrowedCapacityCalculator", remap = false)
abstract class ThunderboltChannelsMixin {
    @Inject(method = "solve", at = @At("HEAD"), require = 0)
    private static void ifn$lookupAuthority(CallbackInfoReturnable<?> ci, @Local(argsOnly = true) IGrid grid,
            @Share("ifnAuthority") LocalRef<AddressAuthority> authority) {
        authority.set(NetworkTopology.authority(grid));
    }

    @WrapOperation(method = "solve", require = 0, at = @At(value = "INVOKE",
            target = "Lappeng/me/GridNode;hasFlag(Lappeng/api/networking/GridFlags;)Z"))
    private static boolean ifn$admitDemand(GridNode node, GridFlags flag, Operation<Boolean> original,
            @Share("ifnAuthority") LocalRef<AddressAuthority> authority) {
        return original.call(node, flag) && (flag != GridFlags.REQUIRE_CHANNEL || ChannelGate.reason(node, authority.get()) == ChannelGate.Deny.NONE);
    }
}
